package com.mealzy.app.data

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.mealzy.app.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WriteAwaiterTest {

    @get:Rule val main = MainDispatcherRule()

    private val neverConfirmed = TaskCompletionSource<Void>().task

    @Test
    fun offlineWritesCountAsSavedAtOnce() = runTest(main.dispatcher) {
        WriteAwaiter { false }.await(neverConfirmed)
        assertEquals(0L, currentTime)
    }

    @Test
    fun aConnectionThatDoesNotAnswerStopsBlockingAfterFourSeconds() = runTest(main.dispatcher) {
        WriteAwaiter { true }.await(neverConfirmed)
        assertEquals(4_000L, currentTime)
    }

    @Test
    fun rejectedWritesAreReported() = runTest(main.dispatcher) {
        val result = runCatching {
            WriteAwaiter { true }.await(Tasks.forException(IOException("denied")))
        }
        assertTrue(result.exceptionOrNull() is IOException)
    }

    @Test
    fun deletionsMustBeConfirmedByTheServer() = runTest(main.dispatcher) {
        val awaiter = WriteAwaiter { true }
        awaiter.awaitServer(Tasks.forResult(null))
        val result = runCatching { awaiter.awaitServer(neverConfirmed) }
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(30_000L, currentTime)
    }
}
