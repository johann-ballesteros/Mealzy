package com.mealzy.app.ui.planner

import android.app.Activity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.mealzy.app.R
import com.mealzy.app.data.FoodItem
import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.Portion
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.domain.toDecimalOrNull
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.formatMacros
import com.mealzy.app.ui.common.openFully

/** Asks how much of [food] is eaten, with live calories. */
class QuantitySheet(
    activity: Activity,
    private val food: FoodItem,
    mealType: String,
    private val onAdd: (name: String, kcal: Int, macros: Macros?) -> Unit
) : BottomSheetDialog(activity) {

    private val view = layoutInflater.inflate(R.layout.sheet_quantity, null)
    private val etAmount = view.findViewById<EditText>(R.id.etQtyAmount)
    private val tvCount = view.findViewById<TextView>(R.id.tvQtyCount)
    private val tvPreview = view.findViewById<TextView>(R.id.tvQtyPreview)
    private val tvBreakdown = view.findViewById<TextView>(R.id.tvQtyBreakdown)
    private val tvMacros = view.findViewById<TextView>(R.id.tvQtyMacros)
    private val btnAdd = view.findViewById<Button>(R.id.btnQtyAdd)

    private val unit = food.unit
    private val grams = unit == Portion.Unit.GRAMS
    private var count = 1

    init {
        setContentView(view)
        openFully()

        view.findViewById<TextView>(R.id.tvQtyTitle).text = "Plan for $mealType"
        view.findViewById<TextView>(R.id.tvQtyFood).text = food.name
        view.findViewById<TextView>(R.id.tvQtyBase).text =
            if (grams) "${food.kcal} kcal per 100 g" else "${food.kcal} kcal per serving"
        view.findViewById<TextView>(R.id.tvQtyAmountLabel).text =
            if (grams) "Amount (grams)" else "Servings"
        etAmount.hint = if (grams) "100" else "1"
        setAmount(if (grams) 100.0 else 1.0)

        // Quick picks
        val picks = if (grams) listOf(50.0, 100.0, 150.0, 200.0) else listOf(0.5, 1.0, 1.5, 2.0)
        listOf(R.id.chipQ1, R.id.chipQ2, R.id.chipQ3, R.id.chipQ4).zip(picks) { id, value ->
            val chip = view.findViewById<TextView>(id)
            chip.text = if (grams) "${formatNumber(value)} g" else formatNumber(value)
            chip.setOnClickListener { setAmount(value) }
        }

        // The stepper is only for gram-based foods ("how many of this portion").
        view.findViewById<View>(R.id.llQtyRow).isVisible = grams
        view.findViewById<View>(R.id.btnQtyMinus).setOnClickListener { changeCount(-1) }
        view.findViewById<View>(R.id.btnQtyPlus).setOnClickListener { changeCount(1) }

        etAmount.doAfterTextChanged { render() }
        btnAdd.setOnClickListener {
            val portion = portion() ?: return@setOnClickListener
            onAdd(portion.label(food.name), portion.kcal(food.kcal), portion.macros(food.macros))
            dismiss()
        }
        render()
    }

    private fun setAmount(value: Double) {
        etAmount.setText(formatNumber(value))
        etAmount.setSelection(etAmount.text.length)
    }

    private fun changeCount(by: Int) {
        count = (count + by).coerceIn(1, Portion.MAX_COUNT)
        render()
    }

    /** Null when the typed amount is not usable. */
    private fun portion(): Portion? = etAmount.text.toString().toDecimalOrNull()
        ?.let { Portion(unit, it, count) }
        ?.takeIf { it.isValid }

    private fun render() {
        tvCount.text = count.toString()
        val portion = portion()
        val kcal = portion?.kcal(food.kcal) ?: 0

        tvPreview.text = "= ${formatInt(kcal)} kcal"
        btnAdd.isEnabled = kcal > 0
        tvMacros.text = formatMacros(portion?.macros(food.macros))
        tvMacros.isVisible = portion != null
        tvBreakdown.text = when {
            portion == null -> "Enter ${formatNumber(unit.min)} to ${formatNumber(unit.max)}" +
                if (grams) " g" else " servings"
            grams -> "${formatNumber(portion.amount)} g × ${food.kcal} kcal per 100 g" +
                if (count > 1) " × $count" else ""
            else -> "${formatNumber(portion.amount)} × ${food.kcal} kcal"
        }
    }
}
