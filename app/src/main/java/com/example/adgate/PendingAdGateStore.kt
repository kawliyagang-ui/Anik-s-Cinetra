package com.example.adgate

import android.content.Context

/**
 * Synchronous SharedPreferences-backed persistence for an in-flight external Chrome ad gate
 * so rotation and OS process death preserve the pending state, launch timestamp, and action metadata.
 */
class PendingAdGateStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(state: PendingAdGateState) {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_SMART_LINK_URL, state.smartLinkUrl)
            .putString(KEY_STAGE, state.stage.name)
            .putLong(KEY_LAUNCHED_AT_MS, state.launchedAtMs)
            .putString(KEY_ACTION_TYPE, state.actionType.name)
            .putString(KEY_ACTION_LABEL, state.actionLabel)
            .putString(KEY_RESUME_CONTENT_ID, state.resumeContentId)
            .putString(KEY_RESUME_DOWNLOAD_ID, state.resumeDownloadId)
            .putString(KEY_RESUME_MEDIA_TYPE, state.resumeMediaType)
            .putString(KEY_RESUME_EMBED_URL, state.resumeEmbedUrl)
            .commit()
    }

    fun load(): PendingAdGateState? {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val url = prefs.getString(KEY_SMART_LINK_URL, "").orEmpty().trim()
        if (url.isEmpty()) {
            clear()
            return null
        }
        val stage = runCatching {
            AdGateStage.valueOf(prefs.getString(KEY_STAGE, AdGateStage.NOTICE.name) ?: AdGateStage.NOTICE.name)
        }.getOrDefault(AdGateStage.NOTICE)
        val actionType = runCatching {
            AdGateActionType.valueOf(
                prefs.getString(KEY_ACTION_TYPE, AdGateActionType.GENERIC.name) ?: AdGateActionType.GENERIC.name
            )
        }.getOrDefault(AdGateActionType.GENERIC)
        return PendingAdGateState(
            smartLinkUrl = url,
            stage = stage,
            launchedAtMs = prefs.getLong(KEY_LAUNCHED_AT_MS, 0L),
            actionType = actionType,
            actionLabel = prefs.getString(KEY_ACTION_LABEL, "").orEmpty(),
            resumeContentId = prefs.getString(KEY_RESUME_CONTENT_ID, "").orEmpty(),
            resumeDownloadId = prefs.getString(KEY_RESUME_DOWNLOAD_ID, "").orEmpty(),
            resumeMediaType = prefs.getString(KEY_RESUME_MEDIA_TYPE, "").orEmpty(),
            resumeEmbedUrl = prefs.getString(KEY_RESUME_EMBED_URL, "").orEmpty(),
        )
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val PREFS_NAME = "cinetra_pending_ad_gate"
        const val KEY_ACTIVE = "active"
        const val KEY_SMART_LINK_URL = "smart_link_url"
        const val KEY_STAGE = "stage"
        const val KEY_LAUNCHED_AT_MS = "launched_at_ms"
        const val KEY_ACTION_TYPE = "action_type"
        const val KEY_ACTION_LABEL = "action_label"
        const val KEY_RESUME_CONTENT_ID = "resume_content_id"
        const val KEY_RESUME_DOWNLOAD_ID = "resume_download_id"
        const val KEY_RESUME_MEDIA_TYPE = "resume_media_type"
        const val KEY_RESUME_EMBED_URL = "resume_embed_url"
    }
}
