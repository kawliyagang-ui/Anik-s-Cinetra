package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.model.CinetraFanProfile
import com.cinetra.shared.model.FanDeviceInfo
import com.cinetra.shared.model.FollowedSeriesRecord
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.SyncLibraryPayload
import com.cinetra.shared.model.UserMediaEntry
import com.example.notifications.FollowedSeriesStore
import com.example.security.PinSecurityHelper
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.profile.FanCardColorTheme
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject

private val Context.fanProfileDataStore by preferencesDataStore(name = "cinetra_fan_profile")

data class NonSecuritySyncSettings(
    val themeModeName: String = "DARK",
    val posterSizeName: String = PosterSizePreference.MEDIUM.name,
    val hiddenSections: Set<String> = emptySet(),
    val sectionOrder: List<String> = emptyList(),
    val updatedAtMs: Long = 0L,
)

data class LocalFanProfileState(
    val profileId: String = "",
    val displayName: String = "Cinetra Fan",
    val deviceId: String = "",
    val deviceName: String = "",
    val devices: List<FanDeviceInfo> = emptyList(),
    val firstRevealPendingPin: String? = null,
    val firstModalAcknowledged: Boolean = false,
    val googleUid: String? = null,
    val googleEmail: String? = null,
    val googleDisplayName: String? = null,
    val lastSyncedMs: Long = 0L,
    val syncStatusMessage: String = "",
    val cardColor: String = FanCardColorTheme.DEEP_RED.key,
    val avatarId: String = "cinema_reel",
    val localAvatarPhotoPath: String? = null,
    val createdAtMs: Long = 0L,
    val remoteProfileSynced: Boolean = false,
    val lastRemoteError: String? = null,
)

object FanProfileFirestorePayload {
    fun buildCreateMap(
        profileId: String,
        displayName: String,
        pinHash: String,
        pinSalt: String,
        devices: List<FanDeviceInfo>,
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
        googleLinked: Boolean,
        authUid: String?,
        cardColor: String?,
        avatarId: String?,
        lastActiveAtVal: Any = FieldValue.serverTimestamp(),
        createdAtVal: Any = FieldValue.serverTimestamp(),
        updatedAtVal: Any = FieldValue.serverTimestamp(),
    ): HashMap<String, Any> {
        val normalizedId = profileId.trim().uppercase()
        val cleanedName = displayName.trim().ifBlank { "Cinetra Fan" }.take(40)
        val cappedDevices = devices.take(CinetraProfileCodec.MAX_DEVICES)
        return hashMapOf<String, Any>(
            "profileId" to normalizedId,
            "ctId" to normalizedId,
            "displayName" to cleanedName,
            "pinHash" to pinHash,
            "pinSalt" to pinSalt,
            "devices" to cappedDevices.map {
                mapOf(
                    "deviceId" to it.deviceId,
                    "deviceName" to it.deviceName,
                    "lastActiveMs" to it.lastActiveMs,
                )
            },
            "deviceCount" to cappedDevices.size,
            "watchlistCount" to watchlistCount.coerceAtLeast(0),
            "historyCount" to historyCount.coerceAtLeast(0),
            "followedCount" to followedCount.coerceAtLeast(0),
            "reviewsCount" to 0,
            "googleLinked" to googleLinked,
            "lastActiveAt" to lastActiveAtVal,
            "createdAt" to createdAtVal,
            "updatedAt" to updatedAtVal,
        ).apply {
            authUid?.takeIf { it.isNotBlank() }?.let { put("authUid", it) }
            cardColor?.takeIf { it.isNotBlank() }?.let { put("cardColor", it.take(24)) }
            avatarId?.takeIf { it.isNotBlank() }?.let { put("avatarId", it.take(40)) }
        }
    }

    fun buildUpdateMap(
        profileId: String,
        displayName: String,
        devices: List<FanDeviceInfo>,
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
        googleLinked: Boolean,
        authUid: String?,
        cardColor: String?,
        avatarId: String?,
        lastActiveAtVal: Any = FieldValue.serverTimestamp(),
        updatedAtVal: Any = FieldValue.serverTimestamp(),
    ): HashMap<String, Any> {
        val normalizedId = profileId.trim().uppercase()
        val cleanedName = displayName.trim().ifBlank { "Cinetra Fan" }.take(40)
        val cappedDevices = devices.take(CinetraProfileCodec.MAX_DEVICES)
        return hashMapOf<String, Any>(
            "ctId" to normalizedId,
            "displayName" to cleanedName,
            "devices" to cappedDevices.map {
                mapOf(
                    "deviceId" to it.deviceId,
                    "deviceName" to it.deviceName,
                    "lastActiveMs" to it.lastActiveMs,
                )
            },
            "deviceCount" to cappedDevices.size,
            "watchlistCount" to watchlistCount.coerceAtLeast(0),
            "historyCount" to historyCount.coerceAtLeast(0),
            "followedCount" to followedCount.coerceAtLeast(0),
            "googleLinked" to googleLinked,
            "lastActiveAt" to lastActiveAtVal,
            "updatedAt" to updatedAtVal,
        ).apply {
            authUid?.takeIf { it.isNotBlank() }?.let { put("authUid", it) }
            cardColor?.takeIf { it.isNotBlank() }?.let { put("cardColor", it.take(24)) }
            avatarId?.takeIf { it.isNotBlank() }?.let { put("avatarId", it.take(40)) }
        }
    }
}

/**
 * Pure codecs, profile ID generator (`CT-XXXXXX`), and union/newest-wins cloud merge logic.
 * Strictly excludes ALL security PIN hashes from cloud library payloads.
 */
object CinetraProfileCodec {
    private val ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    const val MAX_DEVICES = 4

