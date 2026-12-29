package com.mealzy.app

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.mealzy.app.data.AuthRepository
import com.mealzy.app.data.FirebaseAuthRepository
import com.mealzy.app.data.FirestoreMealRepository
import com.mealzy.app.data.FirestoreUserRepository
import com.mealzy.app.data.FirestoreWeightRepository
import com.mealzy.app.data.MealRepository
import com.mealzy.app.data.NetworkUtils
import com.mealzy.app.data.OnlineFoodSource
import com.mealzy.app.data.UsdaFoodSource
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.data.WriteAwaiter

/** The objects all screens share. Tests swap in fakes. */
interface AppContainer {
    val auth: AuthRepository
    val users: UserRepository
    val meals: MealRepository
    val weights: WeightRepository
    val onlineFoods: OnlineFoodSource
    val isOnline: () -> Boolean
}

class FirebaseAppContainer(context: Context) : AppContainer {

    private val appContext = context.applicationContext
    override val isOnline: () -> Boolean = { NetworkUtils.isOnline(appContext) }

    private val firebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val writes = WriteAwaiter(isOnline)

    override val auth: AuthRepository by lazy { FirebaseAuthRepository(firebaseAuth) }
    override val users: UserRepository by lazy { FirestoreUserRepository(firebaseAuth, firestore, writes) }
    override val meals: MealRepository by lazy { FirestoreMealRepository(firebaseAuth, firestore, writes) }
    override val weights: WeightRepository by lazy { FirestoreWeightRepository(firebaseAuth, firestore, writes) }
    override val onlineFoods: OnlineFoodSource by lazy { UsdaFoodSource(BuildConfig.USDA_API_KEY) }
}

val Context.container: AppContainer get() = (applicationContext as MealzyApp).container
