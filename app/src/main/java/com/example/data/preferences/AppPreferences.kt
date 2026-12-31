package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppPreferences {
    private const val PREFS_NAME = "mix_video_preferences"

    private const val KEY_EQUALIZER_PRESET = "pref_equalizer_preset"
    private const val KEY_LANGUAGE = "pref_language"
    private const val KEY_THEME = "pref_theme"
    private const val KEY_SEEK_DURATION = "pref_seek_duration"
    private const val KEY_BACKGROUND_AUDIO = "pref_background_audio"
    private const val KEY_SUBTITLES_ENABLED = "pref_subtitles_enabled"
    private const val KEY_SUBTITLE_FONT_SIZE_SP = "pref_subtitle_font_size_sp"
    private const val KEY_SUBTITLE_COLOR_HEX = "pref_subtitle_color_hex"
    private const val KEY_SUBTITLE_BOTTOM_OFFSET_PCT = "pref_subtitle_bottom_offset_pct"

    // Legacy Winter preference keys cleaned up automatically during migration
    private const val LEGACY_KEY_PREV_NON_WINTER_THEME = "pref_prev_non_winter_theme"
    private const val LEGACY_KEY_WINTER_AMBIENT_SOUND = "pref_winter_ambient_sound"
    private const val LEGACY_KEY_WINTER_AMBIENT_VOLUME = "pref_winter_ambient_volume"
    private const val LEGACY_KEY_WINTER_AMBIENT_PRESET = "pref_winter_ambient_preset"
    private const val LEGACY_KEY_WINTER_PLAYLIST_URIS = "pref_winter_playlist_uris"

    const val THEME_SYSTEM_DEFAULT = "System Default"
    const val THEME_WHITE_BLUE = "Premium White & Blue"
    const val THEME_PURE_DARK = "Pure Dark (AMOLED Black)"
    const val THEME_MIDNIGHT_NAVY = "Deep Midnight Navy"

    const val DEFAULT_EQUALIZER = "Flat / Neutral"
    const val DEFAULT_LANGUAGE = "English (US)"
    const val DEFAULT_THEME = THEME_SYSTEM_DEFAULT
    const val DEFAULT_SEEK = "10 seconds"
    const val DEFAULT_BACKGROUND_AUDIO = false
    const val DEFAULT_SUBTITLES_ENABLED = true
    const val DEFAULT_SUBTITLE_FONT_SIZE_SP = 18f
    const val DEFAULT_SUBTITLE_COLOR_HEX = 0xFFFFFFFFL
    const val DEFAULT_SUBTITLE_BOTTOM_OFFSET_PCT = 12

    val EQUALIZER_PRESETS = listOf(
        "Flat / Neutral",
        "Normal Sound",
        "Bass Boost",
        "Vocal Clarity",
        "Rock & Metal",
        "Electronic / Pop"
    )

    val LANGUAGE_OPTIONS = listOf(
        "English (US)",
        "Español",
        "Français",
        "Deutsch",
        "日本語",
        "Hindi"
    )

    val THEME_OPTIONS = listOf(
        THEME_SYSTEM_DEFAULT,
        THEME_MIDNIGHT_NAVY
    )

    val SEEK_OPTIONS = listOf(
        "5 seconds",
        "10 seconds",
        "15 seconds",
        "30 seconds"
    )

    private var prefs: SharedPreferences? = null

    private val _equalizerPreset = MutableStateFlow(DEFAULT_EQUALIZER)
    val equalizerPreset: StateFlow<String> = _equalizerPreset.asStateFlow()

    private val _language = MutableStateFlow(DEFAULT_LANGUAGE)
    val language: StateFlow<String> = _language.asStateFlow()

    private val _theme = MutableStateFlow(DEFAULT_THEME)
    val theme: StateFlow<String> = _theme.asStateFlow()

    private val _seekDuration = MutableStateFlow(DEFAULT_SEEK)
    val seekDuration: StateFlow<String> = _seekDuration.asStateFlow()

    private val _seekSeconds = MutableStateFlow(10)
    val seekSeconds: StateFlow<Int> = _seekSeconds.asStateFlow()

    private val _backgroundAudio = MutableStateFlow(DEFAULT_BACKGROUND_AUDIO)
    val backgroundAudio: StateFlow<Boolean> = _backgroundAudio.asStateFlow()

    private val _subtitlesEnabled = MutableStateFlow(DEFAULT_SUBTITLES_ENABLED)
    val subtitlesEnabled: StateFlow<Boolean> = _subtitlesEnabled.asStateFlow()

    private val _subtitleFontSizeSp = MutableStateFlow(DEFAULT_SUBTITLE_FONT_SIZE_SP)
    val subtitleFontSizeSp: StateFlow<Float> = _subtitleFontSizeSp.asStateFlow()

    private val _subtitleColorHex = MutableStateFlow(DEFAULT_SUBTITLE_COLOR_HEX)
    val subtitleColorHex: StateFlow<Long> = _subtitleColorHex.asStateFlow()

    private val _subtitleBottomOffsetPct = MutableStateFlow(DEFAULT_SUBTITLE_BOTTOM_OFFSET_PCT)
    val subtitleBottomOffsetPct: StateFlow<Int> = _subtitleBottomOffsetPct.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = p

            val eq = p.getString(KEY_EQUALIZER_PRESET, DEFAULT_EQUALIZER)
                ?.takeIf { it.isNotBlank() && it in EQUALIZER_PRESETS }
                ?: DEFAULT_EQUALIZER
            _equalizerPreset.value = eq

            val lang = normalizeLanguage(p.getString(KEY_LANGUAGE, DEFAULT_LANGUAGE))
            _language.value = lang

            val rawTheme = p.getString(KEY_THEME, DEFAULT_THEME)
            val th = normalizeSelectableTheme(rawTheme)
            _theme.value = th

            val hasLegacyWinterKeys =
                p.contains(LEGACY_KEY_PREV_NON_WINTER_THEME) ||
                    p.contains(LEGACY_KEY_WINTER_AMBIENT_SOUND) ||
                    p.contains(LEGACY_KEY_WINTER_AMBIENT_VOLUME) ||
                    p.contains(LEGACY_KEY_WINTER_AMBIENT_PRESET) ||
                    p.contains(LEGACY_KEY_WINTER_PLAYLIST_URIS)

            if ((rawTheme != null && rawTheme != th) || hasLegacyWinterKeys) {
                p.edit()
                    .apply {
                        if (rawTheme != null && rawTheme != th) {
                            putString(KEY_THEME, th)
                        }
                    }
                    .remove(LEGACY_KEY_PREV_NON_WINTER_THEME)
                    .remove(LEGACY_KEY_WINTER_AMBIENT_SOUND)
                    .remove(LEGACY_KEY_WINTER_AMBIENT_VOLUME)
                    .remove(LEGACY_KEY_WINTER_AMBIENT_PRESET)
                    .remove(LEGACY_KEY_WINTER_PLAYLIST_URIS)
                    .apply()
            }

            val seek = p.getString(KEY_SEEK_DURATION, DEFAULT_SEEK) ?: DEFAULT_SEEK
            _seekDuration.value = seek
            _seekSeconds.value = parseSeekSeconds(seek)

            val bg = p.getBoolean(KEY_BACKGROUND_AUDIO, DEFAULT_BACKGROUND_AUDIO)
            _backgroundAudio.value = bg

            _subtitlesEnabled.value = p.getBoolean(KEY_SUBTITLES_ENABLED, DEFAULT_SUBTITLES_ENABLED)
            _subtitleFontSizeSp.value = p.getFloat(KEY_SUBTITLE_FONT_SIZE_SP, DEFAULT_SUBTITLE_FONT_SIZE_SP)
                .coerceIn(12f, 34f)
            _subtitleColorHex.value = p.getLong(KEY_SUBTITLE_COLOR_HEX, DEFAULT_SUBTITLE_COLOR_HEX)
            _subtitleBottomOffsetPct.value = p.getInt(KEY_SUBTITLE_BOTTOM_OFFSET_PCT, DEFAULT_SUBTITLE_BOTTOM_OFFSET_PCT)
                .coerceIn(4, 40)
        }
    }

    internal fun reloadForTesting(context: Context) {
        prefs = null
        init(context)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        init(context)
        return prefs ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also { prefs = it }
    }

    fun setEqualizerPreset(context: Context, preset: String) {
        _equalizerPreset.value = preset
        getPrefs(context).edit().putString(KEY_EQUALIZER_PRESET, preset).apply()
    }

    fun setLanguage(context: Context, lang: String) {
        val normalized = normalizeLanguage(lang)
        _language.value = normalized
        getPrefs(context).edit().putString(KEY_LANGUAGE, normalized).commit()
        if (com.example.audio.AudioPlaybackService.isServiceRunning) {
            com.example.audio.AudioPlaybackService.refreshLanguage(context.applicationContext)
        }
    }

    fun normalizeLanguage(rawLanguage: String?): String {
        return rawLanguage?.takeIf { it in LANGUAGE_OPTIONS } ?: DEFAULT_LANGUAGE
    }

    fun localeTagFor(language: String): String = when (normalizeLanguage(language)) {
        "Español" -> "es"
        "Français" -> "fr"
        "Deutsch" -> "de"
        "日本語" -> "ja"
        "Hindi" -> "hi"
        else -> "en-US"
    }

    fun setTheme(context: Context, themeName: String) {
        val normalized = normalizeSelectableTheme(themeName)
        _theme.value = normalized
        getPrefs(context).edit().putString(KEY_THEME, normalized).apply()
    }

    fun setSeekDuration(context: Context, durationText: String) {
        _seekDuration.value = durationText
        val secs = parseSeekSeconds(durationText)
        _seekSeconds.value = secs
        getPrefs(context).edit().putString(KEY_SEEK_DURATION, durationText).apply()
    }

    fun setBackgroundAudio(context: Context, enabled: Boolean) {
        _backgroundAudio.value = enabled
        getPrefs(context).edit().putBoolean(KEY_BACKGROUND_AUDIO, enabled).apply()
    }

    fun setSubtitlesEnabled(context: Context, enabled: Boolean) {
        _subtitlesEnabled.value = enabled
        getPrefs(context).edit().putBoolean(KEY_SUBTITLES_ENABLED, enabled).apply()
    }

    fun setSubtitleFontSizeSp(context: Context, sizeSp: Float) {
        val clamped = sizeSp.coerceIn(12f, 34f)
        _subtitleFontSizeSp.value = clamped
        getPrefs(context).edit().putFloat(KEY_SUBTITLE_FONT_SIZE_SP, clamped).apply()
    }

    fun setSubtitleColorHex(context: Context, colorHex: Long) {
        _subtitleColorHex.value = colorHex
        getPrefs(context).edit().putLong(KEY_SUBTITLE_COLOR_HEX, colorHex).apply()
    }

    fun setSubtitleBottomOffsetPct(context: Context, offsetPct: Int) {
        val clamped = offsetPct.coerceIn(4, 40)
        _subtitleBottomOffsetPct.value = clamped
        getPrefs(context).edit().putInt(KEY_SUBTITLE_BOTTOM_OFFSET_PCT, clamped).apply()
    }

    private fun normalizeSelectableTheme(rawTheme: String?): String {
        return when {
            rawTheme.isNullOrBlank() -> DEFAULT_THEME
            rawTheme in THEME_OPTIONS -> rawTheme
            rawTheme == THEME_PURE_DARK -> THEME_MIDNIGHT_NAVY
            rawTheme == THEME_WHITE_BLUE -> THEME_SYSTEM_DEFAULT
            else -> DEFAULT_THEME
        }
    }

    fun parseSeekSeconds(text: String): Int {
        return when {
            text.startsWith("5") -> 5
            text.startsWith("15") -> 15
            text.startsWith("30") -> 30
            else -> 10
        }
    }
}
