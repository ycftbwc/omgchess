package com.omgchess.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.omgchess.app.book.BookSelectionMode
import com.omgchess.app.engine.HardwareProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "omgchess_prefs")

enum class BoardTheme(val label: String) {
    GREEN("Classic Green"),
    BROWN("Tournament Wood"),
    BLUE("Slate Blue")
}

data class AppSettings(
    val threads: Int,
    val hashMb: Int,
    val ponderEnabled: Boolean = true,
    val bookEnabled: Boolean = true,
    val bookMode: BookSelectionMode = BookSelectionMode.BEST_ONLY,
    val syzygyEnabled: Boolean = true,
    val syzygyProbeDepth: Int = 1,
    val moveOverheadMs: Int = 15,
    val showEvalAndPv: Boolean = true,
    val keepScreenOn: Boolean = true,
    val boardTheme: BoardTheme = BoardTheme.GREEN,
    val installedSfTag: String? = null,
    val installedSfName: String? = null
)

class SettingsRepository(
    private val context: Context,
    private val hardware: HardwareProfile
) {
    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            threads = (prefs[KEY_THREADS] ?: hardware.defaultThreads).coerceIn(1, hardware.maxThreads),
            hashMb = (prefs[KEY_HASH_MB] ?: hardware.defaultHashMb).coerceIn(16, hardware.maxHashMb),
            ponderEnabled = prefs[KEY_PONDER] ?: true,
            bookEnabled = prefs[KEY_BOOK_ENABLED] ?: true,
            bookMode = prefs[KEY_BOOK_MODE]?.let {
                runCatching { BookSelectionMode.valueOf(it) }.getOrNull()
            } ?: BookSelectionMode.BEST_ONLY,
            syzygyEnabled = prefs[KEY_SYZYGY_ENABLED] ?: true,
            syzygyProbeDepth = (prefs[KEY_SYZYGY_PROBE_DEPTH] ?: 1).coerceIn(1, 20),
            moveOverheadMs = (prefs[KEY_MOVE_OVERHEAD] ?: 15).coerceIn(0, 1000),
            showEvalAndPv = prefs[KEY_SHOW_EVAL] ?: true,
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
            boardTheme = prefs[KEY_BOARD_THEME]?.let {
                runCatching { BoardTheme.valueOf(it) }.getOrNull()
            } ?: BoardTheme.GREEN,
            installedSfTag = prefs[KEY_SF_TAG],
            installedSfName = prefs[KEY_SF_NAME]
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                threads = (prefs[KEY_THREADS] ?: hardware.defaultThreads).coerceIn(1, hardware.maxThreads),
                hashMb = (prefs[KEY_HASH_MB] ?: hardware.defaultHashMb).coerceIn(16, hardware.maxHashMb),
                ponderEnabled = prefs[KEY_PONDER] ?: true,
                bookEnabled = prefs[KEY_BOOK_ENABLED] ?: true,
                bookMode = prefs[KEY_BOOK_MODE]?.let {
                    runCatching { BookSelectionMode.valueOf(it) }.getOrNull()
                } ?: BookSelectionMode.BEST_ONLY,
                syzygyEnabled = prefs[KEY_SYZYGY_ENABLED] ?: true,
                syzygyProbeDepth = (prefs[KEY_SYZYGY_PROBE_DEPTH] ?: 1).coerceIn(1, 20),
                moveOverheadMs = (prefs[KEY_MOVE_OVERHEAD] ?: 15).coerceIn(0, 1000),
                showEvalAndPv = prefs[KEY_SHOW_EVAL] ?: true,
                keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
                boardTheme = prefs[KEY_BOARD_THEME]?.let {
                    runCatching { BoardTheme.valueOf(it) }.getOrNull()
                } ?: BoardTheme.GREEN,
                installedSfTag = prefs[KEY_SF_TAG],
                installedSfName = prefs[KEY_SF_NAME]
            )
            val next = transform(current)
            prefs[KEY_THREADS] = next.threads
            prefs[KEY_HASH_MB] = next.hashMb
            prefs[KEY_PONDER] = next.ponderEnabled
            prefs[KEY_BOOK_ENABLED] = next.bookEnabled
            prefs[KEY_BOOK_MODE] = next.bookMode.name
            prefs[KEY_SYZYGY_ENABLED] = next.syzygyEnabled
            prefs[KEY_SYZYGY_PROBE_DEPTH] = next.syzygyProbeDepth
            prefs[KEY_MOVE_OVERHEAD] = next.moveOverheadMs
            prefs[KEY_SHOW_EVAL] = next.showEvalAndPv
            prefs[KEY_KEEP_SCREEN_ON] = next.keepScreenOn
            prefs[KEY_BOARD_THEME] = next.boardTheme.name
            if (next.installedSfTag != null) prefs[KEY_SF_TAG] = next.installedSfTag
            if (next.installedSfName != null) prefs[KEY_SF_NAME] = next.installedSfName
        }
    }

    suspend fun setInstalledStockfish(tag: String, engineName: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SF_TAG] = tag
            prefs[KEY_SF_NAME] = engineName
        }
    }

    companion object {
        private val KEY_THREADS = intPreferencesKey("threads")
        private val KEY_HASH_MB = intPreferencesKey("hash_mb")
        private val KEY_PONDER = booleanPreferencesKey("ponder")
        private val KEY_BOOK_ENABLED = booleanPreferencesKey("book_enabled")
        private val KEY_BOOK_MODE = stringPreferencesKey("book_mode")
        private val KEY_SYZYGY_ENABLED = booleanPreferencesKey("syzygy_enabled")
        private val KEY_SYZYGY_PROBE_DEPTH = intPreferencesKey("syzygy_probe_depth")
        private val KEY_MOVE_OVERHEAD = intPreferencesKey("move_overhead_ms")
        private val KEY_SHOW_EVAL = booleanPreferencesKey("show_eval_pv")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_BOARD_THEME = stringPreferencesKey("board_theme")
        private val KEY_SF_TAG = stringPreferencesKey("installed_sf_tag")
        private val KEY_SF_NAME = stringPreferencesKey("installed_sf_name")
    }
}
