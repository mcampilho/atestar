package pt.mcampilho.atestar.data.remote

import pt.mcampilho.atestar.domain.FuelType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DgegApiTest {
    private fun row(id: Int, preco: String, lat: Double = 38.7, total: Int) = """
        {"Id":$id,"Nome":"POSTO $id","TipoPosto":"Outro","Municipio":"Lisboa","Preco":"$preco",
         "Marca":"GALP","Combustivel":"Gasolina simples 95","DataAtualizacao":"2026-12-08 10:25",
         "Distrito":"Lisboa","Morada":"Rua X","Localidade":"Lisboa","CodPostal":"1000-001",
         "Latitude":$lat,"Longitude":-9.1,"Quantidade":$total}"""

    private fun body(vararg rows: String, status: Boolean = true) =
        """{"status":$status,"mensagem":"ok","resultado":[${rows.joinToString(",")}]}"""

    @Test fun pagesUntilQuantidadeReached() {
        val calls = mutableListOf<String>()
        val pages = mapOf(
            1 to body(row(1, "1,700 €", total = 3), row(2, "1,710 €", total = 3)),
            2 to body(row(3, "1,720 €", total = 3)),
        )
        val api = DgegApi({ url -> calls += url; pages.getValue(url.substringAfter("pagina=").toInt()) }, pageSize = 2)
        val rows = api.fetchRows(FuelType.GASOLINE_95)
        assertEquals(listOf(1, 2, 3), rows.map { it.Id })
        assertEquals(2, calls.size)
        assert(calls[0].contains("idsTiposComb=3201"))
    }

    @Test fun snapshotDropsBadRowsAndMergesStations() {
        val http = HttpFetcher { url ->
            when {
                "idsTiposComb=3201" in url -> body(
                    row(1, "1,700 €", total = 4),
                    row(2, "n/d", total = 4),                 // bad price
                    row(3, "1,500 €", lat = 0.0, total = 4),  // outside Portugal
                    row(4, "1,600 €", total = 4),
                )
                "idsTiposComb=2101" in url -> body(row(1, "1,600 €", total = 1))
                else -> body()
            }
        }
        val snap = DgegApi(http).fetchSnapshot(listOf(FuelType.GASOLINE_95, FuelType.DIESEL))
        assertEquals(listOf(1, 4), snap.stations.map { it.id })
        assertEquals(3, snap.prices.size)
        assertEquals(1700, snap.prices.first().priceMilli)
    }

    @Test fun apiErrorStatusFails() {
        val api = DgegApi(HttpFetcher { body(status = false) })
        assertFailsWith<IllegalStateException> { api.fetchRows(FuelType.DIESEL) }
    }

    @Test fun parsesStationDetail() {
        val json = """{"status":true,"mensagem":"sucesso","resultado":{"Nome":"X",
          "HorarioPosto":{"DiasUteis":"07:00-23:00","Sabado":"08:00-20:00","Domingo":"Fechado","Feriado":""},
          "Servicos":[{"Descritivo":"Lavagem","FicheiroLogo":"x.gif"},{"Descritivo":" WC "}],
          "MeiosPagamento":[{"Descritivo":"Multibanco"}],"Combustiveis":[]}}"""
        val d = DgegApi(HttpFetcher { json }).fetchDetail(1)
        assertEquals("07:00-23:00", d.weekdays)
        assertEquals("Fechado", d.sunday)
        assertEquals(listOf("Lavagem", "WC"), d.services)
        assertEquals(listOf("Multibanco"), d.payments)
    }

    @Test fun detailWithErrorStatusFails() {
        assertFailsWith<IllegalStateException> { DgegApi(HttpFetcher { """{"status":false,"mensagem":"nok","resultado":null}""" }).fetchDetail(1) }
    }
}

