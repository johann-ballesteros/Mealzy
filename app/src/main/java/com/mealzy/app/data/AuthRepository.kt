package com.mealzy.app.data

import android.util.Log
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

class NotSignedInException : IllegalStateException("Not signed in")

class WrongPasswordException(cause: Throwable) : Exception(cause)

fun FirebaseAuth.requireUid(): String = currentUser?.uid ?: throw NotSignedInException()

interface AuthRepository {
    val isSignedIn: Boolean
    val email: String?

    /** The current state first, then every change. */
    val signedIn: Flow<Boolean>

    suspend fun signIn(email: String, password: String)
    suspend fun register(email: String, password: String)

    /** Removes the account that was just registered, e.g. when its profile can't be saved. */
    suspend fun undoRegistration()

    /** Throws [WrongPasswordException] when [current] is not the account's password. */
    suspend fun changePassword(current: String, new: String)

    /** Emails a reset link. Doesn't tell whether an account exists, so nobody can probe for emails. */
    suspend fun sendPasswordReset(email: String)

    /** Needed before deleting the account. Throws [WrongPasswordException] like [changePassword]. */
    suspend fun confirmPassword(password: String)

    /** Deletes the sign-in account for good. Delete the user's data first: this ends the access to it. */
    suspend fun deleteAccount()

    fun signOut()
}

class FirebaseAuthRepository(private val auth: FirebaseAuth) : AuthRepository {

    override val isSignedIn: Boolean get() = auth.currentUser != null
    override val email: String? get() = auth.currentUser?.email

    override val signedIn: Flow<Boolean> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser != null) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    override suspend fun register(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()
    }

    override suspend fun undoRegistration() {
        try {
            auth.currentUser?.delete()?.await()
        } finally {
            auth.signOut()
        }
    }

    override suspend fun changePassword(current: String, new: String) {
        confirmPassword(current)
        currentUser().updatePassword(new).await()
    }

    override suspend fun sendPasswordReset(email: String) {
        try {
            auth.sendPasswordResetEmail(email).await()
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.i("Mealzy", "Password reset for an unknown account", e)
        }
    }

    override suspend fun confirmPassword(password: String) {
        val user = currentUser()
        val email = user.email ?: throw NotSignedInException()
        try {
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw WrongPasswordException(e)
        }
    }

    override suspend fun deleteAccount() {
        currentUser().delete().await()
        auth.signOut()
    }

    private fun currentUser(): FirebaseUser = auth.currentUser ?: throw NotSignedInException()

    override fun signOut() = auth.signOut()
}
