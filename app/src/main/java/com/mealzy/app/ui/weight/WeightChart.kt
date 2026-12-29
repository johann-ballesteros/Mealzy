package com.mealzy.app.ui.weight

import com.mealzy.app.R
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.domain.roundToTenth
import com.mealzy.app.ui.chart.ChartData
import com.mealzy.app.ui.chart.ChartView
import com.mealzy.app.ui.common.formatDay
import com.mealzy.app.ui.common.formatMonthDay
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Draws [newestFirst] on a time axis: a week without entries is as wide as any other week. */
fun ChartView.showWeights(newestFirst: List<WeightEntry>) {
    val entries = newestFirst.reversed()
    val first = entries.firstOrNull()?.date ?: return
    val days = ChronoUnit.DAYS.between(first, entries.last().date)
    show(
        ChartData(
            style = ChartData.Style.LINE,
            color = R.color.chart_weight,
            points = entries.mapIndexed { i, entry ->
                ChartData.Point(
                    position = if (days == 0L) 0.5f
                    else ChronoUnit.DAYS.between(first, entry.date).toFloat() / days,
                    value = entry.kg,
                    label = "${formatDay(entry.date)} · ${formatNumber(entry.kg)} kg",
                    axisLabel = formatMonthDay(entry.date).takeIf { i == 0 || i == entries.lastIndex }
                )
            }
        )
    )
}

/** "Down 1.2 kg since Dec 1" */
fun weightChange(newestFirst: List<WeightEntry>): String {
    if (newestFirst.size < 2) return "Log again in a few days to see your trend"
    val first = newestFirst.last()
    val change = roundToTenth(newestFirst.first().kg - first.kg)
    val since = "since ${formatMonthDay(first.date)}"
    return when {
        change < 0 -> "Down ${formatNumber(abs(change))} kg $since"
        change > 0 -> "Up ${formatNumber(change)} kg $since"
        else -> "No change $since"
    }
}
