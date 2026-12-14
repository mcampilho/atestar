package pt.mcampilho.atestar.data.remote

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object PriceParser {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /** "1,639 €" or "1,639 €/litro" -> 1639 (thousandths of EUR); null if invalid or not positive. */
    fun parsePriceMilli(text: String?): Int? {
        if (text == null) return null
        val number = Regex("""\d+(?:[.,]\d+)?""").find(text)?.value ?: return null
        val value = runCatching { BigDecimal(number.replace(',', '.')) }.getOrNull() ?: return null
        val milli = value.multiply(BigDecimal(1000)).setScale(0, RoundingMode.HALF_UP).toInt()
        return milli.takeIf { it > 0 }
    }

    /** "2026-12-08 10:25" -> LocalDateTime; null if invalid. */
    fun parseDate(text: String?): LocalDateTime? =
        runCatching { LocalDateTime.parse(text?.trim(), dateFormat) }.getOrNull()
}
