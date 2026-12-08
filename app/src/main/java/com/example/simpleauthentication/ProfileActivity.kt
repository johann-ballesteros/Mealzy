package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ProfileActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        auth = FirebaseAuth.getInstance()

        tvProfileName = findViewById(R.id.tvProfileName)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)

        // Bottom navigation
        findViewById<LinearLayout>(R.id.btnMealPlan).setOnClickListener {
            startActivity(Intent(this, MealPlanActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.btnLogMeal).setOnClickListener {
            startActivity(Intent(this, LogMealActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.btnProfile).setOnClickListener {
            // Already on Profile
        }

        // Account settings
        findViewById<Button>(R.id.btnEditProfile).setOnClickListener {
            startActivity(Intent(this, EditProfileActivity::class.java))
        }

        findViewById<Button>(R.id.btnChangePassword).setOnClickListener {
            showChangePasswordDialog()
        }

        findViewById<Button>(R.id.btnHistory).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        findViewById<Button>(R.id.btnInformation).setOnClickListener {
            startActivity(Intent(this, InformationActivity::class.java))
        }

        // Support
        findViewById<Button>(R.id.btnCustomerService).setOnClickListener {
            startActivity(Intent(this, CustomerServiceActivity::class.java))
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            auth.signOut()

            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        loadProfile()
    }

    private fun loadProfile() {
        val user = auth.currentUser
        if (user == null) {
            Router.route(this)
            return
        }

        // Show the auth email right away; Firestore values replace it when they arrive.
        tvProfileEmail.text = user.email.orEmpty()

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                val fullName = doc.getString("fullName")?.trim().orEmpty()
                val email = doc.getString("email")?.trim().orEmpty()

                tvProfileName.text = fullName.ifEmpty { "User" }
                tvProfileEmail.text = email.ifEmpty { user.email.orEmpty() }
            }
            .addOnFailureListener { e ->
                Toast.makeText(
                    this,
                    "Unable to load profile: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // ---------- Change password ----------

    private fun showChangePasswordDialog() {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email.isNullOrEmpty()) {
            Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
            return
        }

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(50, 20, 50, 0)

        fun passwordField(hintText: String): EditText {
            val et = EditText(this)
            et.hint = hintText
            et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            et.setSingleLine()
            return et
        }

        val etCurrent = passwordField("Current password")
        val etNew = passwordField("New password")
        val etConfirm = passwordField("Confirm new password")

        layout.addView(etCurrent)
        layout.addView(etNew)
        layout.addView(etConfirm)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Change Password")
            .setView(layout)
            .setPositiveButton("Update", null) // overridden below so invalid input keeps it open
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            val btnUpdate = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

            btnUpdate.setOnClickListener {
                val current = etCurrent.text.toString()
                val newPass = etNew.text.toString()
                val confirm = etConfirm.text.toString()

                etCurrent.error = null
                etNew.error = null
                etConfirm.error = null

                when {
                    current.isEmpty() -> etCurrent.error = "Enter your current password"
                    newPass.length < 6 -> etNew.error = "At least 6 characters"
                    newPass == current -> etNew.error = "Must differ from current password"
                    newPass != confirm -> etConfirm.error = "Passwords do not match"
                    else -> {
                        btnUpdate.isEnabled = false

                        // Re-authenticate with the current password, then update.
                        val credential = EmailAuthProvider.getCredential(email, current)
                        user.reauthenticate(credential)
                            .addOnSuccessListener {
                                user.updatePassword(newPass)
                                    .addOnSuccessListener {
                                        Toast.makeText(
                                            this,
                                            "Password updated successfully!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        dialog.dismiss()
                                    }
                                    .addOnFailureListener { e ->
                                        btnUpdate.isEnabled = true
                                        Toast.makeText(
                                            this,
                                            e.localizedMessage ?: "Unable to update password",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            }
                            .addOnFailureListener { e ->
                                btnUpdate.isEnabled = true
                                etCurrent.error = "Current password is incorrect"
                                Toast.makeText(
                                    this,
                                    e.localizedMessage ?: "Re-authentication failed",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }
            }
        }
        dialog.show()
    }
}