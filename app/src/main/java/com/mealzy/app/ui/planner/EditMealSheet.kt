package com.mealzy.app.ui.planner

import android.app.Activity
import android.content.res.ColorStateList
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.mealzy.app.R
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealTypes
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.common.FoodIcons
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.formatMacros
import com.mealzy.app.ui.common.formatWeekday
import com.mealzy.app.ui.common.openFully
import com.mealzy.app.ui.common.parseDateOrNull
import kotlin.math.roundToInt

/** Edits one meal's name, type and calories. Stays open until the change is saved. */
class EditMealSheet(
    activity: Activity,
    val meal: Meal,
    private val onSave: (name: String, kcal: Int, mealType: String) -> Unit,
    private val onDelete: () -> Unit
) : BottomSheetDialog(activity) {

    private val view = layoutInflater.inflate(R.layout.sheet_edit_meal, null)
    private val etName = view.findViewById<EditText>(R.id.etEditMealName)
    private val etKcal = view.findViewById<EditText>(R.id.etEditMealKcal)
    private val tvCount = view.findViewById<TextView>(R.id.tvEditQtyCount)
    private val tvTotal = view.findViewById<TextView>(R.id.tvEditTotal)
    private val tvDelta = view.findViewById<TextView>(R.id.tvEditDelta)
    private val tvMacros = view.findViewById<TextView>(R.id.tvEditMacros)
    private val btnSave = view.findViewById<Button>(R.id.btnEditSave)
    private val chips = mapOf<String, TextView>(
        MealTypes.BREAKFAST to view.findViewById(R.id.chipEditBreakfast),
        MealTypes.LUNCH to view.findViewById(R.id.chipEditLunch),
        MealTypes.DINNER to view.findViewById(R.id.chipEditDinner),
        MealTypes.SNACKS to view.findViewById(R.id.chipEditSnacks)
    )

    private var type = meal.mealType.takeIf { it in MealTypes.ALL } ?: MealTypes.BREAKFAST
    private var quantity = 1.0 // a multiplier on the meal's saved calories
    private var fromStepper = false

    init {
        setContentView(view)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        openFully()

        view.findViewById<TextView>(R.id.tvEditIcon).text = FoodIcons.emojiFor(meal.name)
        view.findViewById<TextView>(R.id.tvEditDate).text =
            parseDateOrNull(meal.date)?.let(::formatWeekday) ?: meal.date
        view.findViewById<TextView>(R.id.tvEditStatus).text =
            if (meal.isConsumed) "Consumed ✓" else "Planned"
        etName.setText(meal.name)
        etKcal.setText(meal.kcal.toString())

        chips.forEach { (chipType, chip) ->
            chip.setOnClickListener {
                type = chipType
                renderChips()
            }
        }
        view.findViewById<View>(R.id.btnEditQtyMinus).setOnClickListener { step(-0.5) }
        view.findViewById<View>(R.id.btnEditQtyPlus).setOnClickListener { step(0.5) }

        // Typing calories by hand keeps the quantity label in step with what was typed.
        etKcal.doAfterTextChanged {
            if (!fromStepper && meal.kcal > 0) {
                etKcal.kcalOrNull()?.let { quantity = it.toDouble() / meal.kcal }
            }
            render()
        }
        etName.doAfterTextChanged { render() }

        btnSave.setOnClickListener {
            val kcal = etKcal.kcalOrNull() ?: return@setOnClickListener
            btnSave.isEnabled = false
            onSave(etName.text.toString(), kcal, type)
        }
        view.findViewById<Button>(R.id.btnEditDelete).setOnClickListener {
            dismiss()
            onDelete()
        }

        renderChips()
        render()
    }

    /** The change could not be saved; lets the user try again. */
    fun onSaveFailed() = render()

    /** Moves in halves, from the nearest quarter. */
    private fun step(by: Double) {
        quantity = ((quantity * 4).roundToInt() / 4.0 + by).coerceIn(0.25, 20.0)
        fromStepper = true
        etKcal.setText((meal.kcal * quantity).roundToInt().coerceAtLeast(1).toString())
        etKcal.setSelection(etKcal.text.length)
        fromStepper = false
    }

    private fun renderChips() = chips.forEach { (chipType, chip) ->
        val selected = chipType == type
        chip.isSelected = selected
        chip.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(context, if (selected) R.color.mealzy_action else R.color.mealzy_mint)
        )
        chip.setTextColor(
            ContextCompat.getColor(context, if (selected) R.color.white else R.color.mealzy_green)
        )
    }

    private fun render() {
        tvCount.text = "×${formatNumber(quantity)}"
        val kcal = etKcal.kcalOrNull()
        tvTotal.text = "= ${formatInt(kcal ?: 0)} kcal"
        tvMacros.text = formatMacros(meal.macrosFor(kcal ?: meal.kcal))
        btnSave.isEnabled = kcal != null && etName.text.isNotBlank()

        val diff = (kcal ?: 0) - meal.kcal
        tvDelta.text = when {
            kcal == null -> context.kcalRangeMessage()
            diff == 0 -> "No change from ${formatInt(meal.kcal)} kcal"
            diff > 0 -> "+${formatInt(diff)} kcal vs. before"
            else -> "${formatInt(diff)} kcal vs. before"
        }
    }
}
