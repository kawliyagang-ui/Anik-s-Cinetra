package com.example.player

import java.util.Locale
import kotlin.math.roundToInt

enum class SubtitleFontFamily(val label: String, val mpvFontName: String) {
    DEFAULT("Default", "Noto Sans"),
    SANS("Sans", "Roboto"),
    SERIF("Serif", "Noto Serif"),
    MONOSPACE("Mono", "Droid Sans Mono"),
    BENGALI("বাংলা (Bengali)", "Noto Sans Bengali"),
}

enum class SubtitleVerticalPlacement(val label: String, val mpvAlignY: String) {
    TOP("Top", "top"),
    CENTER("Center", "center"),
    BOTTOM("Bottom", "bottom"),
}

enum class SubtitleHorizontalAlign(val label: String, val mpvAlignX: String) {
    LEFT("Left", "left"),
    CENTER("Center", "center"),
    RIGHT("Right", "right"),
}

/**
 * Persisted global subtitle appearance & sync configuration for Cinetra Player.
 * Per-file subtitle delay is stored separately by progress key so syncing one movie
 * does not shift delays for unrelated files.
 */
data class SubtitleStyleSettings(
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val bold: Boolean = false,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.DEFAULT,
    val textColorArgb: Long = DEFAULT_TEXT_COLOR_ARGB,
    val textOpacity: Float = 1.0f,
    val backgroundEnabled: Boolean = true,
    val backgroundColorArgb: Long = DEFAULT_BG_COLOR_ARGB,
    val backgroundOpacity: Float = DEFAULT_BG_OPACITY,
    val outlineThickness: Float = DEFAULT_OUTLINE_THICKNESS,
    val shadowEnabled: Boolean = true,
    val shadowStrength: Float = DEFAULT_SHADOW_STRENGTH,
    val verticalPlacement: SubtitleVerticalPlacement = SubtitleVerticalPlacement.BOTTOM,
    val bottomOffsetFraction: Float = DEFAULT_BOTTOM_OFFSET_FRACTION,
    val horizontalAlignment: SubtitleHorizontalAlign = SubtitleHorizontalAlign.CENTER,
    val assRespectOriginalStyle: Boolean = true,
) {
    companion object {
        const val MIN_FONT_SIZE_SP = 12f
        const val MAX_FONT_SIZE_SP = 36f
        const val DEFAULT_FONT_SIZE_SP = 18f

        const val DEFAULT_TEXT_COLOR_ARGB = 0xFFFFFFFFL
        const val DEFAULT_BG_COLOR_ARGB = 0xFF000000L
        const val DEFAULT_BG_OPACITY = 0.55f

        const val MIN_OUTLINE_THICKNESS = 0f
        const val MAX_OUTLINE_THICKNESS = 6f
        const val DEFAULT_OUTLINE_THICKNESS = 2.0f

        const val MIN_SHADOW_STRENGTH = 0f
        const val MAX_SHADOW_STRENGTH = 5f
        const val DEFAULT_SHADOW_STRENGTH = 1.5f

        const val MIN_BOTTOM_OFFSET = 0.02f
        const val MAX_BOTTOM_OFFSET = 0.32f
        const val DEFAULT_BOTTOM_OFFSET_FRACTION = 0.08f

        const val MIN_DELAY_MS = -15_000L
        const val MAX_DELAY_MS = 15_000L
        const val DELAY_STEP_FINE_MS = 100L
        const val DELAY_STEP_COARSE_MS = 500L

        const val PREVIEW_SAMPLE_TEXT = "Cinetra Subtitle Preview\nসাবটাইটেল প্রিভিউ — বাংলা যুক্তাক্ষর পরীক্ষা"

        val TEXT_COLOR_PRESETS: List<Pair<String, Long>> = listOf(
            "White" to 0xFFFFFFFFL,
            "Yellow" to 0xFFFFD54FL,
            "Cyan" to 0xFF4DD0E1L,
            "Green" to 0xFF81C784L,
            "Red" to 0xFFFF5252L,
            "Orange" to 0xFFFFB74DL,
        )

        val BG_COLOR_PRESETS: List<Pair<String, Long>> = listOf(
            "Black" to 0xFF000000L,
            "Charcoal" to 0xFF1A1A22L,
            "Navy" to 0xFF0D1B2AL,
            "Crimson" to 0xFF2B0B10L,
        )

        val DEFAULT = SubtitleStyleSettings()
    }

    fun sanitized(): SubtitleStyleSettings = copy(
        fontSizeSp = fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        textOpacity = textOpacity.coerceIn(0.25f, 1.0f),
        backgroundOpacity = backgroundOpacity.coerceIn(0.0f, 1.0f),
        outlineThickness = outlineThickness.coerceIn(MIN_OUTLINE_THICKNESS, MAX_OUTLINE_THICKNESS),
        shadowStrength = shadowStrength.coerceIn(MIN_SHADOW_STRENGTH, MAX_SHADOW_STRENGTH),
        bottomOffsetFraction = bottomOffsetFraction.coerceIn(MIN_BOTTOM_OFFSET, MAX_BOTTOM_OFFSET),
    )
}

