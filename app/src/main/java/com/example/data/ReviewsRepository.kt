package com.example.data

import com.cinetra.shared.model.TitleReview
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

sealed interface ReviewValidationResult {
    data class Valid(val sanitizedName: String, val sanitizedText: String, val rating: Int) : ReviewValidationResult
    data class Invalid(val message: String) : ReviewValidationResult
}

object ReviewValidator {
    private val URL_REGEX = Regex(
        pattern = """(https?://\S+|www\.\S+|[a-z0-9\-]+\.(com|net|org|io|tv|me|xyz|site|info|cc|tk|ml|bd|in|pk|club|online|watch|stream|link)\b)""",
        option = RegexOption.IGNORE_CASE,
    )

    private val BLOCKED_COMPETITOR_TERMS = listOf(
        "moviebox",
        "movielinkbd",
        "movie link bd",
        "cinepulse",
        "vidgold",
        "mlsbd",
        "bflix",
        "fmovies",
        "123movies",
        "solarmovies",
        "putlocker",
        "soap2day",
        "sflix",
        "hdtoday",
        "yts",
        "thepiratebay",
        "piratebay",
        "1337x",
        "rarbg",
        "nyaa",
        "torrent",
        "magnet:?",
        "telegram.me",
        "t.me/",
    )

    fun validate(displayName: String, rating: Int, text: String): ReviewValidationResult {
        val name = displayName.trim().replace(Regex("\\s+"), " ")
        val body = text.trim().replace(Regex("\\s+"), " ")

        if (rating !in 1..5) {
            return ReviewValidationResult.Invalid("Select a star rating between 1 and 5.")
        }
        if (name.length < 2 || name.length > 40) {
            return ReviewValidationResult.Invalid("Display name must be 2 to 40 characters.")
        }
        if (body.length < 3 || body.length > 500) {
            return ReviewValidationResult.Invalid("Review must be 3 to 500 characters.")
        }
        if (containsBlockedContent(name) || containsBlockedContent(body)) {
            return ReviewValidationResult.Invalid("Links, URLs, and third-party site or app names are not allowed in reviews.")
        }
        return ReviewValidationResult.Valid(name, body, rating)
    }

    fun containsBlockedContent(raw: String): Boolean {
        if (URL_REGEX.containsMatchIn(raw)) return true
        val lower = raw.lowercase(Locale.US)
        val compact = lower.replace(Regex("[^a-z0-9]"), "")
        return BLOCKED_COMPETITOR_TERMS.any { term ->
            val compactTerm = term.replace(Regex("[^a-z0-9]"), "")
            lower.contains(term) || (compactTerm.length >= 4 && compact.contains(compactTerm))
        }
    }

    fun computeAverageAndCount(reviews: List<TitleReview>): Pair<Double, Int> {
        val active = reviews.filter { !it.archived && it.rating in 1..5 }
        if (active.isEmpty()) return 0.0 to 0
        val avg = active.sumOf { it.rating }.toDouble() / active.size
        return avg to active.size
    }
}

class ReviewsRepository(
    private val firestore: FirebaseFirestore,
) {
    fun observeReviews(tmdbIdKey: String): Flow<List<TitleReview>> = callbackFlow {
        val safeKey = tmdbIdKey.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
        if (safeKey.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val query = firestore.collection("reviews")
            .document(safeKey)
            .collection("items")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)

        var reg: ListenerRegistration? = null
        reg = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot?.documents.orEmpty()
                .mapNotNull { doc -> doc.toObjectWithServerTimestamp() }
                .filter { !it.archived }
            trySend(list)
        }
        awaitClose { reg?.remove() }
    }

    suspend fun upsertReview(
        tmdbIdKey: String,
        mediaType: String,
        authorKey: String,
        displayName: String,
        rating: Int,
        text: String,
    ): Result<Unit> {
        val validation = ReviewValidator.validate(displayName, rating, text)
        if (validation is ReviewValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(validation.message))
        }
        val valid = validation as ReviewValidationResult.Valid
        val safeKey = tmdbIdKey.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
        val safeAuthor = authorKey.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        if (safeKey.isBlank() || safeAuthor.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing title or profile identity."))
        }
        return runCatching {
            val docRef = firestore.collection("reviews")
                .document(safeKey)
                .collection("items")
                .document(safeAuthor)

            val existing = docRef.get().await()
            val authUid = FirebaseAuth.getInstance().currentUser?.uid
            val payload = hashMapOf<String, Any?>(
                "tmdbId" to safeKey,
                "mediaType" to if (mediaType == "tv") "tv" else "movie",
                "authorKey" to safeAuthor,
                "displayName" to valid.sanitizedName,
                "rating" to valid.rating,
                "text" to valid.sanitizedText,
                "archived" to false,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!authUid.isNullOrBlank()) {
                payload["authUid"] = authUid
            }
            if (!existing.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Unit
        }
    }

    suspend fun deleteOwnReview(
        tmdbIdKey: String,
        authorKey: String,
    ): Result<Unit> {
        val safeKey = tmdbIdKey.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
        val safeAuthor = authorKey.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        if (safeKey.isBlank() || safeAuthor.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid review reference."))
        }
        return runCatching {
            val docRef = firestore.collection("reviews")
                .document(safeKey)
                .collection("items")
                .document(safeAuthor)
            val currentUserUid = FirebaseAuth.getInstance().currentUser?.uid
            val snap = docRef.get().await()
            val docAuthUid = snap.getString("authUid")
            if (!currentUserUid.isNullOrBlank() && docAuthUid == currentUserUid) {
                docRef.delete().await()
            } else {
                // Soft-archive with zero-trust authorKey verification when signed-out Fan Card owns it
                docRef.update(
                    mapOf(
                        "authorKey" to safeAuthor,
                        "archived" to true,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Unit
        }
    }

    private fun DocumentSnapshot.toObjectWithServerTimestamp(): TitleReview? {
        return toObject(TitleReview::class.java)?.copy(
            id = id,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }
}
