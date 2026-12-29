package com.mealzy.app.ui.common

import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.mealzy.app.R
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.formatNumber

private enum class Tone { INFO, WARNING, ERROR }

fun paceRangeMessage(): String =
    "Enter a pace between ${formatNumber(CalorieCalculator.PACE_MIN)} and " +
        "${formatNumber(CalorieCalculator.PACE_MAX)} kg/week"

/** Live message under the pace. [pace] is null when it is out of range, [plan] when unknown yet. */
fun TextView.showPace(hasPace: Boolean, pace: Double?, plan: GoalPlan?) = when {
    !hasPace -> isVisible = false
    pace == null -> showFeedback("${paceRangeMessage()}.", Tone.ERROR)
    plan == null -> isVisible = false
    else -> showPlan(plan)
}

/** What the pace gives, a warning when the target is under the minimum, or why it isn't allowed. */
private fun TextView.showPlan(plan: GoalPlan) {
    val target = formatInt(plan.targetKcal)
    val floor = formatInt(plan.floorKcal)
    when {
        plan.block != null ->
            showFeedback(context.getString(plan.block.message, plan.block.limit), Tone.ERROR)

        !plan.belowFloor -> showFeedback("This gives you about $target kcal/day.", Tone.INFO)

        plan.safePace >= CalorieCalculator.PACE_MIN -> showFeedback(
            "At this pace your target would be $target kcal, below the $floor kcal minimum. " +
                "Your fastest safe pace is ${formatNumber(plan.safePace)} kg/week.",
            Tone.WARNING
        )

        else -> showFeedback(
            "Your target would be $target kcal, below the $floor kcal minimum, " +
                "and no safe pace is available.",
            Tone.WARNING
        )
    }
}

private fun TextView.showFeedback(message: String, tone: Tone) {
    text = message
    when (tone) {
        Tone.INFO -> {
            setBackgroundResource(R.drawable.bg_card_mint)
            setTextColor(ContextCompat.getColor(context, R.color.mealzy_text))
        }
        Tone.WARNING -> {
            setBackgroundResource(R.drawable.bg_warning)
            setTextColor(ContextCompat.getColor(context, R.color.mealzy_warning_text))
        }
        Tone.ERROR -> {
            setBackgroundResource(R.drawable.bg_error)
            setTextColor(ContextCompat.getColor(context, R.color.mealzy_danger))
        }
    }
    isVisible = true
}
