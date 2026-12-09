package com.drmusic.player.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.drmusic.player.audiofx.UserPreset
import com.drmusic.player.domain.BottomBarStyle
import com.drmusic.player.domain.SongSort
import com.drmusic.player.domain.VisualizerLayout
import kotlinx.serialization.json.Json
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.domain.enumOrDefault
import com.drmusic.player.ui.theme.AppTheme
import com.drmusic.player.ui.theme.VisualizerColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val theme: AppTheme = AppTheme.NEON,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.BARS,
    val crossfadeSec: Int = 0,
    /** Duración elegida para "Enganchar temas" (se recuerda aunque esté apagado). */
    val mixLengthSec: Int = 3,
    val gapless: Boolean = true,
    val excludedFolders: Set<String> = emptySet(),
    val minDurationSec: Int = 30,
    val lockscreenPlayer: Boolean = false,
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.SOLID,
    val userName: String = "",
    val namePromptDone: Boolean = false,
    /** "" = sin imagen, "a:N" = avatar N, "photo" = foto propia. */
    val avatar: String = "",
    /** Modo ahorro: visualizador a 30 fps y sin visualizador en la pantalla bloqueada. */
    val batterySaver: Boolean = false,
    val visualizerColors: VisualizerColors = VisualizerColors.GALAXY,
    val visualizerLayout: VisualizerLayout = VisualizerLayout.FLOATING,
    val lockscreenVisualizerLayout: VisualizerLayout = VisualizerLayout.AROUND_ART,
    val lockscreenVisualizerStyle: VisualizerStyle = VisualizerStyle.NEON_PEAKS,
    val checkUpdatesOnStart: Boolean = true,
    val onboardingDone: Boolean = false,
    val songSort: SongSort = SongSort.TITLE,
    val sortDescending: Boolean = false,
    val playbackSpeed: Float = 1f,
    val playbackPitch: Float = 1f,
)

/** Estado del ecualizador. `bandLevels` en milibelios, uno por banda del dispositivo. */
data class EqSettings(
    val enabled: Boolean = false,
    val presetName: String? = null,
    val bandLevels: List<Int> = emptyList(),
    val bassBoost: Int = 0,      // 0..1000
    val virtualizer: Int = 0,    // 0..1000
    val loudnessGainMb: Int = 0, // 0..1500
    /** Nivelador automático de volumen (sube las canciones que suenan bajo). */
    val autoLevel: Boolean = false,
)

/** Cola guardada para "reanudar donde quedó". */
data class ResumeState(val mediaIds: List<String>, val index: Int, val positionMs: Long)

