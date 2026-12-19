package com.cinetra.admin.viewmodel

import com.cinetra.shared.model.LiveSportsConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

/**
 * Explicit publish state for Admin Live Sports so the UI never gets stuck on "Publishing...".
 */
sealed interface LiveSportsPublishState {
    data object Idle : LiveSportsPublishState

    data class Publishing(
        val currentChunk: Int,
        val totalChunks: Int,
        val phase: String,
    ) : LiveSportsPublishState {
        val progressFraction: Float
            get() = when {
                totalChunks <= 0 -> 0f
                currentChunk <= 0 -> 0.05f
                else -> (currentChunk.toFloat() / (totalChunks + 1).toFloat()).coerceIn(0.05f, 0.95f)
            }
    }

    data class Success(
        val channelCount: Int,
        val chunksCount: Int,
        val sourceType: String,
        val staleDeletedCount: Int = 0,
        val warning: String? = null,
    ) : LiveSportsPublishState

    data class Error(
        val message: String,
        val canRetry: Boolean = true,
    ) : LiveSportsPublishState
}

/**
 * Outcome returned by [com.cinetra.admin.data.CinetraAdminRepository.publishLiveSportsPlaylist].
 */
data class LiveSportsPublishOutcome(
    val channelCount: Int,
    val chunksCount: Int,
    val sourceType: String,
    val staleDeletedCount: Int = 0,
    val cleanupWarning: String? = null,
)

/**
 * Pure Kotlin helpers for Admin Live Sports publish validation, chunk cleanup, progress text,
 * timeout/error formatting, and state transitions. Unit-tested on the JVM without Android/Firestore.
 */
object LiveSportsPublishLogic {

    const val BOOTSTRAP_ADMIN_EMAIL = "admincinetra@gmail.com"
    const val CHUNK_WRITE_TIMEOUT_MS = 25_000L
    const val META_OP_TIMEOUT_MS = 15_000L

    fun formatProgressLabel(state: LiveSportsPublishState.Publishing): String {
        return when {
            state.phase.isNotBlank() -> state.phase
            state.totalChunks > 0 && state.currentChunk > 0 ->
                "Publishing chunk ${state.currentChunk}/${state.totalChunks}..."
            else -> "Publishing..."
        }
    }

    /**
     * Validates that the current Firebase Auth session is signed in and authorized as Admin
     * before attempting any Firestore writes. Returns null if valid, or a clear UI message otherwise.
     */
    fun validateAdminSession(
        isSignedIn: Boolean,
        email: String?,
        emailVerified: Boolean,
        hasAdminRecord: Boolean,
    ): String? {
        if (!isSignedIn) {
            return "Not signed in. Please sign in with $BOOTSTRAP_ADMIN_EMAIL and try again."
        }
        val normalizedEmail = email?.trim()?.lowercase().orEmpty()
        if (hasAdminRecord) {
            return null
        }
        if (normalizedEmail == BOOTSTRAP_ADMIN_EMAIL && emailVerified) {
            return null
        }
        if (normalizedEmail == BOOTSTRAP_ADMIN_EMAIL && !emailVerified) {
            return "Admin email ($BOOTSTRAP_ADMIN_EMAIL) is not verified in Firebase Auth. Please verify your email or sign in again."
        }
        return "Signed in as ${email.orEmpty().ifBlank { "unknown account" }}, not an authorized admin ($BOOTSTRAP_ADMIN_EMAIL). Please sign in with the admin account."
    }

    /**
     * Computes stale chunk document IDs that exist in Firestore and are NOT part of the newly
     * published chunk set (e.g. re-publishing 6 chunks when 8 existed deletes chunk_6 and chunk_7).
     */
    fun computeStaleChunkIds(
        existingIds: Collection<String>,
        newChunkIds: Set<String>,
    ): List<String> {
        return existingIds
            .asSequence()
            .filter { it.isNotBlank() && it !in newChunkIds }
            .distinct()
            .sorted()
            .toList()
    }

    fun isPermissionDenied(error: Throwable): Boolean {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .any { it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }
    }

