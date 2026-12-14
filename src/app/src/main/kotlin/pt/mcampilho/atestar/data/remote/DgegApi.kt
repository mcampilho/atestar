package pt.mcampilho.atestar.data.remote

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import pt.mcampilho.atestar.domain.FuelPrice
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.Geo
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.Station
import pt.mcampilho.atestar.domain.StationDetail

/** Minimal HTTP abstraction so the API client can be tested without a network. */
fun interface HttpFetcher {
    fun get(url: String): String
}

class OkHttpFetcher(private val client: OkHttpClient = OkHttpClient()) : HttpFetcher {
    override fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", "Atestar-Android").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} for $url" }
            return response.body.string()
        }
    }
}

class DgegApi(
    private val http: HttpFetcher,
    private val baseUrl: String = "https://precoscombustiveis.dgeg.gov.pt/api/PrecoComb",
    private val pageSize: Int = 5000,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun searchUrl(fuel: FuelType, page: Int) =
        "$baseUrl/PesquisarPostos?idsTiposComb=${fuel.id}&idMarca=&idTipoPosto=&idDistrito=" +
            "&idsMunicipios=&qtdPorPagina=$pageSize&pagina=$page"

    /** Fetches all rows of one fuel, paging until `Quantidade` rows were read or a page is empty. */
    fun fetchRows(fuel: FuelType): List<StationRowDto> {
        val rows = mutableListOf<StationRowDto>()
        var page = 1
        while (true) {
            val response = json.decodeFromString<SearchResponse>(http.get(searchUrl(fuel, page)))
            check(response.status) { "DGEG error: ${response.mensagem}" }
            if (response.resultado.isEmpty()) break
            rows += response.resultado
            val total = response.resultado.first().Quantidade
            if (rows.size >= total) break
            page++
        }
        return rows
    }

    /** Opening hours, services and payment methods of one station (one request per station). */
    fun fetchDetail(stationId: Int): StationDetail {
        val response = json.decodeFromString<DetailResponse>(http.get("$baseUrl/GetDadosPosto?id=$stationId"))
        val r = checkNotNull(response.resultado?.takeIf { response.status }) { "DGEG error: ${response.mensagem}" }
        return StationDetail(
            weekdays = r.HorarioPosto?.DiasUteis,
            saturday = r.HorarioPosto?.Sabado,
            sunday = r.HorarioPosto?.Domingo,
            holidays = r.HorarioPosto?.Feriado,
            services = r.Servicos.orEmpty().mapNotNull { it.Descritivo?.trim()?.takeIf(String::isNotEmpty) },
            payments = r.MeiosPagamento.orEmpty().mapNotNull { it.Descritivo?.trim()?.takeIf(String::isNotEmpty) },
        )
    }

    /** Downloads every fuel; throws if any fails, so callers never store a half snapshot. */
    fun fetchSnapshot(fuels: Collection<FuelType> = FuelType.entries): Snapshot =
        DgegMapper.toSnapshot(fuels.associateWith { fetchRows(it) })
}

object DgegMapper {
    fun toSnapshot(rowsByFuel: Map<FuelType, List<StationRowDto>>): Snapshot {
        val stations = LinkedHashMap<Int, Station>()
        val prices = mutableListOf<FuelPrice>()
        for ((fuel, rows) in rowsByFuel) {
            for (r in rows) {
                val lat = r.Latitude ?: continue
                val lon = r.Longitude ?: continue
                if (!Geo.isInPortugal(lat, lon)) continue
                val milli = PriceParser.parsePriceMilli(r.Preco) ?: continue
                val date = PriceParser.parseDate(r.DataAtualizacao) ?: continue
                stations.getOrPut(r.Id) {
                    Station(
                        id = r.Id,
                        name = r.Nome.orEmpty().trim(),
                        brand = r.Marca.orEmpty().trim(),
                        type = r.TipoPosto.orEmpty().trim(),
                        district = r.Distrito.orEmpty().trim(),
                        municipality = r.Municipio.orEmpty().trim(),
                        locality = r.Localidade.orEmpty().trim(),
                        address = r.Morada.orEmpty().trim(),
                        postcode = r.CodPostal.orEmpty().trim(),
                        lat = lat,
                        lon = lon,
                    )
                }
                prices += FuelPrice(r.Id, fuel, milli, date)
            }
        }
        return Snapshot(stations.values.toList(), prices)
    }
}

