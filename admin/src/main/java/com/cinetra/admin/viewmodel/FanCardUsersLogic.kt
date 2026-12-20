package com.cinetra.admin.viewmodel

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminFanDeviceSummary(
    val deviceId: String,
    val deviceName: String,
    val lastActiveMs: Long?,
)

/**
 * Read-only Admin representation of a Fan Card profile document (`profiles/{profileId}`).
 * Intentionally excludes PIN, PIN hash, and PIN salt so secrets are never mapped or exposed.
 */
data class AdminFanCardUserItem(
    val docId: String,
    val displayName: String,
    val ctId: String,
    val createdAtMs: Long?,
    val lastActiveAtMs: Long?,
    val deviceCount: Int?,
    val watchlistCount: Int?,
    val historyCount: Int?,
    val followedCount: Int?,
    val googleLinked: Boolean,
    val devices: List<AdminFanDeviceSummary>,
)

enum class FanCardUserSortOrder(val label: String) {
    NEWEST_FIRST("Newest First"),
    RECENTLY_ACTIVE("Recently Active"),
}

/**
 * Explicit sealed UI state for Fan Card Users screen.
 * Guaranteed to terminate in either [Success] or [Error] with a Retry button.
 * Never remains in [Loading] indefinitely.
 */
sealed interface FanUsersUiState {
    data object Loading : FanUsersUiState
    data class Success(
        val users: List<AdminFanCardUserItem>,
        val loadedAtMs: Long = System.currentTimeMillis(),
    ) : FanUsersUiState
    data class Error(
        val message: String,
        val canRetry: Boolean = true,
        val errorCode: String? = null,
    ) : FanUsersUiState
}

object FanCardUsersLogic {

    fun mapRawDocument(docId: String, raw: Map<String, Any?>): AdminFanCardUserItem {
        val rawName = (raw["displayName"] as? String)?.trim().orEmpty()
        val displayName = if (rawName.isNotEmpty()) rawName else "—"

        val rawCtId = (raw["ctId"] as? String)?.trim().orEmpty()
            .ifBlank { (raw["profileId"] as? String)?.trim().orEmpty() }
            .ifBlank { docId.trim() }
        val ctId = if (rawCtId.isNotEmpty()) rawCtId.uppercase(Locale.US) else "—"

        val devices = parseDevices(raw["devices"])

        val hasDeviceCountField = raw.containsKey("deviceCount") && raw["deviceCount"] is Number
        val explicitDeviceCount = (raw["deviceCount"] as? Number)?.toInt()?.coerceAtLeast(0)
        val hasDevicesListField = raw.containsKey("devices") && raw["devices"] is List<*>
        val deviceCount: Int? = when {
            hasDeviceCountField -> maxOf(explicitDeviceCount ?: 0, devices.size)
            hasDevicesListField -> devices.size
            else -> null
        }

        val watchlistCount = (raw["watchlistCount"] as? Number)?.toInt()?.coerceAtLeast(0)
        val historyCount = (raw["historyCount"] as? Number)?.toInt()?.coerceAtLeast(0)
        val followedCount = (raw["followedCount"] as? Number)?.toInt()?.coerceAtLeast(0)

        val createdAtMs = parseTimestampMs(raw["createdAt"])
        val deviceMaxActiveMs = devices.mapNotNull { it.lastActiveMs }.maxOrNull()
        val lastActiveAtMs = parseTimestampMs(raw["lastActiveAt"])
            ?: parseTimestampMs(raw["updatedAt"])
            ?: deviceMaxActiveMs

        val explicitGoogleLinked = raw["googleLinked"] as? Boolean
        val authUid = (raw["authUid"] as? String)?.trim()
        val googleLinked = explicitGoogleLinked ?: !authUid.isNullOrBlank()

        return AdminFanCardUserItem(
            docId = docId.ifBlank { ctId },
            displayName = displayName,
            ctId = ctId,
            createdAtMs = createdAtMs,
            lastActiveAtMs = lastActiveAtMs,
            deviceCount = deviceCount,
            watchlistCount = watchlistCount,
            historyCount = historyCount,
            followedCount = followedCount,
            googleLinked = googleLinked,
            devices = devices,
        )
    }

    fun filterAndSort(
        users: List<AdminFanCardUserItem>,
        query: String,
        sortOrder: FanCardUserSortOrder,
    ): List<AdminFanCardUserItem> {
        val needle = query.trim().lowercase(Locale.US)
        val filtered = if (needle.isEmpty()) {
            users
        } else {
            users.filter { user ->
                user.displayName.lowercase(Locale.US).contains(needle) ||
                    user.ctId.lowercase(Locale.US).contains(needle) ||
                    user.docId.lowercase(Locale.US).contains(needle)
            }
        }

        return when (sortOrder) {
            FanCardUserSortOrder.NEWEST_FIRST -> filtered.sortedWith(
                compareByDescending<AdminFanCardUserItem> { it.createdAtMs ?: Long.MIN_VALUE }
                    .thenByDescending { it.lastActiveAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.ctId }
            )
            FanCardUserSortOrder.RECENTLY_ACTIVE -> filtered.sortedWith(
                compareByDescending<AdminFanCardUserItem> { it.lastActiveAtMs ?: Long.MIN_VALUE }
                    .thenByDescending { it.createdAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.ctId }
            )
        }
    }

    fun formatTimestampOrDash(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        val formatter = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US)
        return formatter.format(Date(epochMs))
    }

    fun formatCountOrDash(value: Int?): String = value?.toString() ?: "—"

    fun formatCountSummary(
        totalCount: Int,
        filteredCount: Int,
        query: String,
    ): String {
        val safeTotal = totalCount.coerceAtLeast(0)
        val safeFiltered = filteredCount.coerceIn(0, safeTotal)
        return if (query.isBlank()) {
            "Total Profiles: $safeTotal"
        } else {
            "Showing $safeFiltered filtered of $safeTotal total"
        }
    }

    fun resolveLoadResult(
        result: Result<List<AdminFanCardUserItem>>,
        loadedAtMs: Long = System.currentTimeMillis(),
    ): FanUsersUiState {
        return result.fold(
            onSuccess = { FanUsersUiState.Success(users = it, loadedAtMs = loadedAtMs) },
            onFailure = { err ->
                val message = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Failed to load Fan Card users."
                val code = if (message.startsWith("[")) {
                    message.substringAfter("[").substringBefore("]")
                } else null
                FanUsersUiState.Error(
                    message = message,
                    canRetry = true,
                    errorCode = code,
                )
            },
        )
    }

    private fun parseDevices(rawDevices: Any?): List<AdminFanDeviceSummary> {
        val list = rawDevices as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val deviceId = (map["deviceId"] as? String)?.trim().orEmpty().ifBlank { "—" }
            val deviceName = (map["deviceName"] as? String)?.trim().orEmpty().ifBlank { "Android Device" }
            val lastActiveMs = parseTimestampMs(map["lastActiveMs"])
            AdminFanDeviceSummary(
                deviceId = deviceId,
                deviceName = deviceName,
                lastActiveMs = lastActiveMs,
            )
        }
    }

    private fun parseTimestampMs(raw: Any?): Long? = when (raw) {
        is Timestamp -> raw.toDate().time.takeIf { it > 0L }
        is Date -> raw.time.takeIf { it > 0L }
        is Number -> raw.toLong().takeIf { it > 0L }
        else -> null
    }
}
