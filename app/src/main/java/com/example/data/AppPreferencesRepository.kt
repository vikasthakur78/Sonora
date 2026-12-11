package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppFontStyle
import com.example.model.CoverEffectMode
import com.example.model.GlassStyle
import com.example.model.LyricsProvider
import com.example.model.LyricsRenderMode
import com.example.model.SonoraSettings
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sonoraPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_settings")

data class SavedEqualizerConfig(
    val enabled: Boolean = false,
    val presetName: String = "Flat",
    val bandLevelsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f)
)

class AppPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.sonoraPrefsStore

    val themeMode: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEME_MODE] ?: AppThemeMode.DARK.name
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.DARK
    }

    val recentSearches: Flow<List<String>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_RECENT_SEARCHES] ?: ""
        if (raw.isBlank()) emptyList() else raw.split(SEARCH_DELIMITER).filter { it.isNotBlank() }
    }

    val autoSignInSuppressed: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_AUTO_SIGN_IN_SUPPRESSED] ?: false
    }

    val equalizerConfig: Flow<SavedEqualizerConfig> = dataStore.data.map { prefs ->
        val enabled = prefs[KEY_EQ_ENABLED] ?: false
        val preset = prefs[KEY_EQ_PRESET] ?: "Flat"
        val rawBands = prefs[KEY_EQ_BANDS]
        val parsed = rawBands
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            ?.takeIf { it.size == 5 }
            ?.map { it.coerceIn(-12f, 12f) }
            ?: listOf(0f, 0f, 0f, 0f, 0f)
        SavedEqualizerConfig(enabled = enabled, presetName = preset, bandLevelsDb = parsed)
    }

    val settings: Flow<SonoraSettings> = dataStore.data.map { prefs ->
        val glassRaw = prefs[KEY_GLASS_STYLE] ?: GlassStyle.LIQUID.name
        val glassStyle = GlassStyle.entries.firstOrNull { it.name == glassRaw } ?: GlassStyle.LIQUID
        val lyricsModeRaw = prefs[KEY_LYRICS_MODE] ?: LyricsRenderMode.VERSE.name
        val lyricsMode = LyricsRenderMode.entries.firstOrNull { it.name == lyricsModeRaw }
            ?: LyricsRenderMode.VERSE
        val crossfade = (prefs[KEY_CROSSFADE_SEC] ?: 0).let { v ->
            if (v in SonoraSettings.CROSSFADE_OPTIONS) v else 0
        }
        val coverModeRaw = prefs[KEY_COVER_EFFECT] ?: CoverEffectMode.ORIGINAL.name
        val coverMode = CoverEffectMode.entries.firstOrNull { it.name == coverModeRaw }
            ?: CoverEffectMode.ORIGINAL
        val fontStyleRaw = prefs[KEY_APP_FONT_STYLE] ?: AppFontStyle.EDITORIAL.name
        val appFontStyle = AppFontStyle.entries.firstOrNull { it.name == fontStyleRaw }
            ?: AppFontStyle.EDITORIAL
        SonoraSettings(
            musicFolderUris = prefs[KEY_MUSIC_FOLDERS]?.toList()?.sorted() ?: emptyList(),
            lyricsFolderUri = prefs[KEY_LYRICS_FOLDER]?.takeIf { it.isNotBlank() },
            dataSaverEnabled = prefs[KEY_DATA_SAVER] ?: false,
            crossfadeSeconds = crossfade,
            automixEnabled = prefs[KEY_AUTOMIX] ?: false,
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
            reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
            fullScreenMode = prefs[KEY_FULL_SCREEN] ?: false,
            glassStyle = glassStyle,
            appFontStyle = appFontStyle,
            timedLyricsEnabled = prefs[KEY_TIMED_LYRICS] ?: true,
            allowPlainLyricsFallback = prefs[KEY_PLAIN_LYRICS_FALLBACK] ?: true,
            lyricsRenderMode = lyricsMode,
            enabledLyricsProviderIds = prefs[KEY_LYRICS_PROVIDERS] ?: LyricsProvider.defaultEnabledIds,
            wordsInLatinLetters = prefs[KEY_WORDS_LATIN] ?: true,
            songVideoEnabled = prefs[KEY_SONG_VIDEO] ?: true,
            coverEffectMode = coverMode,
            artistAndAlbumArtEnabled = prefs[KEY_ARTIST_ALBUM_ART] ?: true,
            wordsOnCoverEnabled = prefs[KEY_WORDS_ON_COVER] ?: true,
            ambientLightEnabled = prefs[KEY_AMBIENT_LIGHT] ?: true
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs -> prefs[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setGlassStyle(style: GlassStyle) {
        dataStore.edit { prefs -> prefs[KEY_GLASS_STYLE] = style.name }
    }

    suspend fun setAppFontStyle(style: AppFontStyle) {
        dataStore.edit { prefs -> prefs[KEY_APP_FONT_STYLE] = style.name }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_DATA_SAVER] = enabled }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        dataStore.edit { prefs -> prefs[KEY_CROSSFADE_SEC] = seconds }
    }

    suspend fun setAutomix(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTOMIX] = enabled }
    }

    suspend fun setHaptics(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_HAPTICS] = enabled }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_REDUCE_MOTION] = enabled }
    }

    suspend fun setFullScreenMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_FULL_SCREEN] = enabled }
    }

    suspend fun setTimedLyricsEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_TIMED_LYRICS] = enabled }
    }

    suspend fun setAllowPlainLyricsFallback(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_PLAIN_LYRICS_FALLBACK] = enabled }
    }

    suspend fun setLyricsRenderMode(mode: LyricsRenderMode) {
        dataStore.edit { prefs -> prefs[KEY_LYRICS_MODE] = mode.name }
    }

    suspend fun setLyricsProviders(providerIds: Set<String>) {
        dataStore.edit { prefs -> prefs[KEY_LYRICS_PROVIDERS] = providerIds }
    }

    suspend fun enableAllLyricsProviders() {
        dataStore.edit { prefs -> prefs[KEY_LYRICS_PROVIDERS] = LyricsProvider.defaultEnabledIds }
    }

    suspend fun setMusicFolderUris(uris: List<String>) {
        dataStore.edit { prefs -> prefs[KEY_MUSIC_FOLDERS] = uris.toSet() }
    }

    suspend fun setLyricsFolderUri(uri: String?) {
        dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(KEY_LYRICS_FOLDER)
            } else {
                prefs[KEY_LYRICS_FOLDER] = uri
            }
        }
    }

    suspend fun setWordsInLatinLetters(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_WORDS_LATIN] = enabled }
    }

    suspend fun setSongVideoEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SONG_VIDEO] = enabled }
    }

    suspend fun setCoverEffectMode(mode: CoverEffectMode) {
        dataStore.edit { prefs -> prefs[KEY_COVER_EFFECT] = mode.name }
    }

    suspend fun setArtistAndAlbumArtEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ARTIST_ALBUM_ART] = enabled }
    }

    suspend fun setWordsOnCoverEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_WORDS_ON_COVER] = enabled }
    }

    suspend fun setAmbientLightEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AMBIENT_LIGHT] = enabled }
    }

    suspend fun setAutoSignInSuppressed(suppressed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTO_SIGN_IN_SUPPRESSED] = suppressed }
    }

    suspend fun saveEqualizerConfig(config: SavedEqualizerConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_EQ_ENABLED] = config.enabled
            prefs[KEY_EQ_PRESET] = config.presetName
            prefs[KEY_EQ_BANDS] = config.bandLevelsDb.joinToString(",") { "%.1f".format(it) }
        }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim().replace(SEARCH_DELIMITER, " ")
        if (cleaned.isEmpty()) return
        dataStore.edit { prefs ->
            val current = (prefs[KEY_RECENT_SEARCHES] ?: "")
                .split(SEARCH_DELIMITER)
                .filter { it.isNotBlank() && !it.equals(cleaned, ignoreCase = true) }
            val updated = (listOf(cleaned) + current).take(MAX_RECENT_SEARCHES)
            prefs[KEY_RECENT_SEARCHES] = updated.joinToString(SEARCH_DELIMITER)
        }
    }

    suspend fun removeRecentSearch(query: String) {
        dataStore.edit { prefs ->
            val current = (prefs[KEY_RECENT_SEARCHES] ?: "")
                .split(SEARCH_DELIMITER)
                .filter { it.isNotBlank() && !it.equals(query, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCHES] = current.joinToString(SEARCH_DELIMITER)
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { prefs -> prefs.remove(KEY_RECENT_SEARCHES) }
    }

    private companion object {
        const val SEARCH_DELIMITER = "\u001F"
        const val MAX_RECENT_SEARCHES = 12

        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        val KEY_EQ_BANDS = stringPreferencesKey("eq_bands")
        val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches")

        val KEY_MUSIC_FOLDERS = stringSetPreferencesKey("music_folder_uris")
        val KEY_LYRICS_FOLDER = stringPreferencesKey("lyrics_folder_uri")
        val KEY_DATA_SAVER = booleanPreferencesKey("data_saver_enabled")
        val KEY_CROSSFADE_SEC = intPreferencesKey("crossfade_seconds")
        val KEY_AUTOMIX = booleanPreferencesKey("automix_enabled")
        val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val KEY_FULL_SCREEN = booleanPreferencesKey("full_screen_mode")
        val KEY_GLASS_STYLE = stringPreferencesKey("glass_style")
        val KEY_APP_FONT_STYLE = stringPreferencesKey("app_font_style")
        val KEY_TIMED_LYRICS = booleanPreferencesKey("timed_lyrics_enabled")
        val KEY_PLAIN_LYRICS_FALLBACK = booleanPreferencesKey("allow_plain_lyrics_fallback")
        val KEY_LYRICS_MODE = stringPreferencesKey("lyrics_render_mode")
        val KEY_LYRICS_PROVIDERS = stringSetPreferencesKey("lyrics_providers")
        val KEY_WORDS_LATIN = booleanPreferencesKey("words_in_latin_letters")
        val KEY_SONG_VIDEO = booleanPreferencesKey("song_video_enabled")
        val KEY_COVER_EFFECT = stringPreferencesKey("cover_effect_mode")
        val KEY_ARTIST_ALBUM_ART = booleanPreferencesKey("artist_album_art_enabled")
        val KEY_WORDS_ON_COVER = booleanPreferencesKey("words_on_cover_enabled")
        val KEY_AMBIENT_LIGHT = booleanPreferencesKey("ambient_light_enabled")
        val KEY_AUTO_SIGN_IN_SUPPRESSED = booleanPreferencesKey("auto_sign_in_suppressed")
    }
}