/**
 * Pure mapper translating [SubtitleStyleSettings] + playback controls state into
 * exact `libmpv` subtitle properties (`sub-*`).
 */
object CinetraSubtitleMapper {

    /**
     * Converts UI font size (12..36 sp) to libmpv `sub-font-size` (34..92 on a 720p reference height).
     */
    fun toMpvFontSize(fontSizeSp: Float): Int {
        val clamped = fontSizeSp.coerceIn(SubtitleStyleSettings.MIN_FONT_SIZE_SP, SubtitleStyleSettings.MAX_FONT_SIZE_SP)
        val normalized = (clamped - SubtitleStyleSettings.MIN_FONT_SIZE_SP) /
            (SubtitleStyleSettings.MAX_FONT_SIZE_SP - SubtitleStyleSettings.MIN_FONT_SIZE_SP)
        return (34f + normalized * 58f).roundToInt().coerceIn(34, 92)
    }

    /**
     * Formats an Android RGB color (ignoring alpha bits) + opacity (0..1) into mpv `#AARRGGBB`.
     */
    fun toMpvHexColor(rgbOrArgb: Long, opacity: Float = 1.0f): String {
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val rgb = (rgbOrArgb and 0x00FFFFFFL).toInt()
        return String.format(Locale.US, "#%02X%06X", alpha, rgb)
    }

    /**
     * Computes bottom margin in mpv's 720p-normalized coordinates, adding clearance when
     * bottom HUD controls are visible so subtitles stay safely above the timeline.
     */
    fun toMpvMarginY(
        bottomOffsetFraction: Float,
        verticalPlacement: SubtitleVerticalPlacement,
        controlsInsetActive: Boolean,
    ): Int {
        val baseFraction = bottomOffsetFraction.coerceIn(
            SubtitleStyleSettings.MIN_BOTTOM_OFFSET,
            SubtitleStyleSettings.MAX_BOTTOM_OFFSET,
        )
        val basePx = (baseFraction * 720f).roundToInt()
        return when (verticalPlacement) {
            SubtitleVerticalPlacement.BOTTOM -> {
                val hudClearancePx = if (controlsInsetActive) 132 else 0
                (basePx + hudClearancePx).coerceIn(14, 340)
            }
            SubtitleVerticalPlacement.TOP -> basePx.coerceIn(14, 180)
            SubtitleVerticalPlacement.CENTER -> 0
        }
    }

    /**
     * Computes the `sub-ass-override` mode:
     * - When respecting original ASS/SSA styling -> `"no"` (keep embedded fonts, colors, positioning).
     * - When overriding ASS/SSA styling -> `"force"` (apply user custom style to ASS/SSA tracks too).
     */
    fun toAssOverrideMode(respectOriginalStyle: Boolean): String =
        if (respectOriginalStyle) "no" else "force"

    /**
     * Detects bitmap/image subtitle codecs (PGS, VobSub, DVB-Sub) where text style options
     * (font, color, background, outline, shadow) cannot be applied by any renderer.
     */
    fun isImageSubtitleCodec(codecOrLabel: String?): Boolean {
        val s = codecOrLabel.orEmpty().lowercase(Locale.US)
        return s.contains("pgs") ||
            s.contains("hdmv") ||
            s.contains("vobsub") ||
            s.contains("dvd_subtitle") ||
            s.contains("dvdsub") ||
            s.contains("dvbsub") ||
            s.contains("dvb_subtitle") ||
            s.contains("xsub") ||
            s.endsWith(".sup") ||
            s.endsWith(".idx") ||
            s.endsWith(".sub")
    }

