package com.mealzy.app.data

import android.util.Log
import com.google.android.gms.tasks.Task
import java.io.IOException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Waits for a Firestore write, without getting stuck offline.
 *
 * Firestore stores a write on the device straight away but only completes its [Task] when the
 * server confirms it, which never happens while offline. So the write counts as saved once it is
 * queued: immediately when offline, or after [SERVER_WAIT_MS] on a connection that is not answering.
 * Firestore syncs it later. A rejection that arrives in time is thrown.
 */
class WriteAwaiter(private val isOnline: () -> Boolean) {

    suspend fun await(write: Task<Void>) {
        write.addOnFailureListener { Log.w("Mealzy", "Firestore rejected a write", it) }
        withTimeoutOrNull(if (isOnline()) SERVER_WAIT_MS else 0L) { write.await() }
    }

    /** For writes that must have reached the server, such as deletions. Throws when that isn't certain. */
    suspend fun awaitServer(write: Task<Void>) {
        withTimeoutOrNull(CONFIRM_WAIT_MS) {
            write.await()
            true
        } ?: throw IOException("The server didn't answer. Check your connection and try again.")
    }

    private companion object {
        const val CONFIRM_WAIT_MS = 30_000L
        const val SERVER_WAIT_MS = 4_000L
    }
}
