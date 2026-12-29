package com.mealzy.app.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.widget.TextView
import com.mealzy.app.R

/** Shared NNC wording and the "beyond safe weight loss" confirmation dialog. */
object WeightLossWarning {

    const val NNC_NOTE =
        "The National Nutrition Council (NNC) says fad diets are \"not recommended for " +
                "weight loss\" as they may pose potential health risks."

    /** Asks the user to confirm a target below the recommended minimum. */
    fun show(context: Context, targetKcal: Int, floorKcal: Int, onConfirm: () -> Unit) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_weight_warning, null)

        view.findViewById<TextView>(R.id.tvWarnMessage).text =
            context.getString(R.string.weight_warning_message, formatInt(targetKcal), formatInt(floorKcal))
        view.findViewById<TextView>(R.id.tvWarnNnc).text = NNC_NOTE

        val dialog = cardDialog(context, view)

        view.findViewById<android.view.View>(R.id.btnWarnCancel).setOnClickListener {
            dialog.dismiss()
        }
        view.findViewById<android.view.View>(R.id.btnWarnConfirm).setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        dialog.show()
    }
}
