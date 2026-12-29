package com.mealzy.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.mealzy.app.domain.Macros
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** The signed-in user's meals. Every call throws [NotSignedInException] when nobody is signed in. */
interface MealRepository {

    /** Meals of one day, oldest first. Emits again whenever they change, also while offline. */
    fun observeDay(date: LocalDate): Flow<List<Meal>>

    /** Meals dated [from] or later, in no particular order. */
    suspend fun mealsSince(from: LocalDate): List<Meal>

    suspend fun hasMealsBefore(date: LocalDate): Boolean

    /** Saves [meal] under a new id; [Meal.id] is ignored. */
    suspend fun add(meal: Meal)

    /** A null [macros] leaves the stored ones as they are. */
    suspend fun update(id: String, name: String, kcal: Int, mealType: String, macros: Macros?)

    /** Setting the status twice changes nothing, so a double tap can't count a meal twice. */
    suspend fun markConsumed(id: String)

    suspend fun delete(id: String)
}

class FirestoreMealRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val writes: WriteAwaiter
) : MealRepository {

    private fun meals(): CollectionReference =
        db.collection("users").document(auth.requireUid()).collection("meals")

    // Sorted here instead of in the query, so no composite Firestore index is needed.
    override fun observeDay(date: LocalDate): Flow<List<Meal>> = flow {
        emitAll(
            meals().whereEqualTo("date", date.toString()).snapshots()
                .map { snapshot -> snapshot.documents.map { it.toMeal() }.sortedBy { it.createdAt } }
        )
    }

    override suspend fun mealsSince(from: LocalDate): List<Meal> =
        meals().whereGreaterThanOrEqualTo("date", from.toString()).get().await()
            .documents.map { it.toMeal() }

    override suspend fun hasMealsBefore(date: LocalDate): Boolean =
        !meals().whereLessThan("date", date.toString()).limit(1).get().await().isEmpty

    override suspend fun add(meal: Meal) = writes.await(
        meals().document().set(
            mapOf(
                "date" to meal.date,
                "mealType" to meal.mealType,
                "name" to meal.name,
                "kcal" to meal.kcal,
                "createdAt" to meal.createdAt,
                "status" to meal.status
            ) + meal.macros.toFields()
        )
    )

    override suspend fun update(
        id: String, name: String, kcal: Int, mealType: String, macros: Macros?
    ) = writes.await(
        meals().document(id).update(
            mapOf("name" to name, "kcal" to kcal, "mealType" to mealType) + macros.toFields()
        )
    )

    override suspend fun markConsumed(id: String) =
        writes.await(meals().document(id).update("status", MealStatus.CONSUMED))

    override suspend fun delete(id: String) = writes.await(meals().document(id).delete())

    private fun DocumentSnapshot.toMeal() = Meal(
        id = id,
        date = getString("date").orEmpty(),
        mealType = getString("mealType").orEmpty(),
        name = getString("name").orEmpty(),
        kcal = (get("kcal") as? Number)?.toInt() ?: 0,
        createdAt = getTimestamp("createdAt") ?: Timestamp(0, 0),
        status = getString("status") ?: MealStatus.CONSUMED, // meals from before planning existed
        macros = toMacros()
    )

    private fun DocumentSnapshot.toMacros(): Macros? {
        fun grams(field: String) = (get(field) as? Number)?.toDouble()
        return Macros(
            protein = grams("protein") ?: return null,
            carbs = grams("carbs") ?: return null,
            fat = grams("fat") ?: return null
        )
    }

    private fun Macros?.toFields(): Map<String, Any> =
        if (this == null) emptyMap() else mapOf("protein" to protein, "carbs" to carbs, "fat" to fat)
}