    fun generateProfileId(): String = buildString(9) {
        append("CT-")
        repeat(6) {
            append(ID_ALPHABET[random.nextInt(ID_ALPHABET.length)])
        }
    }

    fun isValidProfileId(profileId: String): Boolean =
        Regex("^CT-[A-Z0-9]{6}$").matches(profileId.trim().uppercase())

    fun capDevices(
        existing: List<FanDeviceInfo>,
        currentDevice: FanDeviceInfo,
        maxDevices: Int = MAX_DEVICES,
    ): List<FanDeviceInfo> {
        val merged = existing
            .filterNot { it.deviceId == currentDevice.deviceId }
            .sortedByDescending { it.lastActiveMs }
        return (listOf(currentDevice) + merged)
            .distinctBy { it.deviceId }
            .take(maxDevices.coerceAtLeast(1))
    }

    fun mergeWatchlist(
        local: List<UserMediaEntry>,
        remote: List<UserMediaEntry>,
    ): List<UserMediaEntry> {
        val byKey = linkedMapOf<String, UserMediaEntry>()
        (local + remote).forEach { entry ->
            val key = "${entry.mediaType}:${entry.targetId}"
            val existing = byKey[key]
            val existingTs = existing?.updatedAt?.seconds ?: 0L
            val incomingTs = entry.updatedAt?.seconds ?: 0L
            if (existing == null || incomingTs >= existingTs) {
                byKey[key] = entry
            }
        }
        return byKey.values
            .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            .take(500)
    }

    fun mergeHistory(
        local: List<RecentlyViewedEntry>,
        remote: List<RecentlyViewedEntry>,
    ): List<RecentlyViewedEntry> {
        val byKey = linkedMapOf<String, RecentlyViewedEntry>()
        (local + remote).forEach { entry ->
            val key = "${entry.mediaType}:${entry.targetId}"
            val existing = byKey[key]
            val existingTs = existing?.viewedAt?.seconds ?: 0L
            val incomingTs = entry.viewedAt?.seconds ?: 0L
            if (existing == null || incomingTs >= existingTs) {
                byKey[key] = entry
            }
        }
        return byKey.values
            .sortedByDescending { it.viewedAt?.seconds ?: 0L }
            .take(100)
    }

    fun mergeFollowedSeries(
        local: List<FollowedSeriesRecord>,
        remote: List<FollowedSeriesRecord>,
    ): List<FollowedSeriesRecord> {
        val byKey = linkedMapOf<String, FollowedSeriesRecord>()
        (local + remote).forEach { rec ->
            val key = if (rec.tmdbId > 0L) "tv_${rec.tmdbId}" else rec.seriesKey
            val existing = byKey[key]
            if (existing == null || rec.lastCheckedMs >= existing.lastCheckedMs) {
                byKey[key] = rec
            }
        }
        return byKey.values.sortedByDescending { it.followedAtMs }.take(200)
    }

    fun mergeNonSecuritySettings(
        local: NonSecuritySyncSettings,
        remote: NonSecuritySyncSettings,
    ): NonSecuritySyncSettings =
        if (remote.updatedAtMs > local.updatedAtMs) remote else local

