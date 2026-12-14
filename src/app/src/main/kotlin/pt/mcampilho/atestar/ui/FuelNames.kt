package pt.mcampilho.atestar.ui

import androidx.annotation.StringRes
import pt.mcampilho.atestar.R
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.SortMode

@StringRes
fun FuelType.labelRes(): Int = when (this) {
    FuelType.GASOLINE_95 -> R.string.fuel_gasoline_95
    FuelType.GASOLINE_95_SPECIAL -> R.string.fuel_gasoline_95_special
    FuelType.GASOLINE_98 -> R.string.fuel_gasoline_98
    FuelType.GASOLINE_98_SPECIAL -> R.string.fuel_gasoline_98_special
    FuelType.DIESEL -> R.string.fuel_diesel
    FuelType.DIESEL_SPECIAL -> R.string.fuel_diesel_special
    FuelType.LPG -> R.string.fuel_lpg
    FuelType.CNG_KG -> R.string.fuel_cng
    FuelType.LNG_KG -> R.string.fuel_lng
}

@StringRes
fun SortMode.labelRes(): Int = when (this) {
    SortMode.NEAREST -> R.string.sort_nearest
    SortMode.CHEAPEST -> R.string.sort_cheapest
    SortMode.ECONOMICAL -> R.string.sort_economical_short
}

