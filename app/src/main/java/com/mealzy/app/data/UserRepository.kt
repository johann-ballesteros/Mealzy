package com.mealzy.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.mealzy.app.domain.BodyProfile
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.GoalPlanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** A saved profile. Measurements are null until onboarding is finished. */
data class UserProfile(
    val fullName: String = "",
    val email: String = "",
    val gender: String? = null,
    val age: Int? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val activityLevel: String? = null,
    val goalType: String? = null,
    val weeklySpeed: Double? = null,
    val dailyCalorieGoal: Int? = null,
    val completed: Boolean = false
) {
    val calorieGoal: Int get() = dailyCalorieGoal ?: DEFAULT_CALORIE_GOAL

    /** The goal this person would get at another weight, or null when the profile is incomplete. */
    fun planAt(weightKg: Double): GoalPlan? {
        val goal = goalType ?: return null
        val pace = if (CalorieCalculator.needsPace(goal)) weeklySpeed ?: return null else 0.0
        val body = BodyProfile(
            gender = gender ?: return null,
            age = age ?: return null,
            heightCm = heightCm ?: return null,
            weightKg = weightKg,
            activityLevel = activityLevel ?: return null
        )
        return GoalPlanner.plan(body, goal, pace)
    }

    companion object {
        const val DEFAULT_CALORIE_GOAL = 2000
    }
}

/** The signed-in user's profile. Every call throws [NotSignedInException] when nobody is signed in. */
interface UserRepository {
    suspend fun profile(): UserProfile
    fun observeProfile(): Flow<UserProfile>

    /** Creates the profile of a new account; onboarding fills in the rest. */
    suspend fun create(fullName: String, email: String, username: String)

    /** Saves the measurements and goal, and marks onboarding as finished. Throws for a blocked goal. */
    suspend fun savePlan(plan: GoalPlan, fullName: String? = null)

    /** Changes only the current weight. The calorie goal stays as it is. */
    suspend fun saveWeight(kg: Double)

    /** Deletes the profile, meals and weight log on the server. Needs internet; throws when it can't finish. */
    suspend fun deleteAllData()
}

class FirestoreUserRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val writes: WriteAwaiter
) : UserRepository {

    private fun document(): DocumentReference = db.collection("users").document(auth.requireUid())

    override suspend fun profile(): UserProfile = document().get().await().toProfile()

    override fun observeProfile(): Flow<UserProfile> = flow {
        emitAll(document().snapshots().map { it.toProfile() })
    }

    override suspend fun create(fullName: String, email: String, username: String) = writes.await(
        document().set(
            mapOf(
                "fullName" to fullName,
                "email" to email,
                "username" to username,
                "profileCompleted" to false
            )
        )
    )

    override suspend fun savePlan(plan: GoalPlan, fullName: String?) {
        require(plan.block == null) { "Goal is not allowed: ${plan.block}" }
        val data = hashMapOf<String, Any>(
            "gender" to plan.body.gender,
            "age" to plan.body.age,
            "activityLevel" to plan.body.activityLevel,
            "weight" to plan.body.weightKg,
            "height" to plan.body.heightCm,
            "goalType" to plan.goalType,
            "weeklySpeed" to plan.weeklySpeed,
            "dailyCalorieGoal" to plan.targetKcal,
            "profileCompleted" to true
        )
        if (fullName != null) data["fullName"] = fullName
        // Merging keeps the other fields and works even if the document is missing.
        writes.await(document().set(data, SetOptions.merge()))
    }

    override suspend fun saveWeight(kg: Double) =
        writes.await(document().set(mapOf("weight" to kg), SetOptions.merge()))

    override suspend fun deleteAllData() {
        val user = document()
        // The profile goes last, so an interrupted deletion can be started again.
        for (name in listOf("meals", "weights")) deleteAll(user.collection(name))
        writes.awaitServer(user.delete())
    }

    private suspend fun deleteAll(collection: CollectionReference) {
        while (true) {
            // Asked from the server: the phone may not know about every document.
            val documents = collection.limit(BATCH).get(Source.SERVER).await().documents
            if (documents.isEmpty()) return
            val batch = db.batch()
            documents.forEach { batch.delete(it.reference) }
            writes.awaitServer(batch.commit())
            if (documents.size < BATCH) return
        }
    }

    private companion object {
        const val BATCH = 400L // Firestore allows 500 writes at once
    }

    private fun DocumentSnapshot.toProfile(): UserProfile {
        val weight = (get("weight") as? Number)?.toDouble()
        val goalWeight = (get("goalWeight") as? Number)?.toDouble() // older accounts only
        return UserProfile(
            fullName = getString("fullName")?.trim().orEmpty(),
            email = getString("email")?.trim().orEmpty(),
            gender = getString("gender"),
            age = (get("age") as? Number)?.toInt(),
            heightCm = (get("height") as? Number)?.toDouble(),
            weightKg = weight,
            activityLevel = getString("activityLevel"),
            goalType = CalorieCalculator.resolveGoalType(getString("goalType"), weight, goalWeight),
            weeklySpeed = (get("weeklySpeed") as? Number)?.toDouble(),
            dailyCalorieGoal = (get("dailyCalorieGoal") as? Number)?.toInt(),
            completed = getBoolean("profileCompleted") == true
        )
    }
}
