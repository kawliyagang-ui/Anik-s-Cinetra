package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import java.io.File

/**
 * Low-latency SoundPool player for the Cinetra two-note soft chime tap sound.
 * Respects both the persisted "Tap sound" setting (default ON) and device ringer mode
 * (silent when device is in vibrate or silent mode).
 */
class TapSoundManager(
    context: Context,
    initialEnabled: Boolean = TapSoundPolicy.DEFAULT_ENABLED,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val gestureClassifier = TapGestureClassifier(
        touchSlopPx = ViewConfiguration.get(appContext).scaledTouchSlop.toFloat(),
        longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong(),
    )

    @Volatile
    private var enabled: Boolean = initialEnabled

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var soundId: Int = 0

    @Volatile
    private var lastPlayElapsedMs: Long = 0L

    private var soundPool: SoundPool? = null

    init {
        runCatching {
            val wavFile = File(appContext.cacheDir, CHIME_FILE_NAME)
            val expectedBytes = TapChimeSynthesizer.generateWavBytes()
            if (!wavFile.exists() || wavFile.length() != expectedBytes.size.toLong()) {
                wavFile.writeBytes(expectedBytes)
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0 && sampleId == soundId) {
                    loaded = true
                }
            }
            soundId = pool.load(wavFile.absolutePath, 1)
            soundPool = pool
        }
    }

    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun onDispatchTouchEvent(event: MotionEvent?) {
        if (event == null) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> gestureClassifier.onDown(event.x, event.y, event.eventTime)
            MotionEvent.ACTION_POINTER_DOWN -> gestureClassifier.onPointerDown()
            MotionEvent.ACTION_MOVE -> gestureClassifier.onMove(event.x, event.y)
            MotionEvent.ACTION_CANCEL -> gestureClassifier.onCancel()
            MotionEvent.ACTION_UP -> {
                val isTap = gestureClassifier.onUp(event.x, event.y, event.eventTime)
                if (isTap) {
                    playIfAllowed()
                }
            }
        }
    }

    private fun playIfAllowed() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val ringerNormal = runCatching {
            audioManager?.ringerMode == AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
        val shouldPlay = TapSoundPolicy.shouldPlay(
            isTapGesture = true,
            enabled = enabled,
            isRingerNormal = ringerNormal,
            elapsedSinceLastPlayMs = nowElapsed - lastPlayElapsedMs,
        )
        if (!shouldPlay || !loaded || soundId == 0) return
        lastPlayElapsedMs = nowElapsed
        runCatching {
            soundPool?.play(soundId, PLAY_VOLUME, PLAY_VOLUME, 1, 0, 1.0f)
        }
    }

    fun release() {
        loaded = false
        soundId = 0
        runCatching { soundPool?.release() }
        soundPool = null
    }

    private companion object {
        const val CHIME_FILE_NAME = "cinetra_tap_chime_v1.wav"
        const val PLAY_VOLUME = 0.28f
    }
}
