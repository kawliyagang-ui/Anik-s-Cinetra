package com.example.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.util.Log
import android.view.Surface
import com.example.R
import `is`.xyz.mpv.MPV
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.Utils
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Callbacks emitted by [CinetraMpvEngine], tagged with the engine session [generationId]
 * so the controller can strictly discard stale callbacks from prior sessions.
 */
interface CinetraEngineSink {
    fun onFileLoaded(generationId: Long, durationMs: Long)
    fun onPlaybackRestart(generationId: Long)
    fun onEndFile(generationId: Long, reason: Int, errorCode: Int, errorMessage: String?)
    fun onPauseChanged(generationId: Long, paused: Boolean)
    fun onBufferingChanged(generationId: Long, buffering: Boolean, cacheBufferingPercent: Int)
    fun onPositionChanged(generationId: Long, positionMs: Long, durationMs: Long, demuxerCacheEndMs: Long)
    fun onVideoParamsChanged(generationId: Long, width: Int, height: Int, codec: String?, fps: Float, hwdecCurrent: String?)
    fun onAudioParamsChanged(generationId: Long, codec: String?, channelCount: Int, sampleRate: Int)
    fun onTracksChanged(
        generationId: Long,
        videoTracks: List<UnifiedTrackInfo>,
        audioTracks: List<UnifiedTrackInfo>,
        subtitleTracks: List<UnifiedTrackInfo>,
    )
    fun onLogWarningOrError(generationId: Long, level: Int, prefix: String, text: String)
}

/**
 * Thin, serialized lifecycle wrapper over the single maintained FFmpeg-based core (`libmpv` via
 * `io.github.abdallahmehiz:mpv-android-lib`).
 *
 * Key safety invariants for Redmi Note 12 / MIUI / Android 7–16+:
 * - All native calls are guarded by [lock] and check [isClosed] + [mpv.isInitialized].
 * - `surfaceDestroyed` always disables VO (`vo=null`, `force-window=no`) BEFORE `detachSurface()`.
 * - `content://` URIs try real filesystem path first (fastest MKV cue seeking), falling back to
 *   `fdclose://<fd>` so descriptors are never leaked.
 * - Bundled `Noto Sans Bengali` font is copied into mpv's fonts directory with custom `fonts.conf`
 *   so HarfBuzz + libass render Bengali conjuncts cleanly even on devices without Bengali fonts.
 * - Hardware decode (`mediacodec-copy` / `auto-safe`) falls back seamlessly to FFmpeg software
 *   decode INSIDE this same libmpv instance (no second player engine).
 */
