package com.example.simpleauthentication

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.util.Locale

/** Shared NNC wording and the "beyond safe weight loss" confirmation dialog. */
object WeightLossWarning {

    const val NNC_NOTE =
        "The National Nutrition Council (NNC) says fad diets are \"not recommended for " +
                "weight loss\" as they may pose potential health risks."

    /** Asks the user to confirm a target below the recommended minimum. */
    fun show(context: Context, targetKcal: Int, floorKcal: Int, onConfirm: () -> Unit) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_weight_warning, null)

        view.findViewById<TextView>(R.id.tvWarnMessage).text =
            context.getString(R.string.weight_warning_message, fmt(targetKcal), fmt(floorKcal))
        view.findViewById<TextView>(R.id.tvWarnNnc).text = NNC_NOTE

        val dialog = AlertDialog.Builder(context)
            .setView(view)
            .create()

        // The layout draws its own rounded card, so the window itself must be transparent.
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        view.findViewById<android.view.View>(R.id.btnWarnCancel).setOnClickListener {
            dialog.dismiss()
        }
        view.findViewById<android.view.View>(R.id.btnWarnConfirm).setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        dialog.show()
    }

    private fun fmt(n: Int): String = String.format(Locale.US, "%,d", n)
}