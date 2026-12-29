package com.mealzy.app.ui.common

import com.mealzy.app.data.NotSignedInException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Listens while the screen is visible, and through a rotation. */
val whileVisible: SharingStarted = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)

/** Ends with [onError] instead of failing. Signing out is not an error: the login screen opens. */
fun <T : Any> Flow<T>.orNullOnError(onError: suspend (Throwable) -> Unit): Flow<T?> =
    map<T, T?> { it }.catch { if (it !is NotSignedInException) onError(it) }
