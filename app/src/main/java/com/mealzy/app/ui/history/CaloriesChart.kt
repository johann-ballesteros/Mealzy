package com.mealzy.app.ui.history

import com.mealzy.app.R
import com.mealzy.app.ui.chart.ChartData
import com.mealzy.app.ui.chart.ChartView
import com.mealzy.app.ui.common.formatDay
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.formatMonthDay
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One bar per day of the chosen week, against the daily goal. */
fun ChartView.showWeek(state: HistoryUiState) = show(
    ChartData(
        style = ChartData.Style.BARS,
        color = R.color.chart_calories,
        reference = ChartData.Reference(
            state.goal.toDouble(), "Current goal: ${formatInt(state.goal)} kcal"
        ),
        points = state.week.mapIndexed { i, (date, total) ->
            val kcal = total?.let { "${formatInt(it.kcal)} kcal" } ?: if (state.weekLoaded) "nothing logged" else "not loaded"
            ChartData.Point(
                position = (i + 0.5f) / state.week.size,
                value = total?.kcal?.toDouble(),
                label = "${formatDay(date)} · $kcal",
                axisLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            )
        }
    )
)

/** "Dec 21 – Dec 27" */
fun weekLabel(state: HistoryUiState): String =
    "${formatMonthDay(state.weekStart)} – ${formatMonthDay(state.weekStart.plusDays(6))}"

/** The average of the days that have meals: a day without any was probably just not logged. */
fun weekSummary(state: HistoryUiState): String {
    if (!state.weekLoaded) return if (state.loading) "Loading this week…" else "Couldn't load this week"
    val logged = state.week.mapNotNull { it.second?.kcal }
    if (logged.isEmpty()) return "No meals logged this week"
    val average = formatInt(logged.average().roundToInt())
    return if (logged.size == 1) "$average kcal on 1 logged day"
    else "Average $average kcal over ${logged.size} logged days"
}
