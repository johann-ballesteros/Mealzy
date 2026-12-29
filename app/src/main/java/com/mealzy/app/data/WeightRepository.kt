package com.mealzy.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class WeightEntry(val date: LocalDate, val kg: Double)

/** The signed-in user's weight log, one entry per day. Throws [NotSignedInException] like the others. */
interface WeightRepository {

    /** The latest [limit] entries, newest first. Emits again whenever they change. */
    fun observeRecent(limit: Long): Flow<List<WeightEntry>>

    /** The newest entry, from the server when it can be reached. Null when the log is empty. */
    suspend fun latest(): WeightEntry?

    /** Replaces the entry of the same day, if there is one. */
    suspend fun save(entry: WeightEntry)

    suspend fun delete(date: LocalDate)
}

class FirestoreWeightRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val writes: WriteAwaiter
) : WeightRepository {

    private fun weights(): CollectionReference =
        db.collection("users").document(auth.requireUid()).collection("weights")

    override fun observeRecent(limit: Long): Flow<List<WeightEntry>> = flow {
        emitAll(
            weights().orderBy("date", Query.Direction.DESCENDING).limit(limit).snapshots()
                .map { snapshot -> snapshot.documents.mapNotNull { it.toEntry() } }
        )
    }

    override suspend fun latest(): WeightEntry? =
        weights().orderBy("date", Query.Direction.DESCENDING).limit(1).get().await()
            .documents.firstOrNull()?.toEntry()

    private fun DocumentSnapshot.toEntry(): WeightEntry? {
        val date = runCatching { LocalDate.parse(id) }.getOrNull()
        val kg = (get("kg") as? Number)?.toDouble()
        return if (date == null || kg == null) null else WeightEntry(date, kg)
    }

    override suspend fun save(entry: WeightEntry) {
        val date = entry.date.toString()
        writes.await(weights().document(date).set(mapOf("date" to date, "kg" to entry.kg)))
    }

    override suspend fun delete(date: LocalDate) =
        writes.await(weights().document(date.toString()).delete())
}
