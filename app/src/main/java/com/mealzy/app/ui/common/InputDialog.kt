package com.mealzy.app.ui.common

import android.app.Activity
import android.content.res.ColorStateList
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.mealzy.app.R

/** A Mealzy-styled dialog that asks for one line of text. It stays open until [dismiss]. */
class InputDialog(
    private val activity: Activity,
    @DrawableRes icon: Int,
    title: String,
    message: String,
    label: String,
    inputType: Int,
    confirmText: String,
    danger: Boolean = false,
    text: String = "",
    onDismiss: () -> Unit = {},
    onConfirm: (String) -> Unit
) {
    private val view = activity.layoutInflater.inflate(R.layout.dialog_input, null)
    private val input = view.findViewById<EditText>(R.id.etInput)
    private val tvError = view.findViewById<TextView>(R.id.tvInputError)
    private val btnConfirm = view.findViewById<Button>(R.id.btnInputConfirm)
    private val btnCancel = view.findViewById<Button>(R.id.btnInputCancel)
    private val dialog: AlertDialog = cardDialog(activity, view)

    init {
        view.findViewById<TextView>(R.id.tvInputTitle).text = title
        view.findViewById<TextView>(R.id.tvInputMessage).text = message
        view.findViewById<TextView>(R.id.tvInputLabel).text = label
        view.findViewById<ImageView>(R.id.ivInputIcon).apply {
            setImageResource(icon)
            if (danger) {
                imageTintList = tint(R.color.mealzy_danger)
                backgroundTintList = tint(R.color.mealzy_coral_tint)
            }
        }
        input.inputType = inputType
        input.setText(text)
        input.setSelection(text.length)
        btnConfirm.text = confirmText
        if (danger) btnConfirm.backgroundTintList = tint(R.color.mealzy_danger_action)
        btnConfirm.setOnClickListener { onConfirm(input.text.toString()) }
        btnCancel.setOnClickListener { dismiss() }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnDismissListener { onDismiss() }
    }

    private fun tint(@ColorRes color: Int) =
        ColorStateList.valueOf(ContextCompat.getColor(activity, color))

    fun show() = dialog.show()
    fun dismiss() = dialog.dismiss()

    fun showError(message: String?) {
        tvError.text = message
        tvError.isVisible = message != null
    }

    /** While busy, the dialog can't be closed or confirmed again. */
    fun setBusy(busy: Boolean) {
        btnConfirm.isEnabled = !busy
        btnCancel.isEnabled = !busy
        input.isEnabled = !busy
        dialog.setCancelable(!busy)
    }
}

/**
 * Shows [problem] in the dialog, or as a toast titled [toastTitle] when the dialog is gone after a
 * rotation. [onToast] then clears the problem, so it isn't shown twice.
 */
fun InputDialog?.showResult(
    activity: Activity, busy: Boolean, problem: String?, toastTitle: String, onToast: () -> Unit
) {
    if (this != null) {
        setBusy(busy)
        showError(problem)
    } else if (problem != null) {
        AppToast.error(activity, toastTitle, problem)
        onToast()
    }
}
