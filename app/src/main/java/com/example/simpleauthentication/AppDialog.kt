package com.example.simpleauthentication

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat

/** Mealzy-styled dialogs: a delete confirmation and a one-button notice. */
object AppDialog {

    fun confirmDelete(context: Context, title: String, message: String, onConfirm: () -> Unit) {
        show(
            context = context,
            icon = "🗑️",
            iconTintRes = R.color.mealzy_coral_tint,
            title = title,
            message = message,
            confirmText = "Delete",
            confirmColorRes = R.color.mealzy_danger,
            cancelText = "Keep it",
            onConfirm = onConfirm
        )
    }

    fun notice(
        context: Context,
        icon: String,
        title: String,
        message: String,
        buttonText: String = "Got it"
    ) {
        show(
            context = context,
            icon = icon,
            iconTintRes = R.color.mealzy_amber_tint,
            title = title,
            message = message,
            confirmText = buttonText,
            confirmColorRes = R.color.mealzy_green,
            cancelText = null,
            onConfirm = {}
        )
    }

    private fun show(
        context: Context,
        icon: String,
        iconTintRes: Int,
        title: String,
        message: String,
        confirmText: String,
        confirmColorRes: Int,
        cancelText: String?,
        onConfirm: () -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_app, null)

        val tvIcon = view.findViewById<TextView>(R.id.tvDialogIcon)
        tvIcon.text = icon
        tvIcon.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(context, iconTintRes))

        view.findViewById<TextView>(R.id.tvDialogTitle).text = title
        view.findViewById<TextView>(R.id.tvDialogMessage).text = message

        val btnConfirm = view.findViewById<Button>(R.id.btnDialogConfirm)
        btnConfirm.text = confirmText
        btnConfirm.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(context, confirmColorRes))

        val btnCancel = view.findViewById<Button>(R.id.btnDialogCancel)
        if (cancelText == null) btnCancel.visibility = View.GONE else btnCancel.text = cancelText

        val dialog = AlertDialog.Builder(context).setView(view).create()
        // The layout draws its own rounded card, so the window itself must be transparent.
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        dialog.show()
    }
}