package com.litemanga.reader.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.litemanga.reader.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

object K {
    val THEME = stringPreferencesKey("theme")
    val MODE = stringPreferencesKey("mode")
    val DIR = stringPreferencesKey("direction")
    val BG = stringPreferencesKey("bg")
    val FIT = stringPreferencesKey("fit")
    val ORIENT = stringPreferencesKey("orientation")
    val SORT = stringPreferencesKey("sort")
    val BRIGHT = floatPreferencesKey("brightness")
    val GAP = intPreferencesKey("gap")
    val KEEP_ON = booleanPreferencesKey("keep_on")
    val GRID = booleanPreferencesKey("grid")
    val GROUP = booleanPreferencesKey("group")
    val CACHE_MB = intPreferencesKey("cache_mb")
    val AUTO_WEBTOON = booleanPreferencesKey("auto_webtoon")
    val SHOW_ADULT = booleanPreferencesKey("show_adult")
    val CONTINUOUS = booleanPreferencesKey("continuous")
    val KEYBIND = booleanPreferencesKey("keybind")
    val VOL_UP = stringPreferencesKey("vol_up")
    val VOL_DOWN = stringPreferencesKey("vol_down")
}

data class Prefs(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val mode: ReaderMode = ReaderMode.WEBTOON,
    val direction: ReadingDirection = ReadingDirection.RTL,
    val bg: ReaderBg = ReaderBg.BLACK,
    val fit: FitMode = FitMode.SCREEN,
    val orientation: OrientationPref = OrientationPref.AUTO,
    val sort: SortOrder = SortOrder.NAME,
    /** 0..1, negative = system brightness */
    val brightness: Float = -1f,
    val gap: Int = 0,
    val keepOn: Boolean = true,
    val grid: Boolean = true,
    val groupByFolder: Boolean = true,
    val cacheMb: Int = 512,
    /** Long-strip chapters are read in webtoon mode automatically. */
    val autoWebtoon: Boolean = true,
    /** false = items detected as 18+/NSFW are hidden everywhere. */
    val showAdult: Boolean = false,
    /** Following chapters are appended below the current one in vertical (webtoon) reading. */
    val continuous: Boolean = false,
    /** Hardware volume keys control the reader. OFF on every fresh install and never switched on by an update. */
    val keybind: Boolean = false,
    val volUp: KeyAction = KeyAction.NEXT_PAGE,
    val volDown: KeyAction = KeyAction.PREV_PAGE,
)

private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, def: E): E =
    this[key]?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: def

class SettingsStore(private val ctx: Context) {
    val flow: Flow<Prefs> = ctx.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            Prefs(
                theme = p.enum(K.THEME, ThemeMode.SYSTEM),
                mode = p.enum(K.MODE, ReaderMode.WEBTOON),
                direction = p.enum(K.DIR, ReadingDirection.RTL),
                bg = p.enum(K.BG, ReaderBg.BLACK),
                fit = p.enum(K.FIT, FitMode.SCREEN),
                orientation = p.enum(K.ORIENT, OrientationPref.AUTO),
                sort = p.enum(K.SORT, SortOrder.NAME),
                brightness = p[K.BRIGHT] ?: -1f,
                gap = p[K.GAP] ?: 0,
                keepOn = p[K.KEEP_ON] ?: true,
                grid = p[K.GRID] ?: true,
                groupByFolder = p[K.GROUP] ?: true,
                cacheMb = p[K.CACHE_MB] ?: 512,
                autoWebtoon = p[K.AUTO_WEBTOON] ?: true,
                showAdult = p[K.SHOW_ADULT] ?: false,
                continuous = p[K.CONTINUOUS] ?: false,
                keybind = p[K.KEYBIND] ?: false,
                volUp = p.enum(K.VOL_UP, KeyAction.NEXT_PAGE),
                volDown = p.enum(K.VOL_DOWN, KeyAction.PREV_PAGE),
            )
        }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        ctx.dataStore.edit { it[key] = value }
    }
}