/** Máximo de segundos de "Enganchar temas". */
private const val MIX_MAX_SEC = 5

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    private object K {
        val THEME = stringPreferencesKey("theme")
        val VIS_STYLE = stringPreferencesKey("visualizer_style")
        val CROSSFADE = intPreferencesKey("crossfade_sec")
        val MIX_LENGTH = intPreferencesKey("mix_length_sec")
        val GAPLESS = booleanPreferencesKey("gapless")
        val EXCLUDED = stringSetPreferencesKey("excluded_folders")
        val MIN_DURATION = intPreferencesKey("min_duration_sec")
        val LOCKSCREEN = booleanPreferencesKey("lockscreen_player")
        val BOTTOM_BAR = stringPreferencesKey("bottom_bar_style")
        val USER_NAME = stringPreferencesKey("user_name")
        val NAME_PROMPT_DONE = booleanPreferencesKey("name_prompt_done")
        val AVATAR = stringPreferencesKey("avatar")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val VIS_COLORS = stringPreferencesKey("visualizer_colors")
        val VIS_LAYOUT = stringPreferencesKey("visualizer_layout")
        val LOCK_VIS_LAYOUT = stringPreferencesKey("lockscreen_visualizer_layout")
        val LOCK_VIS_STYLE = stringPreferencesKey("lockscreen_visualizer_style")
        val CHECK_UPDATES = booleanPreferencesKey("check_updates_on_start")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val SORT = stringPreferencesKey("song_sort")
        val SORT_DESC = booleanPreferencesKey("sort_desc")
        val SPEED = floatPreferencesKey("playback_speed")
        val PITCH = floatPreferencesKey("playback_pitch")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val EQ_BASS = intPreferencesKey("eq_bass")
        val EQ_VIRT = intPreferencesKey("eq_virtualizer")
        val EQ_LOUD = intPreferencesKey("eq_loudness")
        val EQ_AUTO_LEVEL = booleanPreferencesKey("eq_auto_level")
        val EQ_USER_PRESETS = stringPreferencesKey("eq_user_presets")

        val RESUME_IDS = stringPreferencesKey("resume_ids")
        val RESUME_INDEX = intPreferencesKey("resume_index")
        val RESUME_POS = longPreferencesKey("resume_pos")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val REPEAT = intPreferencesKey("repeat_mode")
        val SHUFFLE = booleanPreferencesKey("shuffle_on")
        val UNSHUFFLED = stringPreferencesKey("unshuffled_ids")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            theme = AppTheme.fromName(p[K.THEME]),
            visualizerStyle = enumOrDefault(VisualizerStyle.entries.toTypedArray(), p[K.VIS_STYLE], VisualizerStyle.BARS),
            crossfadeSec = (p[K.CROSSFADE] ?: 0).coerceIn(0, MIX_MAX_SEC),
            mixLengthSec = (p[K.MIX_LENGTH] ?: p[K.CROSSFADE]?.takeIf { it > 0 } ?: 3).coerceIn(1, MIX_MAX_SEC),
            gapless = p[K.GAPLESS] ?: true,
            excludedFolders = p[K.EXCLUDED] ?: emptySet(),
            minDurationSec = p[K.MIN_DURATION] ?: 30,
            lockscreenPlayer = p[K.LOCKSCREEN] ?: false,
            bottomBarStyle = enumOrDefault(BottomBarStyle.entries.toTypedArray(), p[K.BOTTOM_BAR], BottomBarStyle.SOLID),
            userName = p[K.USER_NAME].orEmpty(),
            namePromptDone = p[K.NAME_PROMPT_DONE] ?: false,
            avatar = p[K.AVATAR].orEmpty(),
            batterySaver = p[K.BATTERY_SAVER] ?: false,
            visualizerColors = VisualizerColors.fromName(p[K.VIS_COLORS], VisualizerColors.GALAXY),
            visualizerLayout = enumOrDefault(VisualizerLayout.entries.toTypedArray(), p[K.VIS_LAYOUT], VisualizerLayout.FLOATING),
            lockscreenVisualizerLayout = enumOrDefault(VisualizerLayout.entries.toTypedArray(), p[K.LOCK_VIS_LAYOUT], VisualizerLayout.AROUND_ART),
            lockscreenVisualizerStyle = enumOrDefault(VisualizerStyle.entries.toTypedArray(), p[K.LOCK_VIS_STYLE], VisualizerStyle.NEON_PEAKS),
            checkUpdatesOnStart = p[K.CHECK_UPDATES] ?: true,
            onboardingDone = p[K.ONBOARDING] ?: false,
            songSort = enumOrDefault(SongSort.entries.toTypedArray(), p[K.SORT], SongSort.TITLE),
            sortDescending = p[K.SORT_DESC] ?: false,
            playbackSpeed = p[K.SPEED] ?: 1f,
            playbackPitch = p[K.PITCH] ?: 1f,
        )
    }.distinctUntilChanged()

    val eq: Flow<EqSettings> = store.data.map { p ->
        EqSettings(
            enabled = p[K.EQ_ENABLED] ?: false,
            presetName = p[K.EQ_PRESET],
            bandLevels = p[K.EQ_BANDS]?.split(',')?.mapNotNull { it.toIntOrNull() } ?: emptyList(),
            bassBoost = p[K.EQ_BASS] ?: 0,
            virtualizer = p[K.EQ_VIRT] ?: 0,
            loudnessGainMb = p[K.EQ_LOUD] ?: 0,
            autoLevel = p[K.EQ_AUTO_LEVEL] ?: false,
        )
    }.distinctUntilChanged()

    private val json = Json { ignoreUnknownKeys = true }

    val userPresets: Flow<List<UserPreset>> = store.data.map { p ->
        p[K.EQ_USER_PRESETS]?.let { runCatching { json.decodeFromString<List<UserPreset>>(it) }.getOrNull() } ?: emptyList()
    }.distinctUntilChanged()

    suspend fun saveUserPreset(preset: UserPreset) {
        val list = userPresets.first().filterNot { it.name == preset.name } + preset
        store.edit { it[K.EQ_USER_PRESETS] = json.encodeToString(list) }
    }

    suspend fun deleteUserPreset(name: String) {
        val list = userPresets.first().filterNot { it.name == name }
        store.edit { it[K.EQ_USER_PRESETS] = json.encodeToString(list) }
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(t: AppTheme) = store.edit { it[K.THEME] = t.name }
    suspend fun setVisualizerStyle(s: VisualizerStyle) = store.edit { it[K.VIS_STYLE] = s.name }
    suspend fun setCrossfade(sec: Int) = store.edit { it[K.CROSSFADE] = sec.coerceIn(0, MIX_MAX_SEC) }

    /** "Enganchar temas": encendido usa la duración elegida, apagado deja la mezcla en 0. */
    suspend fun setMixEnabled(on: Boolean) = store.edit {
        val len = (it[K.MIX_LENGTH] ?: 3).coerceIn(1, MIX_MAX_SEC)
        it[K.CROSSFADE] = if (on) len else 0
    }

    suspend fun setMixLength(sec: Int) = store.edit {
        val len = sec.coerceIn(1, MIX_MAX_SEC)
        it[K.MIX_LENGTH] = len
        if ((it[K.CROSSFADE] ?: 0) > 0) it[K.CROSSFADE] = len
    }
    suspend fun setGapless(v: Boolean) = store.edit { it[K.GAPLESS] = v }
    suspend fun setExcludedFolders(v: Set<String>) = store.edit { it[K.EXCLUDED] = v }
    suspend fun setMinDuration(sec: Int) = store.edit { it[K.MIN_DURATION] = sec.coerceIn(0, 300) }
    suspend fun setLockscreenPlayer(v: Boolean) = store.edit { it[K.LOCKSCREEN] = v }
    suspend fun setBottomBarStyle(s: BottomBarStyle) = store.edit { it[K.BOTTOM_BAR] = s.name }
    /** Guarda el nombre (vacío = sin nombre) y marca que ya no hay que preguntarlo. */
    suspend fun setUserName(name: String) = store.edit { it[K.USER_NAME] = name.trim().take(30); it[K.NAME_PROMPT_DONE] = true }
    suspend fun setAvatar(a: String) = store.edit { it[K.AVATAR] = a }
    suspend fun setBatterySaver(v: Boolean) = store.edit { it[K.BATTERY_SAVER] = v }
    suspend fun setVisualizerColors(c: VisualizerColors) = store.edit { it[K.VIS_COLORS] = c.name }
    suspend fun setVisualizerLayout(l: VisualizerLayout) = store.edit { it[K.VIS_LAYOUT] = l.name }
    suspend fun setLockscreenVisualizerLayout(l: VisualizerLayout) = store.edit { it[K.LOCK_VIS_LAYOUT] = l.name }
    suspend fun setLockscreenVisualizerStyle(s: VisualizerStyle) = store.edit { it[K.LOCK_VIS_STYLE] = s.name }
    suspend fun setCheckUpdatesOnStart(v: Boolean) = store.edit { it[K.CHECK_UPDATES] = v }
    suspend fun setOnboardingDone() = store.edit { it[K.ONBOARDING] = true }
    suspend fun setSort(sort: SongSort, desc: Boolean) = store.edit { it[K.SORT] = sort.name; it[K.SORT_DESC] = desc }
    suspend fun setSpeedPitch(speed: Float, pitch: Float) = store.edit {
        it[K.SPEED] = speed.coerceIn(0.5f, 2f); it[K.PITCH] = pitch.coerceIn(0.5f, 2f)
    }

    suspend fun updateEq(transform: (EqSettings) -> EqSettings) {
        val next = transform(eq.first())
        store.edit {
            it[K.EQ_ENABLED] = next.enabled
            if (next.presetName != null) it[K.EQ_PRESET] = next.presetName else it.remove(K.EQ_PRESET)
            it[K.EQ_BANDS] = next.bandLevels.joinToString(",")
            it[K.EQ_BASS] = next.bassBoost
            it[K.EQ_VIRT] = next.virtualizer
            it[K.EQ_LOUD] = next.loudnessGainMb
            it[K.EQ_AUTO_LEVEL] = next.autoLevel
        }
    }

    suspend fun saveResume(state: ResumeState) = store.edit {
        it[K.RESUME_IDS] = state.mediaIds.joinToString(",")
        it[K.RESUME_INDEX] = state.index
        it[K.RESUME_POS] = state.positionMs
    }

    suspend fun loadResume(): ResumeState? {
        val p = store.data.first()
        val ids = p[K.RESUME_IDS]?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        if (ids.isEmpty()) return null
        return ResumeState(ids, p[K.RESUME_INDEX] ?: 0, p[K.RESUME_POS] ?: 0L)
    }

    /** Modo repetir del reproductor (valores de Player.REPEAT_MODE_*). */
    suspend fun repeatMode(): Int = store.data.first()[K.REPEAT] ?: 0
    suspend fun setRepeatMode(mode: Int) = store.edit { it[K.REPEAT] = mode }

    /** Aleatorio: si está activo y el orden original de la cola, para poder des-mezclar. */
    suspend fun shuffleState(): Pair<Boolean, List<String>> {
        val p = store.data.first()
        val ids = p[K.UNSHUFFLED]?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        return (p[K.SHUFFLE] ?: false) to ids
    }

    suspend fun setShuffleState(on: Boolean, original: List<String>?) = store.edit {
        it[K.SHUFFLE] = on
        it[K.UNSHUFFLED] = original.orEmpty().joinToString(",")
    }

    suspend fun lastUpdateCheck(): Long = store.data.first()[K.LAST_UPDATE_CHECK] ?: 0L
    suspend fun setLastUpdateCheck(t: Long) = store.edit { it[K.LAST_UPDATE_CHECK] = t }
}
