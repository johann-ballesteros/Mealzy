package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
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
import java.util.Locale
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.Button

class ProfileActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var tvProfilePlan: TextView
    private lateinit var tvStatGoal: TextView
    private lateinit var tvStatWeight: TextView
    private lateinit var tvStatTarget: TextView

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
        tvProfilePlan = findViewById(R.id.tvProfilePlan)
        tvStatGoal = findViewById(R.id.tvStatGoal)
        tvStatWeight = findViewById(R.id.tvStatWeight)
        tvStatTarget = findViewById(R.id.tvStatTarget)

        // Bottom navigation
        BottomNav.setup(this, BottomNav.Tab.PROFILE)

        // Account settings
        findViewById<View>(R.id.btnEditProfile).setOnClickListener {
            startActivity(Intent(this, EditProfileActivity::class.java))
        }

        findViewById<View>(R.id.btnChangePassword).setOnClickListener {
            showChangePasswordDialog()
        }

        findViewById<View>(R.id.btnHistory).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        findViewById<View>(R.id.btnInformation).setOnClickListener {
            startActivity(Intent(this, InformationActivity::class.java))
        }

        findViewById<View>(R.id.btnTerms).setOnClickListener {
            startActivity(Intent(this, TermsActivity::class.java))
        }

        findViewById<View>(R.id.btnLogout).setOnClickListener {
            auth.signOut()

            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        AppToast.showPending(this)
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

                val goal = (doc.get("dailyCalorieGoal") as? Number)?.toInt()
                val weight = (doc.get("weight") as? Number)?.toDouble()
                val height = (doc.get("height") as? Number)?.toDouble()
                val age = (doc.get("age") as? Number)?.toInt()
                val goalWeight = (doc.get("goalWeight") as? Number)?.toDouble() // older accounts only
                val speed = (doc.get("weeklySpeed") as? Number)?.toDouble()
                val activity = doc.getString("activityLevel")
                val gender = doc.getString("gender")

                // New accounts store goalType; older ones are worked out from goalWeight.
                val goalType = CalorieCalculator.resolveGoalType(
                    doc.getString("goalType"), weight, goalWeight
                )

                tvStatGoal.text = goal?.let { "%,d".format(it) } ?: "—"
                tvStatWeight.text = weight?.let { formatKg(it) } ?: "—"
                tvStatTarget.text = when (goalType) {
                    CalorieCalculator.GOAL_LOSE -> "Lose"
                    CalorieCalculator.GOAL_GAIN -> "Gain"
                    CalorieCalculator.GOAL_MAINTAIN -> "Maintain"
                    else -> "—"
                }

                // Show the pace the user really gets. Older documents may hold a pace that the
                // calorie floor cut short, so it is worked out again from the saved data.
                var shownSpeed = speed
                if (goalType == CalorieCalculator.GOAL_LOSE && speed != null &&
                    gender != null && age != null && height != null &&
                    weight != null && activity != null
                ) {
                    val maintenance = CalorieCalculator.tdee(
                        CalorieCalculator.bmr(gender, weight, height, age), activity
                    )
                    val result = CalorieCalculator.dailyGoal(
                        gender, weight, height, age, activity, weight - 1.0, speed
                    )
                    shownSpeed = CalorieCalculator.effectivePace(gender, maintenance, result, speed)
                }

                // e.g. "Moderately Active · lose 0.5 kg/week"
                val parts = mutableListOf<String>()
                if (!activity.isNullOrEmpty()) parts.add(activity)
                when (goalType) {
                    CalorieCalculator.GOAL_LOSE ->
                        shownSpeed?.let { parts.add("lose ${formatKg(it)} kg/week") }
                    CalorieCalculator.GOAL_GAIN ->
                        shownSpeed?.let { parts.add("gain ${formatKg(it)} kg/week") }
                    CalorieCalculator.GOAL_MAINTAIN -> parts.add("maintain weight")
                }
                tvProfilePlan.text = parts.joinToString(" · ")
                tvProfilePlan.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
            }
            .addOnFailureListener { e ->
                AppToast.error(this, "Unable to load profile: ${e.message}")
            }
    }

    private fun formatKg(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    // ---------- Change password ----------

    private fun showChangePasswordDialog() {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email.isNullOrEmpty()) {
            AppToast.error(this, "Please log in again")
            return
        }

        val view = LayoutInflater.from(this).inflate(R.layout.dialog_change_password, null)
        val etCurrent = view.findViewById<EditText>(R.id.etPwCurrent)
        val etNew = view.findViewById<EditText>(R.id.etPwNew)
        val etConfirm = view.findViewById<EditText>(R.id.etPwConfirm)
        val tvError = view.findViewById<TextView>(R.id.tvPwError)
        val btnUpdate = view.findViewById<Button>(R.id.btnPwUpdate)
        val btnCancel = view.findViewById<Button>(R.id.btnPwCancel)

        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        fun showError(message: String) {
            tvError.text = message
            tvError.visibility = View.VISIBLE
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnUpdate.setOnClickListener {
            val current = etCurrent.text.toString()
            val newPass = etNew.text.toString()
            val confirm = etConfirm.text.toString()
            tvError.visibility = View.GONE

            when {
                current.isEmpty() -> showError("Enter your current password")
                newPass.length < 6 -> showError("New password must be at least 6 characters")
                newPass == current -> showError("New password must differ from your current password")
                newPass != confirm -> showError("New passwords do not match")
                else -> {
                    btnUpdate.isEnabled = false

                    // Re-authenticate with the current password, then update.
                    val credential = EmailAuthProvider.getCredential(email, current)
                    user.reauthenticate(credential)
                        .addOnSuccessListener {
                            user.updatePassword(newPass)
                                .addOnSuccessListener {
                                    dialog.dismiss()
                                    AppToast.success(this, "Password updated successfully")
                                }
                                .addOnFailureListener { e ->
                                    btnUpdate.isEnabled = true
                                    showError(e.localizedMessage ?: "Unable to update password")
                                }
                        }
                        .addOnFailureListener {
                            btnUpdate.isEnabled = true
                            showError("Current password is incorrect")
                        }
                }
            }
        }
        dialog.show()
    }
}