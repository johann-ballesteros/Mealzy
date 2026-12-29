package com.mealzy.app.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.mealzy.app.R

/** Mealzy-styled dialogs: confirmations, questions and one-button notices. */
object AppDialog {

    fun confirmDelete(context: Context, title: String, message: String, onConfirm: () -> Unit) {
        show(
            context = context,
            icon = R.drawable.ic_trash,
            iconTintRes = R.color.mealzy_coral_tint,
            iconColorRes = R.color.mealzy_danger,
            title = title,
            message = message,
            confirmText = "Delete",
            confirmColorRes = R.color.mealzy_danger_action,
            cancelText = "Keep it",
            onConfirm = onConfirm
        )
    }

    fun notice(
        context: Context,
        @DrawableRes icon: Int,
        title: String,
        message: String
    ) {
        show(
            context = context,
            icon = icon,
            iconTintRes = R.color.mealzy_amber_tint,
            iconColorRes = R.color.mealzy_orange_dark,
            title = title,
            message = message,
            confirmText = "Got it",
            confirmColorRes = R.color.mealzy_action,
            cancelText = null,
            onConfirm = {}
        )
    }

    /** A question the user can also leave as it is. */
    fun ask(
        context: Context,
        @DrawableRes icon: Int,
        title: String,
        message: String,
        confirmText: String,
        cancelText: String,
        onConfirm: () -> Unit
    ) {
        show(
            context = context,
            icon = icon,
            iconTintRes = R.color.mealzy_mint,
            iconColorRes = R.color.mealzy_green,
            title = title,
            message = message,
            confirmText = confirmText,
            confirmColorRes = R.color.mealzy_action,
            cancelText = cancelText,
            onConfirm = onConfirm
        )
    }

    /** Blocks the screen until the user picks one of the two actions. */
    fun retry(
        context: Context,
        title: String,
        message: String,
        cancelText: String,
        onRetry: () -> Unit,
        onCancel: () -> Unit
    ) {
        show(
            context = context,
            icon = R.drawable.ic_offline,
            iconTintRes = R.color.mealzy_amber_tint,
            iconColorRes = R.color.mealzy_orange_dark,
            title = title,
            message = message,
            confirmText = "Try again",
            confirmColorRes = R.color.mealzy_action,
            cancelText = cancelText,
            onConfirm = onRetry,
            onCancel = onCancel,
            cancelable = false
        )
    }

    private fun show(
        context: Context,
        @DrawableRes icon: Int,
        iconTintRes: Int,
        iconColorRes: Int,
        title: String,
        message: String,
        confirmText: String,
        confirmColorRes: Int,
        cancelText: String?,
        onConfirm: () -> Unit,
        onCancel: () -> Unit = {},
        cancelable: Boolean = true
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_app, null)

        fun tint(colorRes: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, colorRes))
        view.findViewById<ImageView>(R.id.ivDialogIcon).apply {
            setImageResource(icon)
            imageTintList = tint(iconColorRes)
            backgroundTintList = tint(iconTintRes)
        }

        view.findViewById<TextView>(R.id.tvDialogTitle).text = title
        view.findViewById<TextView>(R.id.tvDialogMessage).text = message

        val btnConfirm = view.findViewById<Button>(R.id.btnDialogConfirm)
        btnConfirm.text = confirmText
        btnConfirm.backgroundTintList = tint(confirmColorRes)

        val btnCancel = view.findViewById<Button>(R.id.btnDialogCancel)
        if (cancelText == null) btnCancel.isVisible = false else btnCancel.text = cancelText

        val dialog = cardDialog(context, view)

        dialog.setCancelable(cancelable)
        btnCancel.setOnClickListener {
            dialog.dismiss()
            onCancel()
        }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        dialog.show()
    }
}

/** A dialog for layouts that draw their own rounded card, so the window itself is transparent. */
fun cardDialog(context: Context, view: View): AlertDialog =
    AlertDialog.Builder(context).setView(view).create().apply {
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    }