    /**
     * Detects ASS/SSA styled subtitle codecs.
     */
    fun isAssSubtitleCodec(codecOrLabel: String?): Boolean {
        val s = codecOrLabel.orEmpty().lowercase(Locale.US)
        return s.contains("ass") || s.contains("ssa") || s.endsWith(".ass") || s.endsWith(".ssa")
    }

    /**
     * Builds the ordered map of `libmpv` properties representing [settings] at the current moment.
     */
    fun buildMpvProperties(
        settings: SubtitleStyleSettings,
        controlsInsetActive: Boolean,
        subtitleDelayMs: Long,
        activeTrackCodec: String? = null,
    ): Map<String, String> {
        val clean = settings.sanitized()
        val isImage = isImageSubtitleCodec(activeTrackCodec)
        val isAss = isAssSubtitleCodec(activeTrackCodec)

        val textHex = toMpvHexColor(clean.textColorArgb, clean.textOpacity)
        val bgEnabled = clean.backgroundEnabled && clean.backgroundOpacity > 0.01f
        val bgHex = if (bgEnabled) {
            toMpvHexColor(clean.backgroundColorArgb, clean.backgroundOpacity)
        } else {
            "#00000000"
        }
        val shadowOffset = if (clean.shadowEnabled && clean.shadowStrength > 0.05f) {
            clean.shadowStrength
        } else {
            0f
        }
        val shadowHex = if (shadowOffset > 0f) {
            toMpvHexColor(0x000000L, (0.55f + (clean.shadowStrength / 10f)).coerceIn(0.35f, 0.92f))
        } else {
            "#00000000"
        }

        val props = LinkedHashMap<String, String>(16)
        // Always honour sync delay and vertical placement/position where supported (even for bitmap subs).
        props["sub-delay"] = formatDelaySeconds(subtitleDelayMs)
        props["sub-margin-y"] = toMpvMarginY(
            bottomOffsetFraction = clean.bottomOffsetFraction,
            verticalPlacement = clean.verticalPlacement,
            controlsInsetActive = controlsInsetActive,
        ).toString()

        // For image subtitles (PGS/VobSub), sub-pos gives vertical nudge when possible; text styling is ignored by libmpv.
        if (isImage) {
            val posPercent = when (clean.verticalPlacement) {
                SubtitleVerticalPlacement.TOP -> (clean.bottomOffsetFraction * 100f).roundToInt().coerceIn(5, 35)
                SubtitleVerticalPlacement.CENTER -> 50
                SubtitleVerticalPlacement.BOTTOM -> {
                    val clearance = if (controlsInsetActive) 16 else 0
                    (100 - (clean.bottomOffsetFraction * 100f).roundToInt() - clearance).coerceIn(50, 98)
                }
            }
            props["sub-pos"] = posPercent.toString()
            return props
        }

        // ASS/SSA override toggle
        props["sub-ass-override"] = toAssOverrideMode(clean.assRespectOriginalStyle)
        props["sub-ass-force-margins"] = if (clean.assRespectOriginalStyle) "no" else "yes"

        val applyTextStyling = !isAss || !clean.assRespectOriginalStyle
        if (applyTextStyling) {
            props["sub-font"] = clean.fontFamily.mpvFontName
            props["sub-font-size"] = toMpvFontSize(clean.fontSizeSp).toString()
            props["sub-bold"] = if (clean.bold) "yes" else "no"
            props["sub-color"] = textHex
            props["sub-back-color"] = bgHex
            props["sub-border-style"] = if (bgEnabled) "opaque-box" else "outline-and-shadow"
            props["sub-border-size"] = String.format(Locale.US, "%.2f", clean.outlineThickness)
            props["sub-border-color"] = toMpvHexColor(0x000000L, clean.textOpacity.coerceIn(0.4f, 1f))
            props["sub-shadow-offset"] = String.format(Locale.US, "%.2f", shadowOffset)
            props["sub-shadow-color"] = shadowHex
            props["sub-align-y"] = clean.verticalPlacement.mpvAlignY
            props["sub-align-x"] = clean.horizontalAlignment.mpvAlignX
            props["sub-pos"] = when (clean.verticalPlacement) {
                SubtitleVerticalPlacement.TOP -> 0
                SubtitleVerticalPlacement.CENTER -> 50
                SubtitleVerticalPlacement.BOTTOM -> 100
            }.toString()
        }

        return props
    }

