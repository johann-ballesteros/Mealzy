package com.mealzy.app.ui.common

import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.domain.roundToTenth
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** 1500 -> "1,500" */
fun formatInt(n: Int): String = String.format(Locale.US, "%,d", n)

private val fullDate = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)
private val dayName = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val monthDay = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val shortDateYear = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

/** "December 10, 2026" */
fun formatFullDate(date: LocalDate): String = date.format(fullDate)

/** "Thu, Dec 10, 2026" */
fun formatShortDate(date: LocalDate): String = date.format(shortDateYear)

/** "Today", "Tomorrow", "Yesterday" or "Friday": for above a full date, so that nothing is said twice. */
fun dayTitle(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(dayName)
}

/** "Today", or "Thu, Dec 10" (with the year when it isn't the current year). */
fun dayLabel(date: LocalDate, today: LocalDate): String = when {
    date == today -> "Today"
    date.year == today.year -> date.format(shortDate)
    else -> formatShortDate(date)
}

/** "Thursday, Dec 10" */
fun formatWeekday(date: LocalDate): String = date.format(weekday)

/** "Thu, Dec 10" */
fun formatDay(date: LocalDate): String = date.format(shortDate)

/** "Dec 10" */
fun formatMonthDay(date: LocalDate): String = date.format(monthDay)

/** Reads a stored "yyyy-MM-dd" date. */
fun parseDateOrNull(text: String?): LocalDate? =
    text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** "Protein 12 g · Carbs 30 g · Fat 4.5 g" */
fun formatMacros(macros: Macros?): String =
    if (macros == null) "No protein, carbs or fat data"
    else "Protein ${formatGrams(macros.protein)} · Carbs ${formatGrams(macros.carbs)} · " +
        "Fat ${formatGrams(macros.fat)}"

/** "4.5 g", or whole grams from 10 g up */
fun formatGrams(grams: Double): String =
    if (grams >= 10) "${formatInt(grams.roundToInt())} g" else "${formatNumber(roundToTenth(grams))} g"
