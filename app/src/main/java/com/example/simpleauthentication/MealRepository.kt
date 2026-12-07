package com.example.simpleauthentication

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore

data class Meal(
    val id: String,
    val date: String,
    val mealType: String,
    val name: String,
    val kcal: Int
)

object MealRepository {

    /** Loads all meals logged by [uid] on [date] ("yyyy-MM-dd"), oldest first. */
    fun loadMealsForDate(
        uid: String,
        date: String,
        onResult: (List<Meal>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .collection("meals")
            .whereEqualTo("date", date)
            .get()
            .addOnSuccessListener { snapshot ->
                val meals = snapshot.documents
                    .sortedBy { (it.get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L }
                    .map { doc ->
                        Meal(
                            id = doc.id,
                            date = doc.getString("date") ?: date,
                            mealType = doc.getString("mealType") ?: "",
                            name = doc.getString("name") ?: "",
                            kcal = (doc.get("kcal") as? Number)?.toInt() ?: 0
                        )
                    }
                onResult(meals)
            }
            .addOnFailureListener { onError(it) }
    }
}