package com.example.sports

import com.cinetra.shared.model.SportsMatchFixture
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Read-only Firestore repository for Admin-published match fixtures (`live_sports_matches`).
 * Honest empty list when no fixtures are published — NEVER invents fixtures or scores.
 */
class SportsMatchesRepository(
    private val db: FirebaseFirestore?,
) {
    suspend fun fetchPublishedMatches(): List<SportsMatchFixture> {
        val firestore = db ?: return emptyList()
        return runCatching {
            val snap = firestore.collection(COLLECTION)
                .whereEqualTo("published", true)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                val raw = doc.toObject(SportsMatchFixture::class.java) ?: return@mapNotNull null
                raw.copy(id = raw.id.ifBlank { doc.id })
            }
        }.getOrElse { emptyList() }
    }

    companion object {
        const val COLLECTION = "live_sports_matches"
    }
}
