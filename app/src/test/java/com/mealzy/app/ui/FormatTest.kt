package com.mealzy.app.ui

import com.mealzy.app.ui.common.dayTitle
import com.mealzy.app.ui.common.formatFullDate
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun theDayTitleNeverRepeatsTheDateBelowIt() {
        val today = LocalDate.of(2026, 12, 30)
        fun card(date: LocalDate) = "${dayTitle(date, today)} | ${formatFullDate(date)}"

        assertEquals("Tuesday | December 22, 2026", card(LocalDate.of(2026, 12, 22)))
        assertEquals("Yesterday | December 29, 2026", card(today.minusDays(1)))
        assertEquals("Today | December 30, 2026", card(today))
        assertEquals("Tomorrow | December 31, 2026", card(today.plusDays(1)))
        assertEquals("Friday | January 1, 2027", card(LocalDate.of(2027, 1, 1)))
        assertEquals("Tomorrow | January 1, 2027", LocalDate.of(2026, 12, 31).let {
            "${dayTitle(it.plusDays(1), it)} | ${formatFullDate(it.plusDays(1))}"
        })
    }
}