    fun clampDelayMs(delayMs: Long): Long =
        delayMs.coerceIn(SubtitleStyleSettings.MIN_DELAY_MS, SubtitleStyleSettings.MAX_DELAY_MS)

    fun adjustDelayMs(currentMs: Long, deltaMs: Long): Long =
        clampDelayMs(currentMs + deltaMs)

    fun formatDelaySeconds(delayMs: Long): String {
        val clamped = clampDelayMs(delayMs)
        return String.format(Locale.US, "%.3f", clamped / 1000.0)
    }

    fun formatDelayDisplay(delayMs: Long): String {
        val clamped = clampDelayMs(delayMs)
        val sign = if (clamped > 0L) "+" else ""
        return if (clamped == 0L) {
            "0 ms"
        } else if (clamped % 1000L == 0L) {
            "${sign}${clamped / 1000L}.0 s"
        } else {
            "${sign}$clamped ms"
        }
    }
}

/**
 * Pure, bounded LRU store for per-file subtitle sync delay (ms).
 */
object PerFileSubtitleDelayPolicy {
    const val MAX_ENTRIES = 200

    fun record(
        current: Map<String, Long>,
        fileKey: String,
        delayMs: Long,
        maxEntries: Int = MAX_ENTRIES,
    ): Map<String, Long> {
        if (fileKey.isBlank()) return current
        val clamped = CinetraSubtitleMapper.clampDelayMs(delayMs)
        val next = LinkedHashMap<String, Long>(current.size + 1)
        for ((k, v) in current) {
            if (k != fileKey) next[k] = v
        }
        if (clamped != 0L) {
            next[fileKey] = clamped
        }
        while (next.size > maxEntries.coerceAtLeast(1)) {
            val eldest = next.keys.firstOrNull() ?: break
            next.remove(eldest)
        }
        return next
    }

    fun lookup(current: Map<String, Long>, fileKey: String): Long =
        if (fileKey.isBlank()) 0L else CinetraSubtitleMapper.clampDelayMs(current[fileKey] ?: 0L)

    fun encode(map: Map<String, Long>): String {
        if (map.isEmpty()) return "{}"
        val sb = StringBuilder("{")
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(',')
            first = false
            sb.append('"').append(escapeJson(k)).append("\":").append(v)
        }
        sb.append('}')
        return sb.toString()
    }

    fun decode(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        val body = trimmed.substring(1, trimmed.length - 1).trim()
        if (body.isEmpty()) return emptyMap()
        return try {
            val out = LinkedHashMap<String, Long>()
            var idx = 0
            while (idx < body.length) {
                while (idx < body.length && (body[idx].isWhitespace() || body[idx] == ',')) idx++
                if (idx >= body.length) break
                val (key, afterKey) = parseJsonString(body, idx) ?: return emptyMap()
                idx = afterKey
                while (idx < body.length && body[idx].isWhitespace()) idx++
                if (idx >= body.length || body[idx] != ':') return emptyMap()
                idx++
                while (idx < body.length && body[idx].isWhitespace()) idx++
                val startNum = idx
                while (idx < body.length && (body[idx].isDigit() || body[idx] == '-')) idx++
                val num = body.substring(startNum, idx).toLongOrNull() ?: return emptyMap()
                out[key] = CinetraSubtitleMapper.clampDelayMs(num)
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun parseJsonString(src: String, start: Int): Pair<String, Int>? {
        if (start >= src.length || src[start] != '"') return null
        val sb = StringBuilder()
        var i = start + 1
        while (i < src.length) {
            val ch = src[i]
            when (ch) {
                '\\' -> {
                    if (i + 1 >= src.length) return null
                    when (val esc = src[i + 1]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        else -> sb.append(esc)
                    }
                    i += 2
                }
                '"' -> return sb.toString() to (i + 1)
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return null
    }
}
