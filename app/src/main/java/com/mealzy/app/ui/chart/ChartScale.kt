package com.mealzy.app.ui.chart

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Round axis values that cover [min]..[max] in about [intervals] steps. */
fun chartTicks(min: Double, max: Double, intervals: Int = 3): List<Double> {
    val range = (max - min).takeIf { it > 0 } ?: 1.0
    val rough = range / intervals
    val magnitude = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * magnitude >= rough * 0.999 } * magnitude
    val first = floor(min / step + 1e-9).toLong()
    val last = maxOf(ceil(max / step - 1e-9).toLong(), first + 1)
    return (first..last).map { it * step }
}
