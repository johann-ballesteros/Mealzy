package com.mealzy.app.ui.planner

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import com.mealzy.app.R
import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.MealLimits
import com.mealzy.app.domain.toDecimalOrNull
import com.mealzy.app.ui.common.cardDialog
import com.mealzy.app.ui.common.formatInt

/** Asks for a food that isn't in the lists, starting with [name]. Stays open until the input is usable. */
fun customMealDialog(
    context: Context,
    mealType: String,
    name: String = "",
    onAdd: (name: String, kcal: Int, macros: Macros?) -> Unit
): Dialog {
    val view = LayoutInflater.from(context).inflate(R.layout.dialog_custom_meal, null)
    val etName = view.findViewById<EditText>(R.id.etCustomName)
    etName.setText(name)
    val etKcal = view.findViewById<EditText>(R.id.etCustomKcal)
    val macroFields = listOf(R.id.etCustomProtein, R.id.etCustomCarbs, R.id.etCustomFat)
        .map { view.findViewById<EditText>(it) }
    val tvError = view.findViewById<TextView>(R.id.tvCustomError)
    view.findViewById<TextView>(R.id.tvCustomType).text = "For $mealType"

    val dialog = cardDialog(context, view)
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    view.findViewById<Button>(R.id.btnCustomCancel).setOnClickListener { dialog.dismiss() }
    view.findViewById<Button>(R.id.btnCustomAdd).setOnClickListener {
        val typedName = etName.text.toString().trim()
        val kcal = etKcal.kcalOrNull()
        val noMacros = macroFields.all { it.text.isBlank() }
        val grams = macroFields.mapNotNull { field ->
            field.text.toString().toDecimalOrNull()?.takeIf { it in 0.0..MealLimits.MACRO_MAX.toDouble() }
        }
        val problem = when {
            typedName.isEmpty() -> "Enter a food name"
            kcal == null -> context.kcalRangeMessage()
            noMacros || grams.size == 3 -> null
            macroFields.any { it.text.isBlank() } -> "Fill in protein, carbs and fat, or leave all three empty"
            else -> "Enter macros from 0 to ${formatInt(MealLimits.MACRO_MAX)} g"
        }
        if (problem == null && kcal != null) {
            onAdd(typedName, kcal, if (noMacros) null else Macros(grams[0], grams[1], grams[2]))
            dialog.dismiss()
        } else {
            tvError.text = problem
            tvError.isVisible = true
        }
    }
    return dialog
}
