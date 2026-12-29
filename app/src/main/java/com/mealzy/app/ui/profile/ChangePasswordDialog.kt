package com.mealzy.app.ui.profile

import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.mealzy.app.R
import com.mealzy.app.ui.auth.PASSWORD_MIN_LENGTH
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.cardDialog
import kotlinx.coroutines.launch

class ChangePasswordDialog(
    private val activity: AppCompatActivity,
    private val viewModel: ProfileViewModel
) {

    fun show() {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_change_password, null)
        val etCurrent = view.findViewById<EditText>(R.id.etPwCurrent)
        val etNew = view.findViewById<EditText>(R.id.etPwNew)
        val etConfirm = view.findViewById<EditText>(R.id.etPwConfirm)
        val tvError = view.findViewById<TextView>(R.id.tvPwError)
        val btnUpdate = view.findViewById<Button>(R.id.btnPwUpdate)

        val dialog = cardDialog(activity, view)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        view.findViewById<Button>(R.id.btnPwCancel).setOnClickListener { dialog.dismiss() }
        btnUpdate.setOnClickListener {
            viewModel.changePassword(
                etCurrent.text.toString(), etNew.text.toString(), etConfirm.text.toString()
            )
        }

        viewModel.resetPasswordState()
        val updates = activity.lifecycleScope.launch {
            viewModel.password.collect { state ->
                btnUpdate.isEnabled = state != PasswordState.Saving
                tvError.isVisible = state is PasswordState.Problem
                if (state is PasswordState.Problem) tvError.text = messageFor(state)
                if (state == PasswordState.Changed) {
                    dialog.dismiss()
                    AppToast.success(activity, "Password updated")
                }
            }
        }
        dialog.setOnDismissListener { updates.cancel() }
        dialog.show()
    }

    private fun messageFor(problem: PasswordState.Problem): String = when (problem.reason) {
        PasswordProblem.CURRENT_MISSING -> "Enter your current password"
        PasswordProblem.TOO_SHORT -> "New password must be at least $PASSWORD_MIN_LENGTH characters"
        PasswordProblem.SAME_AS_CURRENT -> "New password must differ from your current password"
        PasswordProblem.MISMATCH -> "New passwords do not match"
        PasswordProblem.WRONG_CURRENT -> "Current password is incorrect"
        PasswordProblem.FAILED -> problem.cause?.localizedMessage ?: "Unable to update password"
    }
}
