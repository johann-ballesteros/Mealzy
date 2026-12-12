package com.example.simpleauthentication

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

object MealStatus {
    const val PLANNED = "planned"
    const val CONSUMED = "consumed"
}

data class Meal(
    val id: String = "",
    val date: String,          // "yyyy-MM-dd"
    val mealType: String,      // "Breakfast" / "Lunch" / "Dinner" / "Snacks"
    val name: String,
    val kcal: Int,
    val createdAt: Timestamp = Timestamp.now(),
    val status: String = MealStatus.CONSUMED
)

object MealRepository {

    private fun db() = FirebaseFirestore.getInstance()

    private fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    private fun mealsCollection(uid: String) =
        db().collection("users").document(uid).collection("meals")

    private fun DocumentSnapshot.toMeal(): Meal = Meal(
        id = id,
        date = getString("date") ?: "",
        mealType = getString("mealType") ?: "",
        name = getString("name") ?: "",
        kcal = (get("kcal") as? Number)?.toInt() ?: 0,
        createdAt = getTimestamp("createdAt") ?: Timestamp(0, 0),
        status = getString("status") ?: MealStatus.CONSUMED
    )

    /**
     * Saves [meal] under users/{uid}/meals. The [Meal.id] you pass is ignored;
     * Firestore generates the document id, which is returned on success.
     */
    fun addMeal(meal: Meal, onDone: (Result<String>) -> Unit) {
        val uid = currentUid()
        if (uid == null) {
            onDone(Result.failure(IllegalStateException("Not logged in")))
            return
        }

        val doc = mealsCollection(uid).document()
        val data = hashMapOf<String, Any>(
            "date" to meal.date,
            "mealType" to meal.mealType,
            "name" to meal.name,
            "kcal" to meal.kcal,
            "createdAt" to meal.createdAt,
            "status" to meal.status
        )

        doc.set(data)
            .addOnSuccessListener { onDone(Result.success(doc.id)) }
            .addOnFailureListener { onDone(Result.failure(it)) }
    }

    /** Updates only name and kcal of an existing meal; date, type and createdAt are untouched. */
    fun updateMeal(id: String, name: String, kcal: Int, onDone: (Result<Unit>) -> Unit) {
        val uid = currentUid()
        if (uid == null) {
            onDone(Result.failure(IllegalStateException("Not logged in")))
            return
        }

        val updates = hashMapOf<String, Any>(
            "name" to name,
            "kcal" to kcal
        )

        mealsCollection(uid).document(id)
            .update(updates)
            .addOnSuccessListener { onDone(Result.success(Unit)) }
            .addOnFailureListener { onDone(Result.failure(it)) }
    }

    /**
     * Updates name, kcal and mealType of an existing meal (used by the edit sheet).
     * date, createdAt and status are untouched.
     */
    fun updateMealDetails(
        id: String,
        name: String,
        kcal: Int,
        mealType: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        val uid = currentUid()
        if (uid == null) {
            onDone(Result.failure(IllegalStateException("Not logged in")))
            return
        }

        val updates = hashMapOf<String, Any>(
            "name" to name,
            "kcal" to kcal,
            "mealType" to mealType
        )

        mealsCollection(uid).document(id)
            .update(updates)
            .addOnSuccessListener { onDone(Result.success(Unit)) }
            .addOnFailureListener { onDone(Result.failure(it)) }
    }

    fun deleteMeal(id: String, onDone: (Result<Unit>) -> Unit) {
        val uid = currentUid()
        if (uid == null) {
            onDone(Result.failure(IllegalStateException("Not logged in")))
            return
        }

        mealsCollection(uid).document(id)
            .delete()
            .addOnSuccessListener { onDone(Result.success(Unit)) }
            .addOnFailureListener { onDone(Result.failure(it)) }
    }

    /**
     * Flips a PLANNED meal to CONSUMED inside a transaction, so tapping twice
     * can never count it twice. Result is true if it changed, false if it was already consumed.
     */
    fun consumeMeal(id: String, onDone: (Result<Boolean>) -> Unit) {
        val uid = currentUid()
        if (uid == null) {
            onDone(Result.failure(IllegalStateException("Not logged in")))
            return
        }

        val ref = mealsCollection(uid).document(id)

        db().runTransaction { transaction ->
            val snap = transaction.get(ref)
            val status = snap.getString("status") ?: MealStatus.CONSUMED
            if (status == MealStatus.PLANNED) {
                transaction.update(ref, "status", MealStatus.CONSUMED)
                true
            } else {
                false
            }
        }
            .addOnSuccessListener { changed -> onDone(Result.success(changed)) }
            .addOnFailureListener { onDone(Result.failure(it)) }
    }

    /** Meals for [date] ("yyyy-MM-dd"), oldest first. Errors are passed to [onError]. */
    fun getMealsForDate(
        date: String,
        onResult: (List<Meal>) -> Unit,
        onError: (Exception) -> Unit = {}
    ) {
        val uid = currentUid()
        if (uid == null) {
            onError(IllegalStateException("Not logged in"))
            return
        }
        queryByDate(uid, date, onResult, onError)
    }

    /** Most recent [limit] meals across all dates, newest first. */
    fun getRecentMeals(
        limit: Int,
        onResult: (List<Meal>) -> Unit,
        onError: (Exception) -> Unit = {}
    ) {
        val uid = currentUid()
        if (uid == null) {
            onError(IllegalStateException("Not logged in"))
            return
        }

        mealsCollection(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .addOnSuccessListener { snapshot -> onResult(snapshot.documents.map { it.toMeal() }) }
            .addOnFailureListener { onError(it) }
    }

    /**
     * Kept so MealPlanActivity keeps compiling unchanged.
     * Prefer [getMealsForDate] in new code.
     */
    fun loadMealsForDate(
        uid: String,
        date: String,
        onResult: (List<Meal>) -> Unit,
        onError: (Exception) -> Unit
    ) = queryByDate(uid, date, onResult, onError)

    // Sorting happens client-side so no composite Firestore index is needed.
    // Seconds then nanoseconds, so meals logged in the same second keep a stable order.
    private fun queryByDate(
        uid: String,
        date: String,
        onResult: (List<Meal>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        mealsCollection(uid)
            .whereEqualTo("date", date)
            .get()
            .addOnSuccessListener { snapshot ->
                onResult(
                    snapshot.documents
                        .map { it.toMeal() }
                        .sortedWith(
                            compareBy<Meal>({ it.createdAt.seconds }, { it.createdAt.nanoseconds })
                        )
                )
            }
            .addOnFailureListener { onError(it) }
    }
}