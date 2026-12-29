package com.mealzy.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.mealzy.app.R
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.common.AppDialog
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.InputDialog
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.screenViewModel
import com.mealzy.app.ui.common.showResult

class LoginActivity : AppCompatActivity() {

    private var resetDialog: InputDialog? = null
    private val viewModel by screenViewModel { LoginViewModel(it.auth, ::isEmail) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        padForSystemBars()

        val email = findViewById<EditText>(R.id.etEmail)
        val password = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnLogin.setOnClickListener {
            viewModel.signIn(email.text.toString(), password.text.toString())
        }
        findViewById<TextView>(R.id.tvRegister).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        findViewById<TextView>(R.id.tvForgotPassword).setOnClickListener {
            openReset(email.text.toString().trim())
        }
        collectWhileStarted(viewModel.reset, ::showReset)

        collectWhileStarted(viewModel.busy) { btnLogin.isEnabled = !it }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                LoginEvent.MissingFields -> AppToast.warning(this, "Please fill in all fields")
                LoginEvent.Success -> AppToast.postNext("Welcome back!", "You're signed in.")
                is LoginEvent.Failed ->
                    AppToast.error(this, "Couldn't sign in", event.cause.localizedMessage)
            }
        }
        // Leaves this screen whenever someone is signed in, also after a rotation during login.
        collectWhileStarted(viewModel.signedIn) { if (it) Router.open(this) }
    }

    override fun onResume() {
        super.onResume()
        AppToast.showPending(this)
    }

    override fun onDestroy() {
        resetDialog?.dismiss()
        super.onDestroy()
    }

    private fun openReset(email: String) {
        resetDialog = InputDialog(
            activity = this,
            icon = R.drawable.ic_mail,
            title = "Reset your password",
            message = "We'll email you a link to choose a new one.",
            label = "Email",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            confirmText = "Send link",
            text = email,
            onDismiss = viewModel::clearReset,
            onConfirm = viewModel::resetPassword
        ).also { it.show() }
    }

    private fun showReset(state: ResetState) {
        val problem = when (state) {
            ResetState.BadEmail -> "Please enter a valid email address"
            is ResetState.Failed -> state.cause.localizedMessage ?: "Couldn't send the email"
            else -> null
        }
        resetDialog.showResult(
            this, state == ResetState.Sending, problem, "No reset link sent", viewModel::clearReset
        )
        if (state == ResetState.Sent) {
            resetDialog?.dismiss()
            viewModel.clearReset()
            AppDialog.notice(
                this, R.drawable.ic_mail, "Check your email",
                "If there's a Mealzy account for that address, a reset link is on its way. " +
                    "It can end up in your spam folder."
            )
        }
    }
}
