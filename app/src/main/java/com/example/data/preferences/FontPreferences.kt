package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.text.font.FontWeight
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.fontPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mix_video_font_preferences"
)

enum class AppFontWeightOption(
    val weightValue: Int,
    val label: String,
    val composeWeight: FontWeight
) {
    LIGHT(300, "Light", FontWeight.Light),
    REGULAR(400, "Regular", FontWeight.Normal),
    MEDIUM(500, "Medium", FontWeight.Medium),
    SEMI_BOLD(600, "Semi Bold", FontWeight.SemiBold),
    BOLD(700, "Bold", FontWeight.Bold),
    EXTRA_BOLD(800, "Extra Bold", FontWeight.ExtraBold);

    val displayBadge: String
        get() = "$label ($weightValue)"

    companion object {
        fun fromWeightValue(value: Int): AppFontWeightOption =
            entries.minByOrNull { kotlin.math.abs(it.weightValue - value) } ?: MEDIUM

        fun fromName(name: String?): AppFontWeightOption =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class AppFontSizeOption(
    val scale: Float,
    val label: String
) {
    SMALL(0.88f, "Small"),
    NORMAL(1.00f, "Normal"),
    LARGE(1.12f, "Large"),
    EXTRA_LARGE(1.24f, "Extra Large");

    companion object {
        fun fromName(name: String?): AppFontSizeOption =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

/**
 * Persistent font weight and font size settings backed by Android DataStore Preferences,
 * with a lightweight SharedPreferences startup mirror for zero-flicker cold starts.
 */
object FontPreferences {
    private const val SNAPSHOT_PREFS_NAME = "mix_video_font_snapshot"
    private const val KEY_SNAPSHOT_WEIGHT = "font_weight_value"
    private const val KEY_SNAPSHOT_SIZE = "font_size_name"

    private val DATASTORE_KEY_WEIGHT = intPreferencesKey("font_weight_value")
    private val DATASTORE_KEY_SIZE = stringPreferencesKey("font_size_name")

    val DEFAULT_WEIGHT = AppFontWeightOption.MEDIUM
    val DEFAULT_SIZE = AppFontSizeOption.NORMAL

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initialized = false

    @Volatile
    private var snapshotPrefs: SharedPreferences? = null

    private val _fontWeight = MutableStateFlow(DEFAULT_WEIGHT)
    val fontWeight: StateFlow<AppFontWeightOption> = _fontWeight.asStateFlow()

    private val _fontSize = MutableStateFlow(DEFAULT_SIZE)
    val fontSize: StateFlow<AppFontSizeOption> = _fontSize.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(SNAPSHOT_PREFS_NAME, Context.MODE_PRIVATE)
        snapshotPrefs = prefs

        // Instant synchronous read avoids default-to-saved flicker on cold start
        if (prefs.contains(KEY_SNAPSHOT_WEIGHT)) {
            _fontWeight.value = AppFontWeightOption.fromWeightValue(
                prefs.getInt(KEY_SNAPSHOT_WEIGHT, DEFAULT_WEIGHT.weightValue)
            )
        }
        if (prefs.contains(KEY_SNAPSHOT_SIZE)) {
            _fontSize.value = AppFontSizeOption.fromName(
                prefs.getString(KEY_SNAPSHOT_SIZE, DEFAULT_SIZE.name)
            )
        }
        initialized = true
    }

    fun reconcileAsync(context: Context) {
        val appContext = context.applicationContext
        val prefs = snapshotPrefs ?: appContext.getSharedPreferences(
            SNAPSHOT_PREFS_NAME,
            Context.MODE_PRIVATE
        ).also { snapshotPrefs = it }

        scope.launch {
            runCatching {
                val stored = appContext.fontPreferencesDataStore.data.first()
                val storedWeight = stored[DATASTORE_KEY_WEIGHT]
                val storedSize = stored[DATASTORE_KEY_SIZE]
                if (storedWeight != null) {
                    val option = AppFontWeightOption.fromWeightValue(storedWeight)
                    _fontWeight.value = option
                    prefs.edit().putInt(KEY_SNAPSHOT_WEIGHT, option.weightValue).apply()
                }
                if (storedSize != null) {
                    val option = AppFontSizeOption.fromName(storedSize)
                    _fontSize.value = option
                    prefs.edit().putString(KEY_SNAPSHOT_SIZE, option.name).apply()
                }
            }
        }
    }

    fun applyPreferences(
        context: Context,
        weight: AppFontWeightOption,
        size: AppFontSizeOption
    ) {
        val appContext = context.applicationContext
        val prefs = snapshotPrefs ?: appContext.getSharedPreferences(
            SNAPSHOT_PREFS_NAME,
            Context.MODE_PRIVATE
        ).also { snapshotPrefs = it }

        _fontWeight.value = weight
        _fontSize.value = size

        prefs.edit()
            .putInt(KEY_SNAPSHOT_WEIGHT, weight.weightValue)
            .putString(KEY_SNAPSHOT_SIZE, size.name)
            .apply()

        scope.launch {
            saveToDataStore(appContext, weight, size)
        }
    }

    suspend fun saveToDataStore(
        context: Context,
        weight: AppFontWeightOption,
        size: AppFontSizeOption
    ) {
        val appContext = context.applicationContext
        val prefs = snapshotPrefs ?: appContext.getSharedPreferences(
            SNAPSHOT_PREFS_NAME,
            Context.MODE_PRIVATE
        ).also { snapshotPrefs = it }

        _fontWeight.value = weight
        _fontSize.value = size

        prefs.edit()
            .putInt(KEY_SNAPSHOT_WEIGHT, weight.weightValue)
            .putString(KEY_SNAPSHOT_SIZE, size.name)
            .commit()

        appContext.fontPreferencesDataStore.edit { data ->
            data[DATASTORE_KEY_WEIGHT] = weight.weightValue
            data[DATASTORE_KEY_SIZE] = size.name
        }
    }

    fun resetToDefault(context: Context) {
        applyPreferences(context, DEFAULT_WEIGHT, DEFAULT_SIZE)
    }

    internal suspend fun reloadFromDiskForTesting(context: Context) {
        initialized = false
        snapshotPrefs = null
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(SNAPSHOT_PREFS_NAME, Context.MODE_PRIVATE)
        snapshotPrefs = prefs
        val stored = appContext.fontPreferencesDataStore.data.first()
        _fontWeight.value = AppFontWeightOption.fromWeightValue(
            stored[DATASTORE_KEY_WEIGHT] ?: prefs.getInt(KEY_SNAPSHOT_WEIGHT, DEFAULT_WEIGHT.weightValue)
        )
        _fontSize.value = AppFontSizeOption.fromName(
            stored[DATASTORE_KEY_SIZE] ?: prefs.getString(KEY_SNAPSHOT_SIZE, DEFAULT_SIZE.name)
        )
        initialized = true
    }

    internal fun resetStateForTesting() {
        initialized = false
        snapshotPrefs = null
        _fontWeight.value = DEFAULT_WEIGHT
        _fontSize.value = DEFAULT_SIZE
    }
}
