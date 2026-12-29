package com.mealzy.app.domain

import java.util.Locale
import kotlin.math.roundToInt

/** At most two decimals: 1.0 -> "1", 0.5 -> "0.5", 0.25 -> "0.25" */
fun formatNumber(v: Double): String =
    String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

/** Reads a typed number, with a decimal point or comma. */
fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()

/** 58.46 -> 58.5 */
fun roundToTenth(v: Double): Double = (v * 10).roundToInt() / 10.0
