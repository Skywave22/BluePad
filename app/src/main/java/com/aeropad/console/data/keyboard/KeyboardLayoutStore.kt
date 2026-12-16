package com.aeropad.console.data.keyboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aeropad.console.model.keyboard.DefaultKeyboards
import com.aeropad.console.model.keyboard.KeyboardLayoutSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.aeropad.console.diagnostics.Timber
import java.io.IOException

private val Context.keyboardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aeropad_keyboard"
)

/** V2 MATRIX 7 b2 — one-handed keyboard mode. */
enum class OneHandedMode { OFF, LEFT, RIGHT }

/**
 * Persistence for the customizable full keyboard.
 * Same defensive contract as everything else: corrupt JSON → default board,
 * writes sanitize first, reads never throw.
 */

class KeyboardLayoutStore constructor(
    private val context: Context
) {
    private object Keys {
        val LAYOUT_JSON = stringPreferencesKey("layout_json")
        val FULL_MODE = booleanPreferencesKey("full_mode")
        val COMBO_RATIO = androidx.datastore.preferences.core.floatPreferencesKey("combo_ratio")
        val COMBO_SCROLL_SIDE = stringPreferencesKey("combo_scroll_side")
        val ONE_HANDED = stringPreferencesKey("one_handed")   // V2 M7 b2
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "kind"
    }

    private val safePrefs: Flow<Preferences> = context.keyboardDataStore.data
        .catch { e ->
            if (e is IOException) {
                Timber.e(e, "keyboard prefs read failed")
                emit(emptyPreferences())
            } else throw e
        }

    /** The board (user-customized or default). */
    val layout: Flow<KeyboardLayoutSpec> = safePrefs.map { it[Keys.LAYOUT_JSON] }.distinctUntilChanged().map { raw ->
        decode(raw) ?: DefaultKeyboards.fullQwerty()
    }.flowOn(Dispatchers.Default)

    /** Full (all rows) vs Compact (hides F-row/nav/arrows). */
    val fullMode: Flow<Boolean> = safePrefs.map { p -> p[Keys.FULL_MODE] ?: false }

    fun decode(raw: String?): KeyboardLayoutSpec? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(KeyboardLayoutSpec.serializer(), raw).sanitized()
        }.onFailure { Timber.w(it, "keyboard layout decode failed") }.getOrNull()
    }

    /** Key, position and favorite updates rebase on the current board inside
     * the transaction. Only the explicit Save commits a key editor draft. */
    suspend fun change(transform:(KeyboardLayoutSpec)->KeyboardLayoutSpec):Unit = withContext(Dispatchers.Default) {
        context.keyboardDataStore.edit { prefs ->
            val current=decode(prefs[Keys.LAYOUT_JSON]) ?: DefaultKeyboards.fullQwerty()
            val next=transform(current).sanitized()
            if(next!=current)prefs[Keys.LAYOUT_JSON]=json.encodeToString(KeyboardLayoutSpec.serializer(),next)
        };Unit
    }
    suspend fun save(spec:KeyboardLayoutSpec)=change { spec }

    suspend fun setFullMode(value: Boolean) {
        runCatching {
            context.keyboardDataStore.edit { p -> p[Keys.FULL_MODE] = value }
        }.onFailure { Timber.e(it, "full mode save failed") }
    }

    /** Reset the board to factory default. */
    suspend fun reset() = save(DefaultKeyboards.fullQwerty())

    // ---------- V2 MATRIX 7 b2 — one-handed mode ----------

    /** OFF / LEFT / RIGHT: board shrinks toward one thumb. */
    val oneHanded: Flow<OneHandedMode> = safePrefs.map { p ->
        runCatching { OneHandedMode.valueOf(p[Keys.ONE_HANDED] ?: "OFF") }
            .getOrDefault(OneHandedMode.OFF)
    }

    suspend fun setOneHanded(mode: OneHandedMode) {
        runCatching {
            context.keyboardDataStore.edit { p -> p[Keys.ONE_HANDED] = mode.name }
        }.onFailure { Timber.e(it, "one-handed save failed") }
    }

    // ---------- PC Combo screen preferences ----------

    /** Trackpad : keyboard split ratio (fraction of height for trackpad). */
    val comboRatio: Flow<Float> = safePrefs.map { p ->
        p[Keys.COMBO_RATIO]?.takeIf(Float::isFinite)?.coerceIn(0.25f,0.75f) ?: 0.5f
    }

    val comboScrollSide: Flow<com.aeropad.console.viewmodel.ScrollBarSide> = safePrefs.map { p ->
        runCatching {
            com.aeropad.console.viewmodel.ScrollBarSide.valueOf(
                p[Keys.COMBO_SCROLL_SIDE] ?: "RIGHT"
            )
        }.getOrDefault(com.aeropad.console.viewmodel.ScrollBarSide.RIGHT)
    }

    suspend fun setComboRatio(value: Float) {
        runCatching {
            context.keyboardDataStore.edit { p -> p[Keys.COMBO_RATIO] = value.takeIf(Float::isFinite)?.coerceIn(0.25f,0.75f) ?: 0.5f }
        }.onFailure { Timber.e(it, "combo ratio save failed") }
    }

    suspend fun setComboScrollSide(side: com.aeropad.console.viewmodel.ScrollBarSide) {
        runCatching {
            context.keyboardDataStore.edit { p -> p[Keys.COMBO_SCROLL_SIDE] = side.name }
        }.onFailure { Timber.e(it, "combo side save failed") }
    }
}