    fun isTimeout(error: Throwable): Boolean {
        return generateSequence(error) { it.cause }
            .any {
                it is TimeoutCancellationException ||
                    (it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
            }
    }

    fun formatCodeError(
        codeName: String?,
        rawMessage: String?,
        databaseId: String,
        userEmail: String?,
        phase: String,
    ): String {
        val dbLabel = databaseId.ifBlank { "named-db" }
        val userLabel = userEmail?.takeIf { it.isNotBlank() } ?: "signed-out"
        return when (codeName) {
            "TIMEOUT" ->
                "[TIMEOUT] Timed out during $phase. Check internet connection or Firestore rules deployment and tap Retry. (db=$dbLabel, user=$userLabel)"

            "PERMISSION_DENIED" ->
                "[PERMISSION_DENIED] ${rawMessage ?: "Admin write denied"} during $phase. Verify you are signed in as $BOOTSTRAP_ADMIN_EMAIL and that firestore.rules are deployed to $dbLabel. (user=$userLabel)"

            "UNAVAILABLE", "DEADLINE_EXCEEDED" ->
                "[$codeName] ${rawMessage ?: "Firestore unavailable"} during $phase. Check connection and tap Retry. (db=$dbLabel, user=$userLabel)"

            null, "" ->
                "${rawMessage ?: "Failed to publish Live Sports."} (phase=$phase, db=$dbLabel, user=$userLabel)"

            else ->
                "[$codeName] ${rawMessage ?: "Publish failed"} during $phase. (db=$dbLabel, user=$userLabel)"
        }
    }

    fun formatPublishError(
        error: Throwable,
        databaseId: String,
        userEmail: String?,
        phase: String,
    ): String {
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when {
            error is TimeoutCancellationException ->
                formatCodeError("TIMEOUT", error.message, databaseId, userEmail, phase)
            fe != null ->
                formatCodeError(fe.code.name, fe.message, databaseId, userEmail, phase)
            else ->
                formatCodeError(null, error.localizedMessage ?: error.message, databaseId, userEmail, phase)
        }
    }

    /**
     * Pure state-machine runner for publishing Live Sports.
     * Guarantees the state always exits [LiveSportsPublishState.Publishing] into either
     * [LiveSportsPublishState.Success] or [LiveSportsPublishState.Error] (or [LiveSportsPublishState.Idle] on external cancellation).
     */
    suspend fun runPublishFlow(
        totalChunks: Int,
        databaseId: String,
        userEmail: String?,
        onState: (LiveSportsPublishState) -> Unit,
        execute: suspend (onProgress: (currentChunk: Int, totalChunks: Int, phase: String) -> Unit) -> Result<LiveSportsPublishOutcome>,
    ): LiveSportsPublishState {
        if (totalChunks <= 0) {
            val err = LiveSportsPublishState.Error(
                message = "No valid channels to publish.",
                canRetry = false,
            )
            onState(err)
            return err
        }

        var currentPhase = "auth verification"
        onState(
            LiveSportsPublishState.Publishing(
                currentChunk = 0,
                totalChunks = totalChunks,
                phase = "Verifying admin session...",
            )
        )

        var finalState: LiveSportsPublishState = LiveSportsPublishState.Idle
        return try {
            val result = execute { currentChunk, total, phase ->
                currentPhase = phase
                onState(
                    LiveSportsPublishState.Publishing(
                        currentChunk = currentChunk,
                        totalChunks = total,
                        phase = phase,
                    )
                )
            }
            finalState = result.fold(
                onSuccess = { outcome ->
                    LiveSportsPublishState.Success(
                        channelCount = outcome.channelCount,
                        chunksCount = outcome.chunksCount,
                        sourceType = outcome.sourceType,
                        staleDeletedCount = outcome.staleDeletedCount,
                        warning = outcome.cleanupWarning,
                    )
                },
                onFailure = { err ->
                    val message = if (err is IllegalStateException && !err.message.isNullOrBlank() && err.cause == null) {
                        err.message!!
                    } else if (err.message?.startsWith("[") == true) {
                        err.message!!
                    } else {
                        formatPublishError(err, databaseId, userEmail, currentPhase)
                    }
                    LiveSportsPublishState.Error(
                        message = message,
                        canRetry = true,
                    )
                },
            )
            onState(finalState)
            finalState
        } catch (timeout: TimeoutCancellationException) {
            finalState = LiveSportsPublishState.Error(
                message = formatPublishError(timeout, databaseId, userEmail, currentPhase),
                canRetry = true,
            )
            onState(finalState)
            finalState
        } catch (ce: CancellationException) {
            finalState = LiveSportsPublishState.Idle
            onState(finalState)
            throw ce
        } catch (e: Exception) {
            finalState = LiveSportsPublishState.Error(
                message = formatPublishError(e, databaseId, userEmail, currentPhase),
                canRetry = true,
            )
            onState(finalState)
            finalState
        } finally {
            if (finalState is LiveSportsPublishState.Publishing) {
                onState(LiveSportsPublishState.Error("Publish interrupted before completion. Please retry.", canRetry = true))
            }
        }
    }

    fun buildOptimisticConfig(
        outcome: LiveSportsPublishOutcome,
        nowMillis: Long = System.currentTimeMillis(),
    ): LiveSportsConfig {
        val seconds = (nowMillis / 1000L).coerceAtLeast(0L)
        val nanos = ((nowMillis % 1000L) * 1_000_000L).toInt().coerceIn(0, 999_999_999)
        return LiveSportsConfig(
            updatedAt = Timestamp(seconds, nanos),
            channelCount = outcome.channelCount,
            sourceType = outcome.sourceType,
            chunksCount = outcome.chunksCount,
        )
    }
}
