package com.example.data

import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.Banner
import com.cinetra.shared.model.Category
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Genre
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.ProviderSettings
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.util.OperationType
import com.cinetra.shared.util.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Public-read Firestore repository for Cinetra Main App.
 * Queries ONLY published catalog items and global app settings in real time,
 * requiring zero user authentication and containing zero administrative operations.
 */
class CinetraMainRepository(private val db: FirebaseFirestore) {

    private fun <T> observePublishedCollection(
        collectionName: String,
        clazz: Class<T>,
    ): Flow<List<T>> =
        db.collection(collectionName)
            .whereEqualTo("published", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                handleFlowError(error, OperationType.LIST, collectionName)
                throw error
            }

    fun observePublishedMovies(): Flow<List<Movie>> =
        observePublishedCollection("movies", Movie::class.java)

    fun observePublishedTvSeries(): Flow<List<TvSeries>> =
        observePublishedCollection("tv_series", TvSeries::class.java)

    fun observePublishedSeasons(seriesId: String): Flow<List<Season>> =
        db.collection("seasons")
            .whereEqualTo("published", true)
            .whereEqualTo("seriesId", seriesId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Season::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.seasonNumber }
            }
            .catch { error ->
                handleFlowError(error, OperationType.LIST, "seasons")
                throw error
            }

    fun observePublishedEpisodes(seriesId: String): Flow<List<Episode>> =
        db.collection("episodes")
            .whereEqualTo("published", true)
            .whereEqualTo("seriesId", seriesId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Episode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            }
            .catch { error ->
                handleFlowError(error, OperationType.LIST, "episodes")
                throw error
            }

    fun observePublishedBanners(): Flow<List<Banner>> =
        observePublishedCollection("banners", Banner::class.java)
            .map { list -> list.sortedBy { it.sortOrder } }

    fun observePublishedCategories(): Flow<List<Category>> =
        observePublishedCollection("categories", Category::class.java)
            .map { list -> list.sortedBy { it.sortOrder } }

    fun observePublishedGenres(): Flow<List<Genre>> =
        observePublishedCollection("genres", Genre::class.java)

    fun observePublishedNotifications(): Flow<List<AppNotification>> =
        observePublishedCollection("notifications", AppNotification::class.java)

    fun observeAppSettings(): Flow<AppSettings> =
        db.collection("app_settings").document("global")
            .snapshots()
            .map { snap -> parseAppSettingsSnapshot(snap) }
            .catch { error ->
                handleFlowError(error, OperationType.GET, "app_settings/global")
                throw error
            }

    suspend fun fetchAppSettingsOnce(): AppSettings? = try {
        val snap = db.collection("app_settings").document("global").get().await()
        parseAppSettingsSnapshot(snap)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFlowError(e, OperationType.GET, "app_settings/global")
        null
    }

    internal fun parseAppSettingsSnapshot(snap: DocumentSnapshot): AppSettings {
        if (!snap.exists()) return AppSettings()
        val rawAdSmartLink = runCatching { snap.getString("adSmartLink")?.trim().orEmpty() }
            .getOrElse { (snap.get("adSmartLink") as? String)?.trim().orEmpty() }
        val rawAdGateEnabled = runCatching { snap.getBoolean("adGateEnabled") }
            .getOrElse { snap.get("adGateEnabled") as? Boolean }
        val parsed = runCatching {
            snap.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()

        val base = parsed ?: AppSettings()
        val mergedLink = rawAdSmartLink.ifBlank { base.adSmartLink.trim() }
        val mergedEnabled = if (parsed == null && mergedLink.isNotBlank()) {
            // Fail-safe for owner: if document parsing threw on another field but adSmartLink is non-empty,
            // keep the gate enabled unless explicitly set false in the raw document.
            rawAdGateEnabled ?: true
        } else {
            rawAdGateEnabled ?: base.adGateEnabled
        }
        return base.copy(
            adSmartLink = mergedLink,
            adGateEnabled = mergedEnabled,
        ).normalized()
    }

    fun observeProviderSettings(): Flow<ProviderSettings> =
        db.collection("app_settings").document("providers")
            .snapshots()
            .map { snap ->
                snap.toObject(ProviderSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: ProviderSettings()
            }
            .catch { error ->
                handleFlowError(error, OperationType.GET, "app_settings/providers")
                throw error
            }

    fun observeWatchLinks(mediaType: String, targetId: String): Flow<List<WatchLink>> =
        db.collection("watch_links")
            .whereEqualTo("published", true)
            .whereEqualTo("mediaType", mediaType)
            .whereEqualTo("targetId", targetId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WatchLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                handleFlowError(error, OperationType.LIST, "watch_links")
                throw error
            }

    fun observeDownloadLinks(mediaType: String, targetId: String): Flow<List<DownloadLink>> =
        db.collection("download_links")
            .whereEqualTo("published", true)
            .whereEqualTo("mediaType", mediaType)
            .whereEqualTo("targetId", targetId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(DownloadLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                handleFlowError(error, OperationType.LIST, "download_links")
                throw error
            }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
