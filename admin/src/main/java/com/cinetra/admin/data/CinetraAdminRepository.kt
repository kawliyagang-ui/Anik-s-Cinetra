package com.cinetra.admin.data

import android.util.Log
import com.cinetra.admin.viewmodel.AdminFanCardUserItem
import com.cinetra.admin.viewmodel.FanCardUsersLogic
import com.cinetra.admin.viewmodel.LiveSportsPublishLogic
import com.cinetra.admin.viewmodel.LiveSportsPublishOutcome
import com.cinetra.shared.model.AdminRecord
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.Banner
import com.cinetra.shared.model.Category
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Genre
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.LiveSportsConfig
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.ProviderSettings
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.UserProfile
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.util.M3uParser
import com.cinetra.shared.util.OperationType
import com.cinetra.shared.util.UrlValidator
import com.cinetra.shared.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Clean, production-grade repository for the Cinetra Admin console.
 * Strictly uses the named Firestore database passed via [db].
 *
 * Hard rule: every one-shot read/write is guarded by a bounded 15-second timeout
 * ([DEFAULT_OP_TIMEOUT_MS]), ensuring no operation ever hangs indefinitely.
 */
class CinetraAdminRepository(
    private val db: FirebaseFirestore,
    val databaseId: String = "",
) {

    companion object {
        private const val TAG = "CinetraAdminRepo"
        const val BOOTSTRAP_ADMIN_EMAIL = "admincinetra@gmail.com"
        const val DEFAULT_OP_TIMEOUT_MS = 15_000L
        const val CHUNK_WRITE_TIMEOUT_MS = 15_000L
    }

    private val auth = Firebase.auth

    fun currentAdminEmail(): String? = auth.currentUser?.email
    fun currentAdminUid(): String? = auth.currentUser?.uid

    private fun requireSignedInAdmin(): FirebaseUser {
        return auth.currentUser
            ?: throw IllegalStateException("Administrator must be signed in ($BOOTSTRAP_ADMIN_EMAIL).")
    }

    fun describeError(e: Throwable, fallback: String): String {
        val fe = generateSequence(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        val email = auth.currentUser?.email ?: "signed-out"
        val dbLabel = databaseId.ifBlank { "named-db" }
        return if (fe != null) {
            "[${fe.code.name}] ${fe.message ?: fallback} (db=$dbLabel, user=$email)"
        } else if (e is TimeoutCancellationException) {
            "[TIMEOUT] Operation timed out after 15s (db=$dbLabel, user=$email)"
        } else {
            "${e.localizedMessage ?: fallback} (db=$dbLabel, user=$email)"
        }
    }

    /**
     * Verifies admin privileges against Firestore rules and /admins/{uid} doc.
     * Bounded by [DEFAULT_OP_TIMEOUT_MS].
     * If [forceTokenRefresh] is true, forces a token refresh before reading.
     */
    suspend fun verifyBackendAdminAccess(forceTokenRefresh: Boolean = false): Result<AdminRecord> {
        val user = auth.currentUser ?: return Result.failure(
            IllegalStateException("Not signed in. Please sign in with $BOOTSTRAP_ADMIN_EMAIL.")
        )
        val path = "admins/${user.uid}"
        return try {
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                if (forceTokenRefresh) {
                    runCatching { user.getIdToken(true).await() }
                } else {
                    runCatching { user.getIdToken(false).await() }
                }
                Log.d(TAG, "Verifying admin access for ${user.email} (verified=${user.isEmailVerified}) on db=$databaseId")
                val docRef = db.collection("admins").document(user.uid)
                val snap = try {
                    docRef.get(Source.SERVER).await()
                } catch (fe: FirebaseFirestoreException) {
                    if (fe.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && !forceTokenRefresh) {
                        runCatching { user.getIdToken(true).await() }
                        docRef.get(Source.SERVER).await()
                    } else {
                        docRef.get().await()
                    }
                }
                if (snap.exists()) {
                    val record = snap.toObject(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@withTimeout Result.failure(IllegalStateException("Invalid admin record format."))
                    if (!record.active) {
                        return@withTimeout Result.failure(IllegalStateException("Administrator account is marked inactive."))
                    }
                    Result.success(record)
                } else {
                    // Bootstrap /admins/{uid} record if rules permit verified bootstrap admin email
                    val payload = mapOf(
                        "uid" to user.uid,
                        "email" to (user.email ?: ""),
                        "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "Cinetra Admin"),
                        "role" to "super_admin",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    docRef.set(payload).await()
                    val created = docRef.get().await().toObject(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AdminRecord(id = user.uid, uid = user.uid, email = user.email.orEmpty(), displayName = user.displayName.orEmpty())
                    Result.success(created)
                }
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                val msg = "[TIMEOUT] Administrator verification timed out (15s). Please check connection and retry."
                Log.e(TAG, msg, ce)
                Result.failure(IllegalStateException(msg, ce))
            } else {
                throw ce
            }
        } catch (e: Exception) {
            val detail = describeError(e, "Admin verification failed")
            Log.e(TAG, "verifyBackendAdminAccess failed: $detail", e)
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(IllegalStateException(detail, e))
        }
    }

    // ==========================================
    // FAN CARD USERS (PROFILES) - BOUNDED READS
    // ==========================================

    /**
     * Loads all Fan Card user profiles from the `profiles` collection on the named database.
     * Bounded by [DEFAULT_OP_TIMEOUT_MS] (15 seconds).
     * No orderBy clause is used so no composite index is required (sorted client-side).
     * Strictly maps fields via [FanCardUsersLogic.mapRawDocument], never exposing PIN/salt.
     */
    suspend fun fetchFanCardUsers(forceTokenRefresh: Boolean = false): Result<List<AdminFanCardUserItem>> {
        val user = auth.currentUser ?: return Result.failure(
            IllegalStateException("Please sign in with $BOOTSTRAP_ADMIN_EMAIL to view Fan Card users.")
        )
        return try {
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                if (forceTokenRefresh) {
                    runCatching { user.getIdToken(true).await() }
                } else {
                    runCatching { user.getIdToken(false).await() }
                }

                val snap = try {
                    db.collection("profiles").get(Source.SERVER).await()
                } catch (fe: FirebaseFirestoreException) {
                    if (fe.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && !forceTokenRefresh) {
                        Log.w(TAG, "profiles fetch PERMISSION_DENIED; refreshing token and retrying once")
                        runCatching { user.getIdToken(true).await() }
                        db.collection("profiles").get(Source.SERVER).await()
                    } else if (fe.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        Log.w(TAG, "profiles SERVER source UNAVAILABLE, falling back to default source")
                        db.collection("profiles").get(Source.DEFAULT).await()
                    } else {
                        throw fe
                    }
                }

                val list = snap.documents.mapNotNull { doc ->
                    val raw = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyMap()
                    runCatching {
                        FanCardUsersLogic.mapRawDocument(doc.id, raw)
                    }.onFailure { err ->
                        Log.w(TAG, "Skipped malformed profile doc=${doc.id}: ${err.message}")
                    }.getOrNull()
                }
                Log.d(TAG, "fetchFanCardUsers loaded ${list.size} profiles on db=$databaseId")
                Result.success(list)
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                val detail = "[TIMEOUT] Loading Fan Card users timed out after 15 seconds. Please tap Retry."
                Log.e(TAG, detail, ce)
                Result.failure(IllegalStateException(detail, ce))
            } else {
                throw ce
            }
        } catch (e: Exception) {
            val detail = describeError(e, "Failed to load Fan Card user profiles")
            Log.e(TAG, "fetchFanCardUsers error: $detail", e)
            handleFirestoreError(e, OperationType.LIST, "profiles")
            Result.failure(IllegalStateException(detail, e))
        }
    }

    // ==========================================
    // REACTIVE COLLECTION OBSERVERS
    // ==========================================

    private fun <T> observeAll(collection: String, clazz: Class<T>): Flow<List<T>> = flow {
        val uid = requireSignedInAdmin().uid
        emitAll(
            db.collection(collection)
                .snapshots()
                .map { it.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, collection)
                    throw error
                }
        )
    }

    fun observeMovies(): Flow<List<Movie>> = observeAll("movies", Movie::class.java)
    fun observeTvSeries(): Flow<List<TvSeries>> = observeAll("tv_series", TvSeries::class.java)
    fun observeSeasons(): Flow<List<Season>> = observeAll("seasons", Season::class.java)
    fun observeEpisodes(): Flow<List<Episode>> = observeAll("episodes", Episode::class.java)
    fun observeCategories(): Flow<List<Category>> = observeAll("categories", Category::class.java)
    fun observeGenres(): Flow<List<Genre>> = observeAll("genres", Genre::class.java)
    fun observeBanners(): Flow<List<Banner>> = observeAll("banners", Banner::class.java)
    fun observeWatchLinks(): Flow<List<WatchLink>> = observeAll("watch_links", WatchLink::class.java)
    fun observeDownloadLinks(): Flow<List<DownloadLink>> = observeAll("download_links", DownloadLink::class.java)
    fun observeUsers(): Flow<List<UserProfile>> = observeAll("users", UserProfile::class.java)
    fun observeNotifications(): Flow<List<AppNotification>> = observeAll("notifications", AppNotification::class.java)

    fun observeAppSettings(): Flow<AppSettings> = flow {
        val uid = requireSignedInAdmin().uid
        emitAll(
            db.collection("app_settings").document("global")
                .snapshots()
                .map { (it.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: AppSettings()).normalized() }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "app_settings/global")
                    throw error
                }
        )
    }

    fun observeProviderSettings(): Flow<ProviderSettings> = flow {
        val uid = requireSignedInAdmin().uid
        emitAll(
            db.collection("app_settings").document("providers")
                .snapshots()
                .map { it.toObject(ProviderSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: ProviderSettings() }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "app_settings/providers")
                    throw error
                }
        )
    }

    // ==========================================
    // CONTENT CRUD (BOUNDED TIMEOUTS)
    // ==========================================

    suspend fun saveMovie(movie: Movie): Result<String> = runWrite("movies", movie.id) { docRef ->
        require(movie.title.isNotBlank()) { "Movie title is required." }
        val payload = mutableMapOf<String, Any>(
            "title" to movie.title.trim().take(200),
            "overview" to movie.overview.trim().take(2500),
            "posterUrl" to safeOptionalHttps(movie.posterUrl),
            "backdropUrl" to safeOptionalHttps(movie.backdropUrl),
            "rating" to movie.rating.coerceIn(0.0, 10.0),
            "releaseDate" to movie.releaseDate.trim().take(32),
            "runtimeMinutes" to movie.runtimeMinutes.coerceIn(0, 1200),
            "genres" to movie.genres.take(10),
            "featured" to movie.featured,
            "trending" to movie.trending,
            "latest" to movie.latest,
            "published" to movie.published,
            "streamEnabled" to movie.streamEnabled,
            "downloadEnabled" to movie.downloadEnabled,
            "ottPlatform" to movie.ottPlatform.trim().take(40),
            "top10Rank" to movie.top10Rank.coerceIn(0, 20),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        movie.tmdbId?.takeIf { it >= 0 }?.let { payload["tmdbId"] = it }
        movie.anilistId?.takeIf { it >= 0 }?.let { payload["anilistId"] = it }
        if (movie.id.isBlank()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(payload).await()
        } else {
            payload["createdAt"] = movie.createdAt ?: FieldValue.serverTimestamp()
            docRef.set(payload).await()
        }
        docRef.id
    }

    suspend fun toggleMoviePublished(movie: Movie): Result<Unit> = runSimple("movies/${movie.id}", OperationType.UPDATE) {
        db.collection("movies").document(movie.id).update(
            mapOf("published" to !movie.published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun toggleMovieFeatured(movie: Movie): Result<Unit> = runSimple("movies/${movie.id}", OperationType.UPDATE) {
        db.collection("movies").document(movie.id).update(
            mapOf("featured" to !movie.featured, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun deleteMovie(movieId: String): Result<Unit> = runSimple("movies/$movieId", OperationType.DELETE) {
        db.collection("movies").document(movieId).delete().await()
    }

    suspend fun saveTvSeries(series: TvSeries): Result<String> = runWrite("tv_series", series.id) { docRef ->
        require(series.title.isNotBlank()) { "Series title is required." }
        val payload = mutableMapOf<String, Any>(
            "title" to series.title.trim().take(200),
            "overview" to series.overview.trim().take(2500),
            "posterUrl" to safeOptionalHttps(series.posterUrl),
            "backdropUrl" to safeOptionalHttps(series.backdropUrl),
            "rating" to series.rating.coerceIn(0.0, 10.0),
            "firstAirDate" to series.firstAirDate.trim().take(32),
            "genres" to series.genres.take(10),
            "featured" to series.featured,
            "popular" to series.popular,
            "published" to series.published,
            "seasonCount" to series.seasonCount.coerceIn(0, 100),
            "streamEnabled" to series.streamEnabled,
            "downloadEnabled" to series.downloadEnabled,
            "ottPlatform" to series.ottPlatform.trim().take(40),
            "top10Rank" to series.top10Rank.coerceIn(0, 20),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        series.tmdbId?.takeIf { it >= 0 }?.let { payload["tmdbId"] = it }
        series.anilistId?.takeIf { it >= 0 }?.let { payload["anilistId"] = it }
        payload["createdAt"] = if (series.id.isBlank()) FieldValue.serverTimestamp() else (series.createdAt ?: FieldValue.serverTimestamp())
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun toggleTvPublished(series: TvSeries): Result<Unit> = runSimple("tv_series/${series.id}", OperationType.UPDATE) {
        db.collection("tv_series").document(series.id).update(
            mapOf("published" to !series.published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun deleteTvSeries(seriesId: String): Result<Unit> = runSimple("tv_series/$seriesId", OperationType.DELETE) {
        db.collection("tv_series").document(seriesId).delete().await()
    }

    suspend fun saveSeason(season: Season): Result<String> = runWrite("seasons", season.id) { docRef ->
        require(season.seriesId.isNotBlank() && season.title.isNotBlank()) { "Series ID and Season title required." }
        val payload = mapOf(
            "seriesId" to season.seriesId,
            "seasonNumber" to season.seasonNumber.coerceIn(0, 100),
            "title" to season.title.trim().take(200),
            "overview" to season.overview.trim().take(2500),
            "posterUrl" to safeOptionalHttps(season.posterUrl),
            "episodeCount" to season.episodeCount.coerceIn(0, 500),
            "published" to season.published,
            "createdAt" to if (season.id.isBlank()) FieldValue.serverTimestamp() else (season.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun deleteSeason(seasonId: String): Result<Unit> = runSimple("seasons/$seasonId", OperationType.DELETE) {
        db.collection("seasons").document(seasonId).delete().await()
    }

    suspend fun saveEpisode(episode: Episode): Result<String> = runWrite("episodes", episode.id) { docRef ->
        require(episode.seriesId.isNotBlank() && episode.seasonId.isNotBlank() && episode.title.isNotBlank()) {
            "Series, season, and episode title are required."
        }
        val payload = mutableMapOf<String, Any>(
            "seriesId" to episode.seriesId,
            "seasonId" to episode.seasonId,
            "seasonNumber" to episode.seasonNumber.coerceIn(0, 100),
            "episodeNumber" to episode.episodeNumber.coerceIn(1, 500),
            "title" to episode.title.trim().take(200),
            "overview" to episode.overview.trim().take(2500),
            "thumbnailUrl" to safeOptionalHttps(episode.thumbnailUrl),
            "runtimeMinutes" to episode.runtimeMinutes.coerceIn(0, 600),
            "airDate" to episode.airDate.trim().take(32),
            "published" to episode.published,
            "streamEnabled" to episode.streamEnabled,
            "downloadEnabled" to episode.downloadEnabled,
            "createdAt" to if (episode.id.isBlank()) FieldValue.serverTimestamp() else (episode.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        episode.anilistId?.takeIf { it >= 0 }?.let { payload["anilistId"] = it }
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun deleteEpisode(episodeId: String): Result<Unit> = runSimple("episodes/$episodeId", OperationType.DELETE) {
        db.collection("episodes").document(episodeId).delete().await()
    }

    suspend fun saveWatchLink(link: WatchLink): Result<String> = runWrite("watch_links", link.id) { docRef ->
        require(UrlValidator.isValidHttpsUrl(link.url)) { "Watch URL must start with https://" }
        require(link.targetId.isNotBlank() && link.provider.isNotBlank()) { "Target and provider are required." }
        val payload = mapOf(
            "mediaType" to if (link.mediaType == "episode") "episode" else "movie",
            "targetId" to link.targetId.trim(),
            "provider" to link.provider.trim().take(60),
            "label" to link.label.ifBlank { "${link.provider} ${link.quality}" }.trim().take(80),
            "url" to link.url.trim(),
            "embedMode" to link.embedMode,
            "quality" to link.quality.ifBlank { "1080p" }.trim().take(30),
            "published" to link.published,
            "createdAt" to if (link.id.isBlank()) FieldValue.serverTimestamp() else (link.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun toggleWatchLinkPublished(link: WatchLink): Result<Unit> = runSimple("watch_links/${link.id}", OperationType.UPDATE) {
        db.collection("watch_links").document(link.id).update(
            mapOf("published" to !link.published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun deleteWatchLink(linkId: String): Result<Unit> = runSimple("watch_links/$linkId", OperationType.DELETE) {
        db.collection("watch_links").document(linkId).delete().await()
    }

    suspend fun saveDownloadLink(link: DownloadLink): Result<String> = runWrite("download_links", link.id) { docRef ->
        require(UrlValidator.isValidHttpsUrl(link.url)) { "Download URL must start with https://" }
        require(link.targetId.isNotBlank()) { "Target ID is required." }
        val payload = mapOf(
            "mediaType" to if (link.mediaType == "episode") "episode" else "movie",
            "targetId" to link.targetId.trim(),
            "provider" to link.provider.ifBlank { "Direct CDN" }.trim().take(60),
            "quality" to link.quality.ifBlank { "1080p" }.trim().take(30),
            "fileSizeLabel" to link.fileSizeLabel.trim().take(40),
            "url" to link.url.trim(),
            "published" to link.published,
            "createdAt" to if (link.id.isBlank()) FieldValue.serverTimestamp() else (link.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun toggleDownloadLinkPublished(link: DownloadLink): Result<Unit> = runSimple("download_links/${link.id}", OperationType.UPDATE) {
        db.collection("download_links").document(link.id).update(
            mapOf("published" to !link.published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun deleteDownloadLink(linkId: String): Result<Unit> = runSimple("download_links/$linkId", OperationType.DELETE) {
        db.collection("download_links").document(linkId).delete().await()
    }

    suspend fun saveBanner(banner: Banner): Result<String> = runWrite("banners", banner.id) { docRef ->
        require(banner.title.isNotBlank() && banner.targetId.isNotBlank()) { "Title and target ID are required." }
        val payload = mapOf(
            "title" to banner.title.trim().take(150),
            "subtitle" to banner.subtitle.trim().take(250),
            "imageUrl" to safeOptionalHttps(banner.imageUrl),
            "mediaType" to if (banner.mediaType == "tv") "tv" else "movie",
            "targetId" to banner.targetId.trim(),
            "sortOrder" to banner.sortOrder.coerceIn(0, 100),
            "published" to banner.published,
            "createdAt" to if (banner.id.isBlank()) FieldValue.serverTimestamp() else (banner.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun toggleBannerPublished(banner: Banner): Result<Unit> = runSimple("banners/${banner.id}", OperationType.UPDATE) {
        db.collection("banners").document(banner.id).update(
            mapOf("published" to !banner.published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun deleteBanner(bannerId: String): Result<Unit> = runSimple("banners/$bannerId", OperationType.DELETE) {
        db.collection("banners").document(bannerId).delete().await()
    }

    suspend fun saveCategory(category: Category): Result<String> = runWrite("categories", category.id) { docRef ->
        require(category.name.isNotBlank()) { "Category name required." }
        val slug = category.slug.ifBlank { category.name.lowercase().replace(Regex("[^a-z0-9]+"), "-") }
        val payload = mapOf(
            "name" to category.name.trim().take(80),
            "slug" to slug.trim().take(80),
            "sortOrder" to category.sortOrder.coerceIn(0, 1000),
            "published" to category.published,
            "createdAt" to if (category.id.isBlank()) FieldValue.serverTimestamp() else (category.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun deleteCategory(id: String): Result<Unit> = runSimple("categories/$id", OperationType.DELETE) {
        db.collection("categories").document(id).delete().await()
    }

    suspend fun saveGenre(genre: Genre): Result<String> = runWrite("genres", genre.id) { docRef ->
        require(genre.name.isNotBlank()) { "Genre name required." }
        val payload = mapOf(
            "tmdbGenreId" to genre.tmdbGenreId.coerceAtLeast(0),
            "name" to genre.name.trim().take(80),
            "published" to genre.published,
            "createdAt" to if (genre.id.isBlank()) FieldValue.serverTimestamp() else (genre.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun deleteGenre(id: String): Result<Unit> = runSimple("genres/$id", OperationType.DELETE) {
        db.collection("genres").document(id).delete().await()
    }

    suspend fun setUserStatus(userId: String, newStatus: String): Result<Unit> = runSimple("users/$userId", OperationType.UPDATE) {
        val normalized = if (newStatus == "suspended") "suspended" else "active"
        db.collection("users").document(userId).update(
            mapOf("status" to normalized, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun publishNotification(notification: AppNotification): Result<String> = runWrite("notifications", notification.id) { docRef ->
        require(notification.title.isNotBlank() && notification.message.isNotBlank()) { "Title and message required." }
        val payload = mapOf(
            "title" to notification.title.trim().take(120),
            "message" to notification.message.trim().take(500),
            "category" to notification.category,
            "targetType" to notification.targetType,
            "targetId" to notification.targetId.trim().take(128),
            "published" to notification.published,
            "createdAt" to if (notification.id.isBlank()) FieldValue.serverTimestamp() else (notification.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        docRef.id
    }

    suspend fun deleteNotification(id: String): Result<Unit> = runSimple("notifications/$id", OperationType.DELETE) {
        db.collection("notifications").document(id).delete().await()
    }

    suspend fun saveAppSettings(settings: AppSettings): Result<Unit> = runSimple("app_settings/global", OperationType.WRITE) {
        val payload = mapOf(
            "appName" to settings.appName.ifBlank { "Cinetra" }.trim().take(60),
            "logoUrl" to safeOptionalHttps(settings.logoUrl),
            "accentColorHex" to settings.accentColorHex.ifBlank { "#E50914" }.trim().take(16),
            "heroEnabled" to settings.heroEnabled,
            "trendingEnabled" to settings.trendingEnabled,
            "latestEnabled" to settings.latestEnabled,
            "popularTvEnabled" to settings.popularTvEnabled,
            "topRatedEnabled" to settings.topRatedEnabled,
            "recommendedEnabled" to settings.recommendedEnabled,
            "ottTrendingEnabled" to settings.ottTrendingEnabled,
            "top10MoviesEnabled" to settings.top10MoviesEnabled,
            "top10TvEnabled" to settings.top10TvEnabled,
            "languageBrowseEnabled" to settings.languageBrowseEnabled,
            "upcomingEnabled" to settings.upcomingEnabled,
            "sectionOrder" to settings.sectionOrder.take(16),
            "streamripEnabled" to settings.streamripEnabled,
            "vidriftEnabled" to settings.vidriftEnabled,
            "notificationsEnabled" to settings.notificationsEnabled,
            "catalogPublic" to settings.catalogPublic,
            "facebookPageUrl" to safeOptionalHttps(settings.facebookPageUrl),
            "facebookGroupUrl" to safeOptionalHttps(settings.facebookGroupUrl),
            "telegramUrl" to safeOptionalHttps(settings.telegramUrl),
            "adSmartLink" to safeOptionalHttps(settings.adSmartLink),
            "adGateEnabled" to settings.adGateEnabled,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection("app_settings").document("global").set(payload).await()
    }

    suspend fun saveProviderSettings(settings: ProviderSettings): Result<Unit> = runSimple("app_settings/providers", OperationType.WRITE) {
        val defaultStreaming = if (settings.default_streaming_provider == "custom") "custom" else "vidrift"
        val defaultDownload = if (settings.default_download_provider == "custom") "custom" else "streamrip"
        val priority = settings.provider_priority
            .map { it.trim().lowercase() }
            .filter { it in listOf("vidrift", "streamrip", "custom") }
            .distinct()
            .ifEmpty { listOf("vidrift", "streamrip", "custom") }

        val payload = mapOf(
            "streamrip_enabled" to settings.streamrip_enabled,
            "vidrift_enabled" to settings.vidrift_enabled,
            "watch_now_enabled" to settings.watch_now_enabled,
            "download_enabled" to settings.download_enabled,
            "default_streaming_provider" to defaultStreaming,
            "default_download_provider" to defaultDownload,
            "provider_priority" to priority,
            "movies_enabled" to settings.movies_enabled,
            "tv_episodes_enabled" to settings.tv_episodes_enabled,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection("app_settings").document("providers").set(payload).await()
    }

    // ==========================================
    // LIVE SPORTS PUBLISH & REMOVAL (BOUNDED)
    // ==========================================

    private suspend fun verifyLiveAdminSessionForWrite(): Result<FirebaseUser> {
        val user = auth.currentUser
            ?: return Result.failure(
                IllegalStateException(
                    LiveSportsPublishLogic.validateAdminSession(
                        isSignedIn = false,
                        email = null,
                        emailVerified = false,
                        hasAdminRecord = false,
                    )!!
                )
            )

        val tokenResult = try {
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                user.getIdToken(false).await()
            }
            Result.success(Unit)
        } catch (t: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException(
                    LiveSportsPublishLogic.formatPublishError(t, databaseId, user.email, "auth token check"),
                    t,
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Firebase Auth session expired or unavailable (${e.localizedMessage ?: "error"}). Please sign in again as $BOOTSTRAP_ADMIN_EMAIL.",
                    e,
                )
            )
        }
        if (tokenResult.isFailure) {
            return Result.failure(tokenResult.exceptionOrNull()!!)
        }

        val hasAdminDoc = try {
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                val docSnap = db.collection("admins").document(user.uid).get(Source.SERVER).await()
                docSnap.exists() && (docSnap.getBoolean("active") ?: true)
            }
        } catch (t: TimeoutCancellationException) {
            return Result.failure(
                IllegalStateException(
                    LiveSportsPublishLogic.formatPublishError(t, databaseId, user.email, "admin verification"),
                    t,
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Admin doc lookup failed (${e.message}), falling back to email claim check")
            false
        }

        val sessionProblem = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = user.email,
            emailVerified = user.isEmailVerified,
            hasAdminRecord = hasAdminDoc,
        )
        if (sessionProblem != null) {
            return Result.failure(IllegalStateException(sessionProblem))
        }
        return Result.success(user)
    }

    suspend fun publishLiveSportsPlaylist(
        channels: List<LiveSportsChannel>,
        sourceType: String,
        onProgress: (currentChunk: Int, totalChunks: Int, phase: String) -> Unit = { _, _, _ -> },
    ): Result<LiveSportsPublishOutcome> {
        if (channels.isEmpty()) {
            return Result.failure(IllegalStateException("Playlist has no valid channels to publish."))
        }
        var currentPhase = "admin auth verification"
        return try {
            onProgress(0, 0, "Verifying admin session...")
            val user = verifyLiveAdminSessionForWrite().getOrElse { err ->
                return Result.failure(err)
            }

            val plan = M3uParser.buildPublishPlan(
                channels = channels,
                sourceType = sourceType,
            )
            val totalChunks = plan.chunks.size
            val configRef = db.collection("live_sports").document("config")
            val chunksRef = configRef.collection("chunks")
            val newChunkIds = plan.chunks.map { it.first }.toSet()
            val normalizedSource = plan.configFields["sourceType"] as? String ?: "file"

            Log.d(
                TAG,
                "Publishing live_sports: channels=${channels.size}, chunks=$totalChunks, source=$normalizedSource, db=$databaseId, user=${user.email}"
            )

            plan.chunks.forEachIndexed { index, (docId, payload) ->
                val chunkNum = index + 1
                currentPhase = "chunk $chunkNum/$totalChunks"
                onProgress(chunkNum, totalChunks, "Publishing chunk $chunkNum/$totalChunks...")
                try {
                    withTimeout(CHUNK_WRITE_TIMEOUT_MS) {
                        chunksRef.document(docId).set(payload).await()
                    }
                } catch (fe: FirebaseFirestoreException) {
                    if (fe.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && index == 0) {
                        withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                            user.getIdToken(true).await()
                        }
                        withTimeout(CHUNK_WRITE_TIMEOUT_MS) {
                            chunksRef.document(docId).set(payload).await()
                        }
                    } else {
                        throw fe
                    }
                }
            }

            currentPhase = "metadata update (live_sports/config)"
            onProgress(totalChunks, totalChunks, "Finalizing playlist metadata...")
            val configPayload = plan.configFields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                configRef.set(configPayload).await()
            }

            var staleDeleted = 0
            var cleanupWarning: String? = null
            try {
                currentPhase = "old chunk cleanup"
                onProgress(totalChunks, totalChunks, "Cleaning old chunks...")
                val existingSnapshot = withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                    chunksRef.get(Source.SERVER).await()
                }
                val staleIds = LiveSportsPublishLogic.computeStaleChunkIds(
                    existingIds = existingSnapshot.documents.map { it.id },
                    newChunkIds = newChunkIds,
                )
                if (staleIds.isNotEmpty()) {
                    staleIds.chunked(400).forEach { slice ->
                        withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                            val cleanupBatch = db.batch()
                            slice.forEach { staleId ->
                                cleanupBatch.delete(chunksRef.document(staleId))
                            }
                            cleanupBatch.commit().await()
                        }
                        staleDeleted += slice.size
                    }
                }
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
                cleanupWarning = "Playlist published, but cleaning old chunks timed out."
                Log.w(TAG, "live_sports stale chunk cleanup timed out", ce)
            } catch (e: Exception) {
                cleanupWarning = "Playlist published, but old chunk cleanup failed: ${e.localizedMessage ?: "error"}"
                Log.w(TAG, "live_sports stale chunk cleanup failed", e)
            }

            Log.d(
                TAG,
                "Published live_sports successfully: channels=${channels.size}, chunks=$totalChunks, staleDeleted=$staleDeleted, db=$databaseId"
            )
            Result.success(
                LiveSportsPublishOutcome(
                    channelCount = channels.size,
                    chunksCount = totalChunks,
                    sourceType = normalizedSource,
                    staleDeletedCount = staleDeleted,
                    cleanupWarning = cleanupWarning,
                )
            )
        } catch (timeout: TimeoutCancellationException) {
            val detail = LiveSportsPublishLogic.formatPublishError(timeout, databaseId, auth.currentUser?.email, currentPhase)
            Log.e(TAG, "publishLiveSportsPlaylist timeout: $detail", timeout)
            handleFirestoreError(timeout, OperationType.WRITE, "live_sports/config", auth.currentUser?.uid, auth.currentUser?.email)
            Result.failure(IllegalStateException(detail, timeout))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val detail = LiveSportsPublishLogic.formatPublishError(e, databaseId, auth.currentUser?.email, currentPhase)
            Log.e(TAG, "publishLiveSportsPlaylist failed: $detail", e)
            handleFirestoreError(e, OperationType.WRITE, "live_sports/config", auth.currentUser?.uid, auth.currentUser?.email)
            Result.failure(IllegalStateException(detail, e))
        }
    }

    suspend fun removeLiveSportsPlaylist(): Result<Unit> {
        var currentPhase = "admin auth verification"
        return try {
            verifyLiveAdminSessionForWrite().getOrElse { err ->
                return Result.failure(err)
            }
            val configRef = db.collection("live_sports").document("config")
            currentPhase = "reading old chunks"
            val oldChunks = withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                configRef.collection("chunks").get(Source.SERVER).await()
            }
            currentPhase = "deleting old chunks"
            oldChunks.documents.chunked(400).forEach { slice ->
                withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                    val batch = db.batch()
                    for (doc in slice) {
                        batch.delete(doc.reference)
                    }
                    batch.commit().await()
                }
            }
            currentPhase = "deleting config doc"
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                configRef.delete().await()
            }
            Result.success(Unit)
        } catch (timeout: TimeoutCancellationException) {
            val detail = LiveSportsPublishLogic.formatPublishError(timeout, databaseId, auth.currentUser?.email, currentPhase)
            Log.e(TAG, "removeLiveSportsPlaylist timeout: $detail", timeout)
            Result.failure(IllegalStateException(detail, timeout))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val detail = LiveSportsPublishLogic.formatPublishError(e, databaseId, auth.currentUser?.email, currentPhase)
            Log.e(TAG, "removeLiveSportsPlaylist failed: $detail", e)
            handleFirestoreError(e, OperationType.DELETE, "live_sports/config", auth.currentUser?.uid, auth.currentUser?.email)
            Result.failure(IllegalStateException(detail, e))
        }
    }

    fun observeLiveSportsConfig(): Flow<LiveSportsConfig?> = flow {
        val uid = requireSignedInAdmin().uid
        emitAll(
            db.collection("live_sports").document("config")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(LiveSportsConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val detail = describeError(fe ?: error, "Failed to read live_sports/config")
                    Log.e(TAG, "observeLiveSportsConfig error: $detail", fe ?: error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "live_sports/config", uid, auth.currentUser?.email)
                    throw IllegalStateException(detail, fe ?: error)
                }
        )
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private fun safeOptionalHttps(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("https://")) trimmed.take(500) else ""
    }

    private suspend fun runWrite(
        collection: String,
        existingId: String,
        block: suspend (com.google.firebase.firestore.DocumentReference) -> String,
    ): Result<String> {
        var path = collection
        return try {
            requireSignedInAdmin()
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                val ref = if (existingId.isBlank()) db.collection(collection).document() else db.collection(collection).document(existingId)
                path = ref.path
                Result.success(block(ref))
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                val msg = "[TIMEOUT] Operation timed out after 15s on $path"
                Result.failure(IllegalStateException(msg, ce))
            } else {
                throw ce
            }
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun runSimple(path: String, op: OperationType, block: suspend () -> Unit): Result<Unit> {
        return try {
            requireSignedInAdmin()
            withTimeout(DEFAULT_OP_TIMEOUT_MS) {
                block()
                Result.success(Unit)
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                val msg = "[TIMEOUT] Operation timed out after 15s on $path"
                Result.failure(IllegalStateException(msg, ce))
            } else {
                throw ce
            }
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }
}
