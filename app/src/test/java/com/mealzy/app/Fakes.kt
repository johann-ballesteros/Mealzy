package com.mealzy.app

import com.google.firebase.Timestamp
import com.mealzy.app.data.AuthRepository
import com.mealzy.app.data.FoodItem
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealRepository
import com.mealzy.app.data.MealStatus
import com.mealzy.app.data.MealTypes
import com.mealzy.app.data.OnlineFoodSource
import com.mealzy.app.data.UserProfile
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.Macros
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory app: everything a screen needs, without Firebase or internet. */
class FakeContainer : AppContainer {
    override val auth = FakeAuth()
    override val users = FakeUsers()
    override val meals = FakeMeals()
    override val weights = FakeWeights()
    override val onlineFoods = FakeOnlineFoods()
    var online = true
    override val isOnline = { online }
}

class TestApp : MealzyApp() {
    override val container = FakeContainer()
}

class FakeAuth : AuthRepository {
    override val signedIn = MutableStateFlow(true)
    override val isSignedIn get() = signedIn.value
    override var email: String? = "ana@example.com"
    var password = "secret1"
    var error: Exception? = null
    var registrationUndone = false

    override suspend fun signIn(email: String, password: String) {
        error?.let { throw it }
        signedIn.value = true
    }

    override suspend fun register(email: String, password: String) = signIn(email, password)

    override suspend fun undoRegistration() {
        registrationUndone = true
        signedIn.value = false
    }

    override suspend fun changePassword(current: String, new: String) {
        error?.let { throw it }
        confirmPassword(current)
        password = new
    }

    val resetEmails = mutableListOf<String>()
    var deleted = false

    override suspend fun sendPasswordReset(email: String) {
        error?.let { throw it }
        resetEmails += email
    }

    override suspend fun confirmPassword(password: String) {
        error?.let { throw it }
        if (password != this.password) throw com.mealzy.app.data.WrongPasswordException(Exception())
    }

    override suspend fun deleteAccount() {
        deleted = true
        signedIn.value = false
    }

    override fun signOut() {
        signedIn.value = false
    }
}

class FakeUsers : UserRepository {
    val profile = MutableStateFlow(
        UserProfile(
            fullName = "Ana Reyes", email = "ana@example.com", gender = "Female", age = 24,
            heightCm = 162.0, weightKg = 58.5, activityLevel = "Moderately Active",
            goalType = "Lose Weight", weeklySpeed = 0.25, dailyCalorieGoal = 1800, completed = true
        )
    )
    var readError: Exception? = null
    var writeError: Exception? = null
    val savedPlans = mutableListOf<Pair<GoalPlan, String?>>()
    val created = mutableListOf<String>()

    override suspend fun profile(): UserProfile = observeProfile().first()

    override fun observeProfile(): Flow<UserProfile> =
        profile.map { value -> readError?.let { throw it } ?: value }

    override suspend fun create(fullName: String, email: String, username: String) {
        writeError?.let { throw it }
        created += fullName
    }

    override suspend fun savePlan(plan: GoalPlan, fullName: String?) {
        require(plan.block == null)
        writeError?.let { throw it }
        savedPlans += plan to fullName
        profile.update {
            it.copy(
                weightKg = plan.body.weightKg, goalType = plan.goalType,
                weeklySpeed = plan.weeklySpeed, dailyCalorieGoal = plan.targetKcal
            )
        }
    }

    var dataDeleted = false
    var beforeDelete: suspend () -> Unit = {}

    override suspend fun deleteAllData() {
        beforeDelete()
        writeError?.let { throw it }
        dataDeleted = true
    }

    override suspend fun saveWeight(kg: Double) {
        writeError?.let { throw it }
        profile.update { it.copy(weightKg = kg) }
    }
}

class FakeMeals : MealRepository {
    val all = MutableStateFlow<List<Meal>>(emptyList())
    var writeError: Exception? = null
    var readError: Exception? = null
    var beforeWrite: suspend () -> Unit = {}

    override fun observeDay(date: LocalDate): Flow<List<Meal>> = all.map { list ->
        readError?.let { throw it }
        list.filter { it.date == date.toString() }
    }

    override suspend fun mealsSince(from: LocalDate): List<Meal> {
        readError?.let { throw it }
        return all.value.filter { it.date >= from.toString() }
    }

    override suspend fun hasMealsBefore(date: LocalDate) = all.value.any { it.date < date.toString() }

    override suspend fun add(meal: Meal) = write { it + meal.copy(id = "new${it.size}") }

    override suspend fun update(
        id: String, name: String, kcal: Int, mealType: String, macros: Macros?
    ) = change(id) {
        it.copy(name = name, kcal = kcal, mealType = mealType, macros = macros ?: it.macros)
    }

    override suspend fun markConsumed(id: String) = change(id) { it.copy(status = MealStatus.CONSUMED) }

    override suspend fun delete(id: String) = write { list -> list.filterNot { it.id == id } }

    private suspend fun change(id: String, change: (Meal) -> Meal) =
        write { list -> list.map { if (it.id == id) change(it) else it } }

    private suspend fun write(change: (List<Meal>) -> List<Meal>) {
        beforeWrite()
        writeError?.let { throw it }
        all.update(change)
    }
}

class FakeWeights : WeightRepository {
    val all = MutableStateFlow<List<WeightEntry>>(emptyList())
    var writeError: Exception? = null
    var readError: Exception? = null

    override fun observeRecent(limit: Long): Flow<List<WeightEntry>> = all.map { list ->
        readError?.let { throw it }
        list.sortedByDescending { it.date }.take(limit.toInt())
    }

    override suspend fun latest(): WeightEntry? {
        readError?.let { throw it }
        return all.value.maxByOrNull { it.date }
    }

    override suspend fun save(entry: WeightEntry) {
        writeError?.let { throw it }
        all.update { list -> list.filterNot { it.date == entry.date } + entry }
    }

    override suspend fun delete(date: LocalDate) {
        writeError?.let { throw it }
        all.update { list -> list.filterNot { it.date == date } }
    }
}

class FakeOnlineFoods : OnlineFoodSource {
    var results = emptyList<FoodItem>()
    var error: Exception? = null
    val queries = mutableListOf<String>()

    override suspend fun search(query: String, limit: Int): List<FoodItem> {
        queries += query
        error?.let { throw it }
        return results
    }
}

fun meal(
    id: String, date: LocalDate, kcal: Int, name: String = "Adobo",
    type: String = MealTypes.LUNCH, consumed: Boolean = false, macros: Macros? = null
) = Meal(
    id, date.toString(), type, name, kcal, Timestamp(0, 0),
    if (consumed) MealStatus.CONSUMED else MealStatus.PLANNED, macros
)