class CinetraMpvEngine(
    context: Context,
    private val sink: CinetraEngineSink,
) : MPV.EventObserver, MPV.LogObserver {

    companion object {
        private const val TAG = "CinetraMpv"

        // libmpv mpv_end_file_reason enum values
        const val END_FILE_REASON_EOF = 0
        const val END_FILE_REASON_STOP = 2
        const val END_FILE_REASON_QUIT = 3
        const val END_FILE_REASON_ERROR = 4
        const val END_FILE_REASON_REDIRECT = 5

        /**
         * Ensures CA bundle, Bengali font, and fontconfig config are prepared on disk before
         * initializing `MPV`. Idempotent and fast on repeat calls.
         */
        fun ensureMpvEnvironment(context: Context): Pair<File, File> {
            val appCtx = context.applicationContext
            val configDir = File(appCtx.filesDir, "mpv").apply { mkdirs() }
            val cacheDir = File(appCtx.cacheDir, "mpv").apply { mkdirs() }
            val fontsDir = File(configDir, "fonts").apply { mkdirs() }

            // Copy cacert.pem via library helper (into filesDir)
            runCatching { Utils.copyAssets(appCtx) }
            val caSrc = File(appCtx.filesDir, "cacert.pem")
            val caDst = File(configDir, "cacert.pem")
            if (caSrc.exists() && (!caDst.exists() || caDst.length() != caSrc.length())) {
                runCatching { caSrc.copyTo(caDst, overwrite = true) }
            }

            // Bundle Noto Sans Bengali TTF so Bengali conjuncts render properly with HarfBuzz + libass
            val bengaliFont = File(fontsDir, "NotoSansBengali-Regular.ttf")
            if (!bengaliFont.exists() || bengaliFont.length() == 0L) {
                runCatching {
                    appCtx.resources.openRawResource(R.font.noto_sans_bengali).use { input ->
                        FileOutputStream(bengaliFont).use { output -> input.copyTo(output) }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Unable to extract bundled Bengali font: ${err.message}")
                }
            }

            val fontsConf = File(configDir, "fonts.conf")
            val fontsConfXml = buildString {
                appendLine("<fontconfig>")
                appendLine("  <dir>${fontsDir.absolutePath}</dir>")
                appendLine("  <dir>/system/fonts/</dir>")
                appendLine("  <dir>/product/fonts/</dir>")
                appendLine("  <cachedir>${cacheDir.absolutePath}</cachedir>")
                appendLine("  <alias><family>serif</family>")
                appendLine("    <prefer><family>Noto Serif</family><family>Noto Sans Bengali</family></prefer>")
                appendLine("  </alias>")
                appendLine("  <alias><family>sans-serif</family>")
                appendLine("    <prefer><family>Roboto</family><family>Noto Sans</family><family>Noto Sans Bengali</family></prefer>")
                appendLine("  </alias>")
                appendLine("  <alias><family>monospace</family>")
                appendLine("    <prefer><family>Droid Sans Mono</family><family>Noto Sans Bengali</family></prefer>")
                appendLine("  </alias>")
                appendLine("</fontconfig>")
            }
            runCatching {
                fontsConf.writeText(fontsConfXml)
                File(appCtx.filesDir, "fonts.conf").writeText(fontsConfXml)
                Os.setenv("FONTCONFIG_FILE", fontsConf.absolutePath, true)
                Os.setenv("FONTCONFIG_PATH", configDir.absolutePath, true)
            }.onFailure { err ->
                Log.w(TAG, "Unable to write fonts.conf: ${err.message}")
            }

            return configDir to cacheDir
        }

        private fun formatDurationSeconds(ms: Long): String =
            String.format(Locale.US, "%.3f", ms.coerceAtLeast(0L) / 1000.0)
    }

    private val appContext = context.applicationContext
    private val lock = Any()

    @Volatile
    private var mpv: MPV? = null

    @Volatile
    private var isClosed = false

    @Volatile
    private var generationId: Long = 0L

    @Volatile
    private var hasSurface = false

    @Volatile
    private var pendingLoadCommand: PendingLoad? = null

    @Volatile
    private var attachedSurface: Surface? = null

    @Volatile
    private var currentVideoWidth: Int = 0

    @Volatile
    private var currentVideoHeight: Int = 0

    @Volatile
    private var currentDurationMs: Long = 0L

    @Volatile
    private var currentPositionMs: Long = 0L

    @Volatile
    private var currentDemuxerCacheEndMs: Long = 0L

    @Volatile
    private var lastCacheBufferingPercent: Int = 100

    @Volatile
    private var currentHwdec: String? = null

    @Volatile
    private var currentVideoCodec: String? = null

    @Volatile
    private var currentAudioCodec: String? = null

    @Volatile
    private var currentFps: Float = 0f

    @Volatile
    private var currentAudioChannels: Int = 0

    @Volatile
    private var currentAudioSampleRate: Int = 0

    @Volatile
    private var currentSubtitleTracks: List<UnifiedTrackInfo> = emptyList()

    @Volatile
    private var currentAudioBoostPercent: Int = 0

    @Volatile
    private var isDucked: Boolean = false

    @Volatile
    private var isMuted: Boolean = false

    private data class PendingLoad(
        val generationId: Long,
        val uri: Uri,
        val startPositionMs: Long,
        val playWhenReady: Boolean,
        val speed: Float,
        val httpHeaders: Map<String, String>,
        val externalSubtitles: List<ExternalSubtitleSpec>,
        val decoderPreference: DecoderPreference,
    )

    fun initialize(
        generationId: Long,
        decoderPreference: DecoderPreference,
        subtitleSettings: SubtitleStyleSettings,
        controlsInsetActive: Boolean,
        subtitleDelayMs: Long,
    ): Boolean = synchronized(lock) {
        this.generationId = generationId
        isClosed = false
        if (mpv?.isInitialized == true) {
            applyDecoderPreferenceLocked(decoderPreference)
            applySubtitlePropertiesLocked(subtitleSettings, controlsInsetActive, subtitleDelayMs)
            return true
        }

        return try {
            val (configDir, cacheDir) = ensureMpvEnvironment(appContext)
            val instance = MPV(
                context = appContext,
                configDir = configDir.absolutePath,
                cacheDir = cacheDir.absolutePath,
            )
            instance.addObserver(this)
            instance.addLogObserver(this)

            // Video output & surface safety
            instance.setOptionString("vo", "null")
            instance.setOptionString("force-window", "no")
            instance.setOptionString("gpu-context", "android")
            instance.setOptionString("opengl-es", "yes")
            instance.setOptionString("hwdec-codecs", "all")

            // Hardware decode with seamless same-core software fallback
            applyDecoderPreferenceOn(instance, decoderPreference)

            // Audio output (Android OpenSL ES / AudioTrack safe path, stereo downmix safe for AC-3/DTS/TrueHD)
            instance.setOptionString("ao", "audiotrack,opensles")
            instance.setOptionString("audio-fallback-to-null", "yes")
            instance.setOptionString("volume-max", "150")
            instance.setOptionString("audio-pitch-correction", "yes")

            // MKV / general container stability & accurate seeking
            instance.setOptionString("demuxer-mkv-subtitle-preroll", "yes")
            instance.setOptionString("demuxer-mkv-probe-video-duration", "yes")
            instance.setOptionString("hr-seek", "yes")
            instance.setOptionString("hr-seek-framedrop", "yes")
            instance.setOptionString("keep-open", "no")
            instance.setOptionString("idle", "yes")
            instance.setOptionString("save-position-on-quit", "no")

            // HDR tone-mapping fallback where supported
            instance.setOptionString("tone-mapping", "auto")
            instance.setOptionString("target-colorspace-hint", "no")

            // Network caching & TLS certificate bundle
            instance.setOptionString("cache", "yes")
            instance.setOptionString("demuxer-max-bytes", "64MiB")
            instance.setOptionString("demuxer-max-back-bytes", "32MiB")
            val caFile = File(configDir, "cacert.pem")
            if (caFile.exists()) {
                instance.setOptionString("tls-verify", "yes")
                instance.setOptionString("tls-ca-file", caFile.absolutePath)
            }

            // Subtitle shaping (HarfBuzz complex shaper for Bengali conjuncts!) & fontconfig
            instance.setOptionString("sub-auto", "no")
            instance.setOptionString("sub-font-provider", "fontconfig")
            instance.setOptionString("sub-ass", "yes")
            instance.setOptionString("sub-ass-shaper", "complex")
            instance.setOptionString("embeddedfonts", "yes")
            instance.setOptionString("osd-level", "0")
            instance.setOptionString("sub-visibility", "yes")

            // Apply initial subtitle customization
            val subProps = CinetraSubtitleMapper.buildMpvProperties(
                settings = subtitleSettings,
                controlsInsetActive = controlsInsetActive,
                subtitleDelayMs = subtitleDelayMs,
                activeTrackCodec = null,
            )
            for ((k, v) in subProps) {
                instance.setOptionString(k, v)
            }

            // Observe critical playback & track properties
            instance.observeProperty("time-pos", MPV.mpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("duration", MPV.mpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("demuxer-cache-time", MPV.mpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("pause", MPV.mpvFormat.MPV_FORMAT_FLAG)
            instance.observeProperty("paused-for-cache", MPV.mpvFormat.MPV_FORMAT_FLAG)
            instance.observeProperty("cache-buffering-state", MPV.mpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("track-list", MPV.mpvFormat.MPV_FORMAT_NODE)
            instance.observeProperty("width", MPV.mpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("height", MPV.mpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("video-codec", MPV.mpvFormat.MPV_FORMAT_STRING)
            instance.observeProperty("audio-codec-name", MPV.mpvFormat.MPV_FORMAT_STRING)
            instance.observeProperty("estimated-vf-fps", MPV.mpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("hwdec-current", MPV.mpvFormat.MPV_FORMAT_STRING)
            instance.observeProperty("audio-params/channel-count", MPV.mpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("audio-params/samplerate", MPV.mpvFormat.MPV_FORMAT_INT64)

            mpv = instance

            // If surface was attached before initialize completed, bind it now
            val surface = attachedSurface
            if (surface != null && surface.isValid) {
                instance.attachSurface(surface)
                instance.setOptionString("force-window", "yes")
                instance.setPropertyString("vo", "gpu")
                hasSurface = true
            }

            Log.i(TAG, "libmpv initialized (gen=$generationId)")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize libmpv", t)
            false
        }
    }

    fun attachSurface(surface: Surface, width: Int, height: Int): Unit = synchronized(lock) {
        if (isClosed) return
        attachedSurface = surface
        val instance = mpv ?: return
        if (!instance.isInitialized || !surface.isValid) return
        runCatching {
            instance.attachSurface(surface)
            instance.setOptionString("force-window", "yes")
            if (width > 0 && height > 0) {
                instance.setPropertyString("android-surface-size", "${width}x${height}")
            }
            instance.setPropertyString("vo", "gpu")
            hasSurface = true
            Log.d(TAG, "Surface attached (${width}x${height}, gen=$generationId)")
            val pending = pendingLoadCommand
            if (pending != null && pending.generationId == generationId) {
                pendingLoadCommand = null
                executeLoadLocked(instance, pending)
            }
        }.onFailure { err ->
            Log.e(TAG, "attachSurface failed", err)
        }
        Unit
    }

    fun surfaceChanged(width: Int, height: Int): Unit = synchronized(lock) {
        if (isClosed || width <= 0 || height <= 0) return
        val instance = mpv ?: return
        if (!instance.isInitialized || !hasSurface) return
        runCatching {
            instance.setPropertyString("android-surface-size", "${width}x${height}")
        }
        Unit
    }

    fun detachSurface(): Unit = synchronized(lock) {
        attachedSurface = null
        hasSurface = false
        val instance = mpv ?: return
        if (!instance.isInitialized) return
        runCatching {
            instance.setPropertyString("vo", "null")
            instance.setPropertyString("force-window", "no")
            instance.detachSurface()
            Log.d(TAG, "Surface detached safely (gen=$generationId)")
        }.onFailure { err ->
            Log.w(TAG, "detachSurface error: ${err.message}")
        }
        Unit
    }

    fun load(
        generationId: Long,
        uri: Uri,
        startPositionMs: Long,
        playWhenReady: Boolean,
        speed: Float,
        httpHeaders: Map<String, String>,
        externalSubtitles: List<ExternalSubtitleSpec>,
        decoderPreference: DecoderPreference,
    ) = synchronized(lock) {
        if (isClosed) return
        this.generationId = generationId
        currentPositionMs = startPositionMs.coerceAtLeast(0L)
        currentDurationMs = 0L
        currentDemuxerCacheEndMs = 0L
        currentVideoWidth = 0
        currentVideoHeight = 0
        currentVideoCodec = null
        currentAudioCodec = null
        currentHwdec = null
        currentSubtitleTracks = emptyList()

        val req = PendingLoad(
            generationId = generationId,
            uri = uri,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            playWhenReady = playWhenReady,
            speed = speed.coerceIn(0.25f, 3.0f),
            httpHeaders = httpHeaders,
            externalSubtitles = externalSubtitles,
            decoderPreference = decoderPreference,
        )

        val instance = mpv
        if (instance == null || !instance.isInitialized) {
            pendingLoadCommand = req
            return
        }
        applyDecoderPreferenceOn(instance, decoderPreference)
        if (!hasSurface) {
            // Defer loadfile until surface is created so GPU VO attaches cleanly
            pendingLoadCommand = req
            return
        }
        pendingLoadCommand = null
        executeLoadLocked(instance, req)
    }

    private fun executeLoadLocked(instance: MPV, req: PendingLoad) {
        val targetPath = resolvePlayablePath(req.uri)
        if (targetPath.isNullOrBlank()) {
            sink.onEndFile(
                generationId = req.generationId,
                reason = END_FILE_REASON_ERROR,
                errorCode = -1,
                errorMessage = "Could not open media source.",
            )
            return
        }

        // Apply custom HTTP headers / Referer / User-Agent if provided for authorized direct media
        if (req.uri.scheme?.startsWith("http", ignoreCase = true) == true) {
            val headers = req.httpHeaders
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
            val referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value
            val otherHeaders = headers.entries
                .filter { !it.key.equals("User-Agent", true) && !it.key.equals("Referer", true) }
                .map { "${it.key}: ${it.value}" }
            runCatching {
                instance.setPropertyString("user-agent", ua.orEmpty())
                instance.setPropertyString("referrer", referer.orEmpty())
                if (otherHeaders.isNotEmpty()) {
                    instance.setPropertyString("http-header-fields", otherHeaders.joinToString(","))
                } else {
                    instance.setPropertyString("http-header-fields", "")
                }
            }
        }

        val options = buildList {
            if (req.startPositionMs > 0L) {
                add("start=${formatDurationSeconds(req.startPositionMs)}")
            }
            add("pause=${if (req.playWhenReady) "no" else "yes"}")
            add("speed=${String.format(Locale.US, "%.2f", req.speed)}")
        }.joinToString(",")

        val rc = runCatching {
            instance.command("loadfile", targetPath, "replace", "-1", options)
        }.getOrElse { err ->
            Log.e(TAG, "loadfile threw", err)
            -1
        }
        if (rc < 0) {
            val errStr = runCatching { instance.errorString(rc) }.getOrNull()
            sink.onEndFile(req.generationId, END_FILE_REASON_ERROR, rc, errStr)
            return
        }
        applyEffectiveVolumeLocked(instance)

        // Attach external subtitles bundled with the item
        req.externalSubtitles.forEach { spec ->
            addExternalSubtitleLocked(instance, spec, autoSelect = false)
        }
        Log.i(TAG, "loadfile issued (gen=${req.generationId}, startMs=${req.startPositionMs}, scheme=${req.uri.scheme})")
    }

    private fun resolvePlayablePath(uri: Uri): String? {
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        return when (scheme) {
            "http", "https" -> uri.toString()
            "file" -> uri.path
            "content" -> {
                var pfd: ParcelFileDescriptor? = null
                try {
                    pfd = appContext.contentResolver.openFileDescriptor(uri, "r") ?: return null
                    val realPath = Utils.findRealPath(pfd.fd)
                    if (!realPath.isNullOrBlank()) {
                        pfd.close()
                        pfd = null
                        realPath
                    } else {
                        val detachedFd = pfd.detachFd()
                        pfd = null
                        "fdclose://$detachedFd"
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "content:// openFileDescriptor failed: ${e.message}")
                    runCatching { pfd?.close() }
                    null
                }
            }
            else -> uri.toString().takeIf { it.isNotBlank() }
        }
    }

    fun play(): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching { instance.setPropertyBoolean("pause", false) }
        Unit
    }

    fun pause(): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching { instance.setPropertyBoolean("pause", true) }
        Unit
    }

    fun seekTo(positionMs: Long, exact: Boolean = true): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        val secs = formatDurationSeconds(positionMs)
        val mode = if (exact) "absolute+exact" else "absolute+keyframes"
        runCatching {
            instance.command("seek", secs, mode)
        }.onFailure { err ->
            Log.w(TAG, "seek failed: ${err.message}")
        }
        Unit
    }

    fun setSpeed(speed: Float): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching {
            instance.setPropertyDouble("speed", speed.coerceIn(0.25f, 3.0f).toDouble())
        }
        Unit
    }

    fun setHlsMaxBitrate(maxBitrateBps: Long?): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        val value = maxBitrateBps?.takeIf { it > 0L }?.toString() ?: "max"
        runCatching {
            instance.setOptionString("hls-bitrate", value)
        }
        Unit
    }

    fun setScaleMode(mode: VideoScaleMode): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching {
            when (mode) {
                VideoScaleMode.FIT -> {
                    instance.setPropertyDouble("panscan", 0.0)
                    instance.setPropertyString("keepaspect", "yes")
                    instance.setPropertyDouble("video-zoom", 0.0)
                }
                VideoScaleMode.ZOOM -> {
                    instance.setPropertyDouble("panscan", 1.0)
                    instance.setPropertyString("keepaspect", "yes")
                    instance.setPropertyDouble("video-zoom", 0.0)
                }
                VideoScaleMode.FILL -> {
                    instance.setPropertyDouble("panscan", 0.5)
                    instance.setPropertyString("keepaspect", "yes")
                    instance.setPropertyDouble("video-zoom", 0.15)
                }
                VideoScaleMode.STRETCH -> {
                    instance.setPropertyDouble("panscan", 0.0)
                    instance.setPropertyString("keepaspect", "no")
                    instance.setPropertyDouble("video-zoom", 0.0)
                }
            }
        }
        Unit
    }

    fun setMuted(muted: Boolean): Unit = synchronized(lock) {
        isMuted = muted
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching { instance.setPropertyBoolean("mute", muted) }
        Unit
    }

    fun setDucking(duck: Boolean): Unit = synchronized(lock) {
        isDucked = duck
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        applyEffectiveVolumeLocked(instance)
    }

    fun setSafeBoost(percent: Int): Unit = synchronized(lock) {
        currentAudioBoostPercent = percent.coerceIn(0, 50)
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        applyEffectiveVolumeLocked(instance)
    }

    private fun applyEffectiveVolumeLocked(instance: MPV) {
        val baseVol = (100 + currentAudioBoostPercent).coerceIn(100, 150)
        val effective = if (isDucked) (baseVol * 0.35f).roundToInt() else baseVol
        runCatching {
            instance.setPropertyInt("volume", effective)
            instance.setPropertyBoolean("mute", isMuted)
        }
    }

    fun setDecoderPreference(pref: DecoderPreference): Unit = synchronized(lock) {
        applyDecoderPreferenceLocked(pref)
    }

    private fun applyDecoderPreferenceLocked(pref: DecoderPreference) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        applyDecoderPreferenceOn(instance, pref)
    }

    private fun applyDecoderPreferenceOn(instance: MPV, pref: DecoderPreference) {
        val hwdec = when (pref) {
            DecoderPreference.AUTOMATIC -> "auto-safe"
            DecoderPreference.HARDWARE -> "mediacodec-copy,auto-safe"
            DecoderPreference.SOFTWARE -> "no"
        }
        runCatching { instance.setPropertyString("hwdec", hwdec) }
    }

    fun selectVideoTrack(trackId: Int): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching {
            instance.setPropertyString("vid", if (trackId <= 0) "auto" else trackId.toString())
        }
        Unit
    }

    fun selectAudioTrack(trackId: Int): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching {
            instance.setPropertyString("aid", if (trackId <= 0) "no" else trackId.toString())
        }
        Unit
    }

    fun selectSubtitleTrack(trackId: Int?): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching {
            if (trackId == null || trackId <= 0) {
                instance.setPropertyString("sid", "no")
            } else {
                instance.setPropertyString("sid", trackId.toString())
                instance.setPropertyBoolean("sub-visibility", true)
            }
        }
        Unit
    }

    fun addExternalSubtitle(spec: ExternalSubtitleSpec, autoSelect: Boolean = true): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        addExternalSubtitleLocked(instance, spec, autoSelect)
    }

    private fun addExternalSubtitleLocked(instance: MPV, spec: ExternalSubtitleSpec, autoSelect: Boolean) {
        val path = resolvePlayablePath(spec.uri) ?: return
        val mode = if (autoSelect) "select" else "auto"
        val rc = runCatching {
            instance.command("sub-add", path, mode, spec.label)
        }.getOrDefault(-1)
        if (rc < 0) {
            Log.w(TAG, "sub-add failed for ${spec.label} (rc=$rc)")
        }
    }

    fun setAudioDelayMs(delayMs: Long): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        runCatching {
            instance.setPropertyDouble("audio-delay", clamped / 1000.0)
        }
        Unit
    }

    fun applySubtitleStyle(
        settings: SubtitleStyleSettings,
        controlsInsetActive: Boolean,
        subtitleDelayMs: Long,
        activeTrackCodec: String? = null,
    ): Unit = synchronized(lock) {
        applySubtitlePropertiesLocked(settings, controlsInsetActive, subtitleDelayMs, activeTrackCodec)
    }

    private fun applySubtitlePropertiesLocked(
        settings: SubtitleStyleSettings,
        controlsInsetActive: Boolean,
        subtitleDelayMs: Long,
        activeTrackCodec: String? = null,
    ) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        val codec = activeTrackCodec ?: currentSubtitleTracks.firstOrNull { it.isSelected }?.codec
        val props = CinetraSubtitleMapper.buildMpvProperties(
            settings = settings,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = subtitleDelayMs,
            activeTrackCodec = codec,
        )
        for ((k, v) in props) {
            runCatching { instance.setPropertyString(k, v) }
        }
    }

    fun stop(): Unit = synchronized(lock) {
        val instance = mpv ?: return
        if (isClosed || !instance.isInitialized) return
        runCatching { instance.command("stop") }
        Unit
    }

    fun currentPositionMs(): Long = currentPositionMs
    fun durationMs(): Long = currentDurationMs
    fun demuxerCacheEndMs(): Long = currentDemuxerCacheEndMs

    fun release(): Unit = synchronized(lock) {
        if (isClosed) return
        isClosed = true
        pendingLoadCommand = null
        attachedSurface = null
        hasSurface = false
        val instance = mpv
        mpv = null
        if (instance != null) {
            runCatching {
                instance.removeObserver(this)
                instance.removeLogObserver(this)
                if (instance.isInitialized) {
                    instance.setPropertyString("vo", "null")
                    instance.setPropertyString("force-window", "no")
                    instance.detachSurface()
                }
                instance.close()
            }.onFailure { err ->
                Log.w(TAG, "Error during libmpv close: ${err.message}")
            }
        }
        Log.i(TAG, "libmpv released (gen=$generationId)")
        Unit
    }

    // --- MPV.EventObserver callbacks (dispatched from native event thread) ---

    override fun eventProperty(property: String) = Unit

    override fun eventProperty(property: String, value: Long) {
        if (isClosed) return
        val gen = generationId
        when (property) {
            "width" -> {
                currentVideoWidth = value.toInt().coerceAtLeast(0)
                sink.onVideoParamsChanged(gen, currentVideoWidth, currentVideoHeight, currentVideoCodec, currentFps, currentHwdec)
            }
            "height" -> {
                currentVideoHeight = value.toInt().coerceAtLeast(0)
                sink.onVideoParamsChanged(gen, currentVideoWidth, currentVideoHeight, currentVideoCodec, currentFps, currentHwdec)
            }
            "cache-buffering-state" -> {
                lastCacheBufferingPercent = value.toInt().coerceIn(0, 100)
            }
            "audio-params/channel-count" -> {
                currentAudioChannels = value.toInt().coerceAtLeast(0)
                sink.onAudioParamsChanged(gen, currentAudioCodec, currentAudioChannels, currentAudioSampleRate)
            }
            "audio-params/samplerate" -> {
                currentAudioSampleRate = value.toInt().coerceAtLeast(0)
                sink.onAudioParamsChanged(gen, currentAudioCodec, currentAudioChannels, currentAudioSampleRate)
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        if (isClosed) return
        val gen = generationId
        when (property) {
            "pause" -> sink.onPauseChanged(gen, value)
            "paused-for-cache" -> sink.onBufferingChanged(gen, value, lastCacheBufferingPercent)
        }
    }

    override fun eventProperty(property: String, value: String) {
        if (isClosed) return
        val gen = generationId
        when (property) {
            "video-codec" -> {
                currentVideoCodec = value.takeIf { it.isNotBlank() }
                sink.onVideoParamsChanged(gen, currentVideoWidth, currentVideoHeight, currentVideoCodec, currentFps, currentHwdec)
            }
            "hwdec-current" -> {
                currentHwdec = value.takeIf { it.isNotBlank() }
                sink.onVideoParamsChanged(gen, currentVideoWidth, currentVideoHeight, currentVideoCodec, currentFps, currentHwdec)
            }
            "audio-codec-name" -> {
                currentAudioCodec = value.takeIf { it.isNotBlank() }
                sink.onAudioParamsChanged(gen, currentAudioCodec, currentAudioChannels, currentAudioSampleRate)
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        if (isClosed) return
        val gen = generationId
        when (property) {
            "time-pos" -> {
                currentPositionMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                sink.onPositionChanged(gen, currentPositionMs, currentDurationMs, currentDemuxerCacheEndMs)
            }
            "duration" -> {
                currentDurationMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                sink.onPositionChanged(gen, currentPositionMs, currentDurationMs, currentDemuxerCacheEndMs)
            }
            "demuxer-cache-time" -> {
                currentDemuxerCacheEndMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                sink.onPositionChanged(gen, currentPositionMs, currentDurationMs, currentDemuxerCacheEndMs)
            }
            "estimated-vf-fps" -> {
                currentFps = value.toFloat().coerceAtLeast(0f)
                sink.onVideoParamsChanged(gen, currentVideoWidth, currentVideoHeight, currentVideoCodec, currentFps, currentHwdec)
            }
        }
    }

    override fun eventProperty(property: String, value: MPVNode) {
        if (isClosed || property != "track-list") return
        val gen = generationId
        val (videos, audios, subs) = parseTrackList(value)
        currentSubtitleTracks = subs
        sink.onTracksChanged(gen, videos, audios, subs)
    }

    override fun event(eventId: Int, data: MPVNode) {
        if (isClosed) return
        val gen = generationId
        when (eventId) {
            MPV.mpvEvent.MPV_EVENT_FILE_LOADED -> {
                val dur = synchronized(lock) {
                    (mpv?.getPropertyDouble("duration")?.times(1000.0))?.toLong()?.coerceAtLeast(0L)
                } ?: currentDurationMs
                currentDurationMs = dur
                Log.i(TAG, "FILE_LOADED (gen=$gen, durMs=$dur)")
                sink.onFileLoaded(gen, dur)
            }
            MPV.mpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                sink.onPlaybackRestart(gen)
            }
            MPV.mpvEvent.MPV_EVENT_END_FILE -> {
                val reasonInt = runCatching { data["reason"]?.asInt()?.toInt() }.getOrNull() ?: END_FILE_REASON_STOP
                val errInt = runCatching { data["error"]?.asInt()?.toInt() }.getOrNull() ?: 0
                val errStr = if (errInt < 0) {
                    synchronized(lock) { runCatching { mpv?.errorString(errInt) }.getOrNull() }
                } else null
                Log.i(TAG, "END_FILE (gen=$gen, reason=$reasonInt, err=$errInt)")
                sink.onEndFile(gen, reasonInt, errInt, errStr)
            }
            MPV.mpvEvent.MPV_EVENT_SHUTDOWN -> {
                Log.w(TAG, "MPV_EVENT_SHUTDOWN (gen=$gen)")
            }
        }
    }

    override fun logMessage(prefix: String, level: Int, text: String) {
        if (isClosed) return
        if (level <= MPV.mpvLogLevel.MPV_LOG_LEVEL_WARN) {
            val trimmed = text.trim()
            if (trimmed.isNotEmpty()) {
                Log.println(
                    if (level <= MPV.mpvLogLevel.MPV_LOG_LEVEL_ERROR) Log.ERROR else Log.WARN,
                    TAG,
                    "[$prefix] $trimmed",
                )
                sink.onLogWarningOrError(generationId, level, prefix, trimmed)
            }
        }
    }

    private fun parseTrackList(node: MPVNode): Triple<List<UnifiedTrackInfo>, List<UnifiedTrackInfo>, List<UnifiedTrackInfo>> {
        val items = runCatching { node.asArray() }.getOrNull() ?: return Triple(emptyList(), emptyList(), emptyList())
        val videos = mutableListOf<UnifiedTrackInfo>()
        val audios = mutableListOf<UnifiedTrackInfo>()
        val subs = mutableListOf<UnifiedTrackInfo>()

        for (entry in items) {
            val type = runCatching { entry["type"]?.asString() }.getOrNull().orEmpty()
            val id = runCatching { entry["id"]?.asInt()?.toInt() }.getOrNull() ?: continue
            val selected = runCatching { entry["selected"]?.asBoolean() }.getOrNull() == true
            val title = runCatching { entry["title"]?.asString() }.getOrNull()?.takeIf { it.isNotBlank() }
            val lang = runCatching { entry["lang"]?.asString() }.getOrNull()?.takeIf { it.isNotBlank() }
            val codec = runCatching { entry["codec"]?.asString() }.getOrNull()?.takeIf { it.isNotBlank() }
            val isExternal = runCatching { entry["external"]?.asBoolean() }.getOrNull() == true
            val isAlbumArt = runCatching { entry["albumart"]?.asBoolean() }.getOrNull() == true
            val isImage = runCatching { entry["image"]?.asBoolean() }.getOrNull() == true
            val externalFileName = runCatching { entry["external-filename"]?.asString() }.getOrNull()?.takeIf { it.isNotBlank() }
            val bitrateBps = runCatching { entry["demux-bitrate"]?.asInt()?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            val fps = runCatching { entry["demux-fps"]?.asDouble()?.toFloat() }.getOrNull() ?: 0f
            val w = runCatching { entry["demux-w"]?.asInt()?.toInt() }.getOrNull() ?: 0
            val h = runCatching { entry["demux-h"]?.asInt()?.toInt() }.getOrNull() ?: 0
            val ch = runCatching { entry["demux-channel-count"]?.asInt()?.toInt() }.getOrNull() ?: 0

            if (type == "video" && CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                    codec = codec,
                    title = title,
                    external = isExternal,
                    albumArt = isAlbumArt,
                    image = isImage,
                    externalFileName = externalFileName,
                    fps = fps,
                )
            ) {
                continue
            }

            val label = buildTrackLabel(
                type = type,
                id = id,
                title = title,
                lang = lang,
                codec = codec,
                width = w,
                height = h,
                channels = ch,
                isExternal = isExternal,
            )

            val track = UnifiedTrackInfo(
                id = "$type:$id",
                index = id,
                label = label,
                language = lang,
                codec = codec,
                isSelected = selected,
                isExternal = isExternal,
                width = w,
                height = h,
                channelCount = ch,
                bitrateBps = bitrateBps,
                isAlbumArt = isAlbumArt,
                isImageTrack = isImage,
                externalFileName = externalFileName,
                rawTitle = title,
            )
            when (type) {
                "video" -> videos += track
                "audio" -> audios += track
                "sub" -> subs += track
            }
        }
        return Triple(videos, audios, subs)
    }

    private fun buildTrackLabel(
        type: String,
        id: Int,
        title: String?,
        lang: String?,
        codec: String?,
        width: Int,
        height: Int,
        channels: Int,
        isExternal: Boolean,
    ): String {
        if (!title.isNullOrBlank()) return title
        val langName = lang?.let {
            runCatching { Locale(it).getDisplayLanguage(Locale.ENGLISH) }.getOrNull()
                ?.takeIf { n -> n.isNotBlank() && !n.equals(it, true) } ?: it.uppercase(Locale.US)
        }
        return when (type) {
            "video" -> listOfNotNull(
                if (width > 0 && height > 0) "${height}p" else "Video $id",
                codec?.uppercase(Locale.US),
            ).joinToString(" • ")
            "audio" -> listOfNotNull(
                langName ?: "Track $id",
                if (channels > 0) "${channels}ch" else null,
                codec?.uppercase(Locale.US),
            ).joinToString(" • ")
            "sub" -> listOfNotNull(
                langName ?: if (isExternal) "External $id" else "Subtitle $id",
                codec?.uppercase(Locale.US),
            ).joinToString(" • ")
            else -> "Track $id"
        }
    }
}
