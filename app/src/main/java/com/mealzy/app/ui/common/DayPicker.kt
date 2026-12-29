package com.mealzy.app.ui.common

import androidx.fragment.app.FragmentActivity
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Calendar dialog. Create it in onCreate, so a dialog that is open during a rotation keeps working. */
class DayPicker(
    private val activity: FragmentActivity,
    private val onPicked: (LocalDate) -> Unit,
    private val allowFuture: Boolean = true
) {

    init {
        @Suppress("UNCHECKED_CAST")
        (activity.supportFragmentManager.findFragmentByTag(TAG) as? MaterialDatePicker<Long>)
            ?.let(::listen)
    }

    fun show(selected: LocalDate) {
        if (activity.supportFragmentManager.findFragmentByTag(TAG) != null) return
        // MaterialDatePicker works in UTC milliseconds.
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select date")
            .setSelection(selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .apply { if (!allowFuture) setCalendarConstraints(untilToday()) }
            .build()
        listen(picker)
        picker.show(activity.supportFragmentManager, TAG)
    }

    private fun untilToday(): CalendarConstraints {
        val today = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return CalendarConstraints.Builder()
            .setValidator(DateValidatorPointBackward.before(today))
            .setEnd(today)
            .build()
    }

    private fun listen(picker: MaterialDatePicker<Long>) {
        picker.addOnPositiveButtonClickListener { millis ->
            onPicked(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
        }
    }

    private companion object {
        const val TAG = "dayPicker"
    }
}
