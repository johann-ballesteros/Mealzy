package com.example.simpleauthentication

import android.app.Activity
import android.content.Intent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

object Router {

    fun route(activity: Activity) {
        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            go(activity, MainActivity::class.java)
            return
        }

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->
                val completed = document.exists() &&
                        document.getBoolean("profileCompleted") == true

                if (completed) {
                    go(activity, MealPlanActivity::class.java)
                } else {
                    go(activity, InfosActivity::class.java)
                }
            }
            .addOnFailureListener {
                go(activity, MainActivity::class.java)
            }
    }

    private fun go(activity: Activity, target: Class<out Activity>) {
        val intent = Intent(activity, target)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        activity.startActivity(intent)
        activity.finish()
    }
}