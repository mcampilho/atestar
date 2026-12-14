package pt.mcampilho.atestar.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class SearchResponse(
    val status: Boolean = false,
    val mensagem: String? = null,
    val resultado: List<StationRowDto> = emptyList(),
)

/** One row = one station + one fuel (same shape as the DGEG CSV export). */
@Serializable
data class StationRowDto(
    val Id: Int = 0,
    val Nome: String? = null,
    val TipoPosto: String? = null,
    val Municipio: String? = null,
    val Preco: String? = null,
    val Marca: String? = null,
    val Combustivel: String? = null,
    val DataAtualizacao: String? = null,
    val Distrito: String? = null,
    val Morada: String? = null,
    val Localidade: String? = null,
    val CodPostal: String? = null,
    val Latitude: Double? = null,
    val Longitude: Double? = null,
    val Quantidade: Int = 0,
)

@Serializable
data class DetailResponse(
    val status: Boolean = false,
    val mensagem: String? = null,
    val resultado: DetailDto? = null,
)

@Serializable
data class DetailDto(
    val HorarioPosto: HoursDto? = null,
    val Servicos: List<NamedDto>? = null,
    val MeiosPagamento: List<NamedDto>? = null,
)

@Serializable
data class HoursDto(
    val DiasUteis: String? = null,
    val Sabado: String? = null,
    val Domingo: String? = null,
    val Feriado: String? = null,
)

@Serializable
data class NamedDto(val Descritivo: String? = null)