    fun encodeWatchlistJson(items: List<UserMediaEntry>): String {
        val arr = JSONArray()
        items.take(500).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("mediaType", item.mediaType)
                    put("targetId", item.targetId)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("rating", item.rating)
                    put("updatedSec", item.updatedAt?.seconds ?: 0L)
                }
            )
        }
        return arr.toString()
    }

    fun decodeWatchlistJson(json: String?): List<UserMediaEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetId = obj.optString("targetId")
                    if (targetId.isBlank()) continue
                    val sec = obj.optLong("updatedSec", 0L)
                    val ts = if (sec > 0L) Timestamp(sec, 0) else null
                    add(
                        UserMediaEntry(
                            id = obj.optString("id", targetId),
                            userId = "sync",
                            mediaType = obj.optString("mediaType", "movie"),
                            targetId = targetId,
                            title = obj.optString("title", "Untitled"),
                            posterUrl = obj.optString("posterUrl", ""),
                            rating = obj.optDouble("rating", 0.0),
                            createdAt = ts,
                            updatedAt = ts,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeHistoryJson(items: List<RecentlyViewedEntry>): String {
        val arr = JSONArray()
        items.take(100).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("mediaType", item.mediaType)
                    put("targetId", item.targetId)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("rating", item.rating)
                    put("viewedSec", item.viewedAt?.seconds ?: 0L)
                }
            )
        }
        return arr.toString()
    }

    fun decodeHistoryJson(json: String?): List<RecentlyViewedEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetId = obj.optString("targetId")
                    if (targetId.isBlank()) continue
                    val sec = obj.optLong("viewedSec", 0L)
                    add(
                        RecentlyViewedEntry(
                            id = obj.optString("id", targetId),
                            userId = "sync",
                            mediaType = obj.optString("mediaType", "movie"),
                            targetId = targetId,
                            title = obj.optString("title", "Untitled"),
                            posterUrl = obj.optString("posterUrl", ""),
                            rating = obj.optDouble("rating", 0.0),
                            viewedAt = if (sec > 0L) Timestamp(sec, 0) else null,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeSyncSettingsJson(settings: NonSecuritySyncSettings): String {
        return JSONObject().apply {
            put("themeModeName", settings.themeModeName)
            put("posterSizeName", settings.posterSizeName)
            put("hiddenSections", JSONArray(settings.hiddenSections.toList()))
            put("sectionOrder", JSONArray(settings.sectionOrder))
            put("updatedAtMs", settings.updatedAtMs)
        }.toString()
    }

    fun decodeSyncSettingsJson(json: String?): NonSecuritySyncSettings {
        if (json.isNullOrBlank()) return NonSecuritySyncSettings()
        return runCatching {
            val obj = JSONObject(json)
            val hiddenArr = obj.optJSONArray("hiddenSections")
            val hidden = buildSet {
                if (hiddenArr != null) {
                    for (i in 0 until hiddenArr.length()) {
                        hiddenArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val orderArr = obj.optJSONArray("sectionOrder")
            val order = buildList {
                if (orderArr != null) {
                    for (i in 0 until orderArr.length()) {
                        orderArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            NonSecuritySyncSettings(
                themeModeName = obj.optString("themeModeName", "DARK"),
                posterSizeName = obj.optString("posterSizeName", PosterSizePreference.MEDIUM.name),
                hiddenSections = hidden,
                sectionOrder = order,
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrDefault(NonSecuritySyncSettings())
    }
}

object ActivePingThrottlePolicy {
    const val ACTIVE_PING_THROTTLE_MS = 3_600_000L

    fun shouldUpdateLastActive(
        lastPingMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (lastPingMs <= 0L) return true
        return (nowMs - lastPingMs) >= ACTIVE_PING_THROTTLE_MS
    }
}

class ProfileAndSyncRepository(
    private val context: Context,
    private val firestore: FirebaseFirestore,
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    val profileStateFlow: Flow<LocalFanProfileState> = context.fanProfileDataStore.data.map { prefs ->
        val user = runCatching { auth.currentUser }.getOrNull()
        val photoPath = prefs[KEY_LOCAL_AVATAR_PATH]?.takeIf { it.isNotBlank() && File(it).exists() }
        LocalFanProfileState(
            profileId = prefs[KEY_PROFILE_ID].orEmpty(),
            displayName = prefs[KEY_DISPLAY_NAME] ?: "Cinetra Fan",
            deviceId = prefs[KEY_DEVICE_ID].orEmpty(),
            deviceName = prefs[KEY_DEVICE_NAME] ?: defaultDeviceLabel(),
            devices = decodeDevices(prefs[KEY_DEVICES_JSON]),
            firstRevealPendingPin = prefs[KEY_PENDING_REVEAL_PIN]?.takeIf { it.isNotBlank() },
            firstModalAcknowledged = prefs[KEY_FIRST_MODAL_ACK] ?: false,
            googleUid = user?.uid ?: prefs[KEY_GOOGLE_UID]?.takeIf { it.isNotBlank() },
            googleEmail = user?.email ?: prefs[KEY_GOOGLE_EMAIL]?.takeIf { it.isNotBlank() },
            googleDisplayName = user?.displayName ?: prefs[KEY_GOOGLE_NAME]?.takeIf { it.isNotBlank() },
            lastSyncedMs = prefs[KEY_LAST_SYNCED_MS] ?: 0L,
            cardColor = FanCardColorTheme.fromKey(prefs[KEY_CARD_COLOR]).key,
            avatarId = prefs[KEY_AVATAR_ID]?.takeIf { it.isNotBlank() } ?: "cinema_reel",
            localAvatarPhotoPath = photoPath,
            createdAtMs = prefs[KEY_CREATED_AT_MS] ?: 0L,
            remoteProfileSynced = prefs[KEY_REMOTE_PROFILE_SYNCED] ?: false,
            lastRemoteError = prefs[KEY_LAST_REMOTE_ERROR]?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun ensureAutoCreatedProfile(
        watchlistCount: Int = 0,
        historyCount: Int = 0,
        followedCount: Int = 0,
    ): LocalFanProfileState {
        val currentPrefs = context.fanProfileDataStore.data.first()
        val existingId = currentPrefs[KEY_PROFILE_ID].orEmpty()
        val deviceId = currentPrefs[KEY_DEVICE_ID].orEmpty().ifBlank { UUID.randomUUID().toString().take(12) }
        val deviceName = defaultDeviceLabel()
        val nowMs = System.currentTimeMillis()
        val currentDevice = FanDeviceInfo(deviceId = deviceId, deviceName = deviceName, lastActiveMs = nowMs)

        if (CinetraProfileCodec.isValidProfileId(existingId)) {
            val activeDevices = CinetraProfileCodec.capDevices(
                existing = decodeDevices(currentPrefs[KEY_DEVICES_JSON]),
                currentDevice = currentDevice,
                maxDevices = CinetraProfileCodec.MAX_DEVICES,
            )
            var pinSalt = currentPrefs[KEY_PROFILE_PIN_SALT].orEmpty()
            var pinHash = currentPrefs[KEY_PROFILE_PIN_HASH].orEmpty()
            if (pinSalt.isBlank() || pinHash.isBlank()) {
                val fallbackPin = PinSecurityHelper.generateSixDigitPin()
                pinSalt = PinSecurityHelper.generateSaltHex()
                pinHash = PinSecurityHelper.hashPin(fallbackPin, pinSalt)
            }
            val displayName = currentPrefs[KEY_DISPLAY_NAME].orEmpty().ifBlank { "Cinetra Fan" }
            val cardColor = FanCardColorTheme.fromKey(currentPrefs[KEY_CARD_COLOR]).key
            val avatarId = currentPrefs[KEY_AVATAR_ID]?.takeIf { it.isNotBlank() } ?: "cinema_reel"

            context.fanProfileDataStore.edit { p ->
                if (p[KEY_DEVICE_ID].isNullOrBlank()) p[KEY_DEVICE_ID] = deviceId
                if ((p[KEY_CREATED_AT_MS] ?: 0L) <= 0L) p[KEY_CREATED_AT_MS] = nowMs
                if (p[KEY_PROFILE_PIN_SALT].isNullOrBlank()) p[KEY_PROFILE_PIN_SALT] = pinSalt
                if (p[KEY_PROFILE_PIN_HASH].isNullOrBlank()) p[KEY_PROFILE_PIN_HASH] = pinHash
                p[KEY_DEVICE_NAME] = deviceName
                p[KEY_DEVICES_JSON] = encodeDevices(activeDevices)
            }

            val alreadySyncedRemotely = currentPrefs[KEY_REMOTE_PROFILE_SYNCED] ?: false
            if (!alreadySyncedRemotely) {
                ensureRemoteProfileExistsAndSync(
                    profileId = existingId,
                    displayName = displayName,
                    pinHash = pinHash,
                    pinSalt = pinSalt,
                    devices = activeDevices,
                    watchlistCount = watchlistCount,
                    historyCount = historyCount,
                    followedCount = followedCount,
                    cardColor = cardColor,
                    avatarId = avatarId,
                    nowMs = nowMs,
                )
            } else {
                touchLastActiveIfDue(
                    profileId = existingId,
                    displayName = displayName,
                    pinHash = pinHash,
                    pinSalt = pinSalt,
                    devices = activeDevices,
                    watchlistCount = watchlistCount,
                    historyCount = historyCount,
                    followedCount = followedCount,
                    cardColor = cardColor,
                    avatarId = avatarId,
                )
            }
            return profileStateFlow.first()
        }

        val generatedId = CinetraProfileCodec.generateProfileId()
        val plainPin = PinSecurityHelper.generateSixDigitPin()
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(plainPin, salt)

        context.fanProfileDataStore.edit { prefs ->
            prefs[KEY_PROFILE_ID] = generatedId
            prefs[KEY_DISPLAY_NAME] = "Cinetra Fan"
            prefs[KEY_PROFILE_PIN_SALT] = salt
            prefs[KEY_PROFILE_PIN_HASH] = hash
            prefs[KEY_DEVICE_ID] = deviceId
            prefs[KEY_DEVICE_NAME] = deviceName
            prefs[KEY_DEVICES_JSON] = encodeDevices(listOf(currentDevice))
            prefs[KEY_PENDING_REVEAL_PIN] = plainPin
            prefs[KEY_FIRST_MODAL_ACK] = false
            prefs[KEY_CREATED_AT_MS] = nowMs
            prefs[KEY_CARD_COLOR] = FanCardColorTheme.DEEP_RED.key
            prefs[KEY_AVATAR_ID] = "cinema_reel"
            prefs[KEY_REMOTE_PROFILE_SYNCED] = false
            prefs.remove(KEY_LAST_REMOTE_ERROR)
        }

        writeRemoteProfileCreate(
            profileId = generatedId,
            displayName = "Cinetra Fan",
            pinHash = hash,
            pinSalt = salt,
            devices = listOf(currentDevice),
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            cardColor = FanCardColorTheme.DEEP_RED.key,
            avatarId = "cinema_reel",
            nowMs = nowMs,
        )

        return profileStateFlow.first()
    }

    private suspend fun writeRemoteProfileCreate(
        profileId: String,
        displayName: String,
        pinHash: String,
        pinSalt: String,
        devices: List<FanDeviceInfo>,
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
        cardColor: String,
        avatarId: String,
        nowMs: Long,
    ): Boolean {
        val currentUid = auth.currentUser?.uid
        val googleLinked = currentUid != null
        val payloadWithVisuals = FanProfileFirestorePayload.buildCreateMap(
            profileId = profileId,
            displayName = displayName,
            pinHash = pinHash,
            pinSalt = pinSalt,
            devices = devices,
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            googleLinked = googleLinked,
            authUid = currentUid,
            cardColor = cardColor,
            avatarId = avatarId,
        )
        val basePayload = FanProfileFirestorePayload.buildCreateMap(
            profileId = profileId,
            displayName = displayName,
            pinHash = pinHash,
            pinSalt = pinSalt,
            devices = devices,
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            googleLinked = googleLinked,
            authUid = currentUid,
            cardColor = null,
            avatarId = null,
        )
        val created = runCatching {
            withTimeoutOrNull(5_000L) {
                firestore.collection("profiles").document(profileId).set(payloadWithVisuals).await()
            } ?: throw IllegalStateException("Firestore remote create timed out")
        }.recoverCatching { firstErr ->
            Log.w(TAG, "Retrying profiles/$profileId create without visual fields: ${firstErr.message}")
            withTimeoutOrNull(5_000L) {
                firestore.collection("profiles").document(profileId).set(basePayload).await()
            } ?: throw IllegalStateException("Firestore fallback create timed out")
        }
        return if (created.isSuccess) {
            context.fanProfileDataStore.edit { p ->
                p[KEY_LAST_ACTIVE_PING_MS] = nowMs
                p[KEY_REMOTE_PROFILE_SYNCED] = true
                p.remove(KEY_LAST_REMOTE_ERROR)
            }
            Log.i(TAG, "Synced Fan Card profile profiles/$profileId to Firestore")
            true
        } else {
            val err = created.exceptionOrNull()
            val errMsg = err?.message ?: err?.javaClass?.simpleName ?: "Unknown Firestore write error"
            Log.e(TAG, "Failed to create profiles/$profileId in Firestore: $errMsg", err)
            context.fanProfileDataStore.edit { p ->
                p[KEY_REMOTE_PROFILE_SYNCED] = false
                p[KEY_LAST_REMOTE_ERROR] = errMsg
            }
            false
        }
    }

    private suspend fun ensureRemoteProfileExistsAndSync(
        profileId: String,
        displayName: String,
        pinHash: String,
        pinSalt: String,
        devices: List<FanDeviceInfo>,
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
        cardColor: String,
        avatarId: String,
        nowMs: Long,
    ) {
        val docRef = firestore.collection("profiles").document(profileId)
        val existingSnap = runCatching {
            withTimeoutOrNull(5_000L) { docRef.get().await() }
        }.getOrNull()
        if (existingSnap != null && existingSnap.exists()) {
            val currentUid = auth.currentUser?.uid
            val googleLinked = currentUid != null
            val updateWithVisuals = FanProfileFirestorePayload.buildUpdateMap(
                profileId = profileId,
                displayName = displayName,
                devices = devices,
                watchlistCount = watchlistCount,
                historyCount = historyCount,
                followedCount = followedCount,
                googleLinked = googleLinked,
                authUid = currentUid,
                cardColor = cardColor,
                avatarId = avatarId,
            )
            val baseUpdate = FanProfileFirestorePayload.buildUpdateMap(
                profileId = profileId,
                displayName = displayName,
                devices = devices,
                watchlistCount = watchlistCount,
                historyCount = historyCount,
                followedCount = followedCount,
                googleLinked = googleLinked,
                authUid = currentUid,
                cardColor = null,
                avatarId = null,
            )
            val updated = runCatching {
                withTimeoutOrNull(5_000L) { docRef.update(updateWithVisuals).await() }
                    ?: throw IllegalStateException("Profile update timed out")
            }.recoverCatching {
                withTimeoutOrNull(5_000L) { docRef.update(baseUpdate).await() }
                    ?: throw IllegalStateException("Profile fallback update timed out")
            }
            if (updated.isSuccess) {
                context.fanProfileDataStore.edit { p ->
                    p[KEY_LAST_ACTIVE_PING_MS] = nowMs
                    p[KEY_REMOTE_PROFILE_SYNCED] = true
                    p.remove(KEY_LAST_REMOTE_ERROR)
                }
            } else {
                val err = updated.exceptionOrNull()
                val errMsg = err?.message ?: "Unknown Firestore update error"
                Log.e(TAG, "Failed updating existing profiles/$profileId: $errMsg", err)
                context.fanProfileDataStore.edit { p -> p[KEY_LAST_REMOTE_ERROR] = errMsg }
            }
        } else {
            writeRemoteProfileCreate(
                profileId = profileId,
                displayName = displayName,
                pinHash = pinHash,
                pinSalt = pinSalt,
                devices = devices,
                watchlistCount = watchlistCount,
                historyCount = historyCount,
                followedCount = followedCount,
                cardColor = cardColor,
                avatarId = avatarId,
                nowMs = nowMs,
            )
        }
    }

    private suspend fun touchLastActiveIfDue(
        profileId: String,
        displayName: String,
        pinHash: String,
        pinSalt: String,
        devices: List<FanDeviceInfo>,
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
        cardColor: String,
        avatarId: String,
    ) {
        val prefs = context.fanProfileDataStore.data.first()
        val lastPingMs = prefs[KEY_LAST_ACTIVE_PING_MS] ?: 0L
        val nowMs = System.currentTimeMillis()
        if (!ActivePingThrottlePolicy.shouldUpdateLastActive(lastPingMs, nowMs)) return

        val currentUid = auth.currentUser?.uid
        val googleLinked = currentUid != null
        val updateWithVisuals = FanProfileFirestorePayload.buildUpdateMap(
            profileId = profileId,
            displayName = displayName,
            devices = devices,
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            googleLinked = googleLinked,
            authUid = currentUid,
            cardColor = cardColor,
            avatarId = avatarId,
        )
        val baseUpdate = FanProfileFirestorePayload.buildUpdateMap(
            profileId = profileId,
            displayName = displayName,
            devices = devices,
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            googleLinked = googleLinked,
            authUid = currentUid,
            cardColor = null,
            avatarId = null,
        )

        val updated = runCatching {
            firestore.collection("profiles").document(profileId).update(updateWithVisuals).await()
        }.recoverCatching {
            firestore.collection("profiles").document(profileId).update(baseUpdate).await()
        }
        if (updated.isSuccess) {
            context.fanProfileDataStore.edit { p ->
                p[KEY_LAST_ACTIVE_PING_MS] = nowMs
                p[KEY_REMOTE_PROFILE_SYNCED] = true
                p.remove(KEY_LAST_REMOTE_ERROR)
            }
        } else {
            val updateErr = updated.exceptionOrNull()
            Log.w(TAG, "Profile ping failed for profiles/$profileId (${updateErr?.message}); verifying/creating doc")
            ensureRemoteProfileExistsAndSync(
                profileId = profileId,
                displayName = displayName,
                pinHash = pinHash,
                pinSalt = pinSalt,
                devices = devices,
                watchlistCount = watchlistCount,
                historyCount = historyCount,
                followedCount = followedCount,
                cardColor = cardColor,
                avatarId = avatarId,
                nowMs = nowMs,
            )
        }
    }

    suspend fun acknowledgeFirstFanCardReveal() {
        context.fanProfileDataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_REVEAL_PIN)
            prefs[KEY_FIRST_MODAL_ACK] = true
        }
    }

    suspend fun regenerateProfilePin(): Result<String> = runCatching {
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        require(CinetraProfileCodec.isValidProfileId(profileId)) { "No active profile." }

        val newPin = PinSecurityHelper.generateSixDigitPin()
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(newPin, salt)

        context.fanProfileDataStore.edit { p ->
            p[KEY_PROFILE_PIN_SALT] = salt
            p[KEY_PROFILE_PIN_HASH] = hash
        }

        runCatching {
            firestore.collection("profiles").document(profileId)
                .update(
                    mapOf(
                        "pinHash" to hash,
                        "pinSalt" to salt,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }
        newPin
    }

    suspend fun changeProfilePin(currentPin: String, newPin: String): Result<Unit> = runCatching {
        require(PinSecurityHelper.isValidSixDigitPin(newPin)) { "New PIN must be 6 digits." }
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        val currentHash = prefs[KEY_PROFILE_PIN_HASH].orEmpty()
        val currentSalt = prefs[KEY_PROFILE_PIN_SALT].orEmpty()
        require(PinSecurityHelper.verifyPin(currentPin, currentHash, currentSalt)) { "Current PIN is incorrect." }

        val nextSalt = PinSecurityHelper.generateSaltHex()
        val nextHash = PinSecurityHelper.hashPin(newPin, nextSalt)
        context.fanProfileDataStore.edit { p ->
            p[KEY_PROFILE_PIN_SALT] = nextSalt
            p[KEY_PROFILE_PIN_HASH] = nextHash
        }
        runCatching {
            firestore.collection("profiles").document(profileId)
                .update(
                    mapOf(
                        "pinHash" to nextHash,
                        "pinSalt" to nextSalt,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }
        Unit
    }

    suspend fun updateDisplayName(newName: String): Result<Unit> = runCatching {
        val cleaned = newName.trim().take(40)
        require(cleaned.length >= 2) { "Display name must be at least 2 characters." }
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        context.fanProfileDataStore.edit { p ->
            p[KEY_DISPLAY_NAME] = cleaned
        }
        if (CinetraProfileCodec.isValidProfileId(profileId)) {
            runCatching {
                firestore.collection("profiles").document(profileId)
                    .update(mapOf("displayName" to cleaned, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }
        }
        Unit
    }

    suspend fun restoreProfileByIdAndPin(rawId: String, pin: String): Result<LocalFanProfileState> = runCatching {
        val normalizedId = rawId.trim().uppercase()
        require(CinetraProfileCodec.isValidProfileId(normalizedId)) { "Enter a valid ID like CT-123ABC." }
        require(PinSecurityHelper.isValidSixDigitPin(pin)) { "Enter your 6-digit Fan Card PIN." }

        val snap = firestore.collection("profiles").document(normalizedId).get().await()
        require(snap.exists()) { "Profile $normalizedId was not found." }

        val remote = snap.toObject(CinetraFanProfile::class.java)
            ?: throw IllegalStateException("Profile data unavailable.")
        require(PinSecurityHelper.verifyPin(pin, remote.pinHash, remote.pinSalt)) {
            "Incorrect 6-digit PIN for $normalizedId."
        }

        val currentPrefs = context.fanProfileDataStore.data.first()
        val deviceId = currentPrefs[KEY_DEVICE_ID].orEmpty().ifBlank { UUID.randomUUID().toString().take(12) }
        val deviceName = defaultDeviceLabel()
        val nowMs = System.currentTimeMillis()
        val currentDevice = FanDeviceInfo(deviceId = deviceId, deviceName = deviceName, lastActiveMs = nowMs)
        val updatedDevices = CinetraProfileCodec.capDevices(
            existing = remote.devices,
            currentDevice = currentDevice,
            maxDevices = CinetraProfileCodec.MAX_DEVICES,
        )
        val restoredColor = FanCardColorTheme.fromKey(remote.cardColor).key
        val restoredAvatar = remote.avatarId.takeIf { it.isNotBlank() } ?: "cinema_reel"
        val restoredCreatedAtMs = remote.createdAt?.seconds?.times(1000L) ?: nowMs

        context.fanProfileDataStore.edit { p ->
            p[KEY_PROFILE_ID] = normalizedId
            p[KEY_DISPLAY_NAME] = remote.displayName.ifBlank { "Cinetra Fan" }
            p[KEY_PROFILE_PIN_SALT] = remote.pinSalt
            p[KEY_PROFILE_PIN_HASH] = remote.pinHash
            p[KEY_DEVICE_ID] = deviceId
            p[KEY_DEVICE_NAME] = deviceName
            p[KEY_DEVICES_JSON] = encodeDevices(updatedDevices)
            p[KEY_CARD_COLOR] = restoredColor
            p[KEY_AVATAR_ID] = restoredAvatar
            p[KEY_CREATED_AT_MS] = restoredCreatedAtMs
            p.remove(KEY_PENDING_REVEAL_PIN)
            p[KEY_FIRST_MODAL_ACK] = true
            p[KEY_REMOTE_PROFILE_SYNCED] = true
            p.remove(KEY_LAST_REMOTE_ERROR)
        }

        runCatching {
            firestore.collection("profiles").document(normalizedId)
                .update(
                    mapOf(
                        "ctId" to normalizedId,
                        "devices" to updatedDevices.map {
                            mapOf("deviceId" to it.deviceId, "deviceName" to it.deviceName, "lastActiveMs" to it.lastActiveMs)
                        },
                        "deviceCount" to updatedDevices.size,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }.onFailure { err ->
            Log.w(TAG, "Restored profile remote ping warning for $normalizedId: ${err.message}")
        }
        profileStateFlow.first()
    }

    suspend fun updateCardColor(theme: FanCardColorTheme): Result<Unit> = runCatching {
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        context.fanProfileDataStore.edit { p ->
            p[KEY_CARD_COLOR] = theme.key
        }
        if (CinetraProfileCodec.isValidProfileId(profileId)) {
            runCatching {
                firestore.collection("profiles").document(profileId)
                    .update(mapOf("cardColor" to theme.key, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "Skipped remote cardColor sync (rules may need deploy): ${err.message}")
            }
        }
        Unit
    }

    suspend fun updateAvatarId(avatarId: String): Result<Unit> = runCatching {
        val cleaned = avatarId.trim().take(40).ifBlank { "cinema_reel" }
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        context.fanProfileDataStore.edit { p ->
            p[KEY_AVATAR_ID] = cleaned
            p.remove(KEY_LOCAL_AVATAR_PATH)
        }
        File(context.filesDir, "avatars/fan_avatar.png").delete()
        if (CinetraProfileCodec.isValidProfileId(profileId)) {
            runCatching {
                firestore.collection("profiles").document(profileId)
                    .update(mapOf("avatarId" to cleaned, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "Skipped remote avatarId sync (rules may need deploy): ${err.message}")
            }
        }
        Unit
    }

    suspend fun saveLocalAvatarPhoto(sourceUri: Uri): Result<String> = runCatching {
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > 512 && boundsOpts.outHeight / sampleSize > 512) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: throw IllegalStateException("Could not read selected photo.")

            val side = minOf(decoded.width, decoded.height)
            val left = ((decoded.width - side) / 2).coerceAtLeast(0)
            val top = ((decoded.height - side) / 2).coerceAtLeast(0)
            val square = Bitmap.createBitmap(decoded, left, top, side, side)
            val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)

            val avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }
            val outFile = File(avatarDir, "fan_avatar_${System.currentTimeMillis()}.png")
            avatarDir.listFiles()?.forEach { old -> if (old.name.startsWith("fan_avatar")) old.delete() }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)
            }
            if (square !== decoded) decoded.recycle()
            if (scaled !== square) square.recycle()
            scaled.recycle()

            context.fanProfileDataStore.edit { p ->
                p[KEY_LOCAL_AVATAR_PATH] = outFile.absolutePath
            }
            outFile.absolutePath
        }
    }

    suspend fun clearLocalAvatarPhoto() {
        val prefs = context.fanProfileDataStore.data.first()
        val path = prefs[KEY_LOCAL_AVATAR_PATH]
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
        context.fanProfileDataStore.edit { p -> p.remove(KEY_LOCAL_AVATAR_PATH) }
    }

    suspend fun removeDevice(targetDeviceId: String): Result<Unit> = runCatching {
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        val remaining = decodeDevices(prefs[KEY_DEVICES_JSON]).filterNot { it.deviceId == targetDeviceId }
        context.fanProfileDataStore.edit { p ->
            p[KEY_DEVICES_JSON] = encodeDevices(remaining)
        }
        if (CinetraProfileCodec.isValidProfileId(profileId)) {
            runCatching {
                firestore.collection("profiles").document(profileId)
                    .update(
                        mapOf(
                            "devices" to remaining.map {
                                mapOf("deviceId" to it.deviceId, "deviceName" to it.deviceName, "lastActiveMs" to it.lastActiveMs)
                            },
                            "deviceCount" to remaining.size,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
            }
        }
        Unit
    }

    suspend fun refreshRemoteDevices(): Result<Unit> = runCatching {
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        if (!CinetraProfileCodec.isValidProfileId(profileId)) return@runCatching
        val snap = firestore.collection("profiles").document(profileId).get().await()
        val remote = snap.toObject(CinetraFanProfile::class.java) ?: return@runCatching
        if (remote.devices.isNotEmpty()) {
            context.fanProfileDataStore.edit { p ->
                p[KEY_DEVICES_JSON] = encodeDevices(remote.devices.sortedByDescending { it.lastActiveMs }.take(CinetraProfileCodec.MAX_DEVICES))
            }
        }
    }

    suspend fun updateRemoteSummaryCounts(
        watchlistCount: Int,
        historyCount: Int,
        followedCount: Int,
    ) {
        val prefs = context.fanProfileDataStore.data.first()
        val profileId = prefs[KEY_PROFILE_ID].orEmpty()
        if (!CinetraProfileCodec.isValidProfileId(profileId)) return
        runCatching {
            firestore.collection("profiles").document(profileId)
                .update(
                    mapOf(
                        "watchlistCount" to watchlistCount,
                        "historyCount" to historyCount,
                        "followedCount" to followedCount,
                        "googleLinked" to (auth.currentUser != null),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }
    }

    /**
     * Sign in with Google via Jetpack Credential Manager (`GetSignInWithGoogleOption`).
     * Anonymous sign-in is strictly forbidden.
     */
    suspend fun signInWithGoogle(activityContext: Context, webClientId: String): Result<String> {
        val activity = activityContext.findActivity()
            ?: return Result.failure(IllegalStateException("Activity context required for Google Sign-In."))
        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = credentialManager.getCredential(request = request, context = activity)
            val customCred = result.credential as? CustomCredential
                ?: return Result.failure(IllegalStateException("Unsupported credential type returned."))
            if (customCred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return Result.failure(IllegalStateException("Invalid Google ID credential."))
            }
            val googleCred = GoogleIdTokenCredential.createFrom(customCred.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Google Sign-In did not return a user."))

            val prefs = context.fanProfileDataStore.data.first()
            val profileId = prefs[KEY_PROFILE_ID].orEmpty()
            context.fanProfileDataStore.edit { p ->
                p[KEY_GOOGLE_UID] = user.uid
                p[KEY_GOOGLE_EMAIL] = user.email.orEmpty()
                p[KEY_GOOGLE_NAME] = user.displayName.orEmpty()
            }
            if (CinetraProfileCodec.isValidProfileId(profileId)) {
                runCatching {
                    firestore.collection("profiles").document(profileId)
                        .update(
                            mapOf(
                                "authUid" to user.uid,
                                "googleLinked" to true,
                                "lastActiveAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                }
            }
            Result.success(user.email ?: user.displayName ?: "Signed in")
        } catch (e: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Sign-in canceled."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOutGoogle(activityContext: Context) {
        withContext(NonCancellable) {
            val prefs = runCatching { context.fanProfileDataStore.data.first() }.getOrNull()
            val profileId = prefs?.get(KEY_PROFILE_ID).orEmpty()
            if (CinetraProfileCodec.isValidProfileId(profileId)) {
                runCatching {
                    firestore.collection("profiles").document(profileId)
                        .update(
                            mapOf(
                                "googleLinked" to false,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                }
            }
            runCatching { auth.signOut() }
            runCatching {
                CredentialManager.create(activityContext).clearCredentialState(ClearCredentialStateRequest())
            }
            context.fanProfileDataStore.edit { p ->
                p.remove(KEY_GOOGLE_UID)
                p.remove(KEY_GOOGLE_EMAIL)
                p.remove(KEY_GOOGLE_NAME)
            }
        }
    }

    suspend fun syncLibraryWithCloud(
        localWatchlist: List<UserMediaEntry>,
        localHistory: List<RecentlyViewedEntry>,
        localFollowed: List<FollowedSeriesRecord>,
        localSettings: NonSecuritySyncSettings,
    ): Result<Triple<List<UserMediaEntry>, Pair<List<RecentlyViewedEntry>, List<FollowedSeriesRecord>>, NonSecuritySyncSettings>> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to use Cinetra Cloud Sync."))

        return runCatching {
            val docRef = firestore.collection("users")
                .document(user.uid)
                .collection("sync")
                .document("library")

            val remoteSnap = docRef.get().await()
            val remotePayload = if (remoteSnap.exists()) remoteSnap.toObject(SyncLibraryPayload::class.java) else null

            val remoteWatchlist = CinetraProfileCodec.decodeWatchlistJson(remotePayload?.watchlistJson)
            val remoteHistory = CinetraProfileCodec.decodeHistoryJson(remotePayload?.historyJson)
            val remoteFollowed = FollowedSeriesStore.decode(remotePayload?.followedSeriesJson)
            val remoteSettings = CinetraProfileCodec.decodeSyncSettingsJson(remotePayload?.settingsJson)

            val mergedWatchlist = CinetraProfileCodec.mergeWatchlist(localWatchlist, remoteWatchlist)
            val mergedHistory = CinetraProfileCodec.mergeHistory(localHistory, remoteHistory)
            val mergedFollowed = CinetraProfileCodec.mergeFollowedSeries(localFollowed, remoteFollowed)
            val mergedSettings = CinetraProfileCodec.mergeNonSecuritySettings(localSettings, remoteSettings)

            val upload = hashMapOf<String, Any>(
                "watchlistJson" to CinetraProfileCodec.encodeWatchlistJson(mergedWatchlist),
                "historyJson" to CinetraProfileCodec.encodeHistoryJson(mergedHistory),
                "followedSeriesJson" to FollowedSeriesStore.encode(mergedFollowed),
                "settingsJson" to CinetraProfileCodec.encodeSyncSettingsJson(mergedSettings),
                "deviceName" to defaultDeviceLabel(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(upload, SetOptions.merge()).await()

            val nowMs = System.currentTimeMillis()
            context.fanProfileDataStore.edit { p ->
                p[KEY_LAST_SYNCED_MS] = nowMs
            }

            Triple(mergedWatchlist, mergedHistory to mergedFollowed, mergedSettings)
        }
    }

    private fun defaultDeviceLabel(): String {
        val mfg = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        return listOf(mfg, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Android Device" }
    }

    private fun encodeDevices(list: List<FanDeviceInfo>): String {
        val arr = JSONArray()
        list.take(10).forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("deviceId", d.deviceId)
                    put("deviceName", d.deviceName)
                    put("lastActiveMs", d.lastActiveMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeDevices(json: String?): List<FanDeviceInfo> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("deviceId").trim()
                    if (id.isBlank()) continue
                    add(
                        FanDeviceInfo(
                            deviceId = id,
                            deviceName = obj.optString("deviceName", "Android Device"),
                            lastActiveMs = obj.optLong("lastActiveMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private companion object {
        const val TAG = "CinetraProfileSync"
        val KEY_PROFILE_ID = stringPreferencesKey("fan_profile_id")
        val KEY_DISPLAY_NAME = stringPreferencesKey("fan_display_name")
        val KEY_PROFILE_PIN_SALT = stringPreferencesKey("fan_profile_pin_salt")
        val KEY_PROFILE_PIN_HASH = stringPreferencesKey("fan_profile_pin_hash")
        val KEY_DEVICE_ID = stringPreferencesKey("fan_device_id")
        val KEY_DEVICE_NAME = stringPreferencesKey("fan_device_name")
        val KEY_DEVICES_JSON = stringPreferencesKey("fan_devices_json")
        val KEY_PENDING_REVEAL_PIN = stringPreferencesKey("fan_pending_reveal_pin")
        val KEY_FIRST_MODAL_ACK = booleanPreferencesKey("fan_first_modal_ack")
        val KEY_GOOGLE_UID = stringPreferencesKey("sync_google_uid")
        val KEY_GOOGLE_EMAIL = stringPreferencesKey("sync_google_email")
        val KEY_GOOGLE_NAME = stringPreferencesKey("sync_google_name")
        val KEY_LAST_SYNCED_MS = longPreferencesKey("sync_last_synced_ms")
        val KEY_LAST_ACTIVE_PING_MS = longPreferencesKey("fan_last_active_ping_ms")
        val KEY_CARD_COLOR = stringPreferencesKey("fan_card_color")
        val KEY_AVATAR_ID = stringPreferencesKey("fan_avatar_id")
        val KEY_LOCAL_AVATAR_PATH = stringPreferencesKey("fan_local_avatar_path")
        val KEY_CREATED_AT_MS = longPreferencesKey("fan_created_at_ms")
        val KEY_REMOTE_PROFILE_SYNCED = booleanPreferencesKey("fan_remote_profile_synced")
        val KEY_LAST_REMOTE_ERROR = stringPreferencesKey("fan_last_remote_error")
    }
}
