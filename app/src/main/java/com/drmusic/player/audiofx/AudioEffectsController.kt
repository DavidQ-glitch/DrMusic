package com.drmusic.player.audiofx

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.drmusic.player.data.prefs.EqSettings
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.di.AppScope
import com.drmusic.player.visualizer.AudioTap
import kotlinx.coroutines.delay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que soporta el dispositivo. Las bandas y su rango los define cada teléfono. */
data class EqCapabilities(
    val available: Boolean = false,
    val centersHz: List<Float> = emptyList(),
    val minMb: Int = -1500,
    val maxMb: Int = 1500,
    val systemPresets: List<String> = emptyList(),
    val bassBoost: Boolean = false,
    val virtualizer: Boolean = false,
    val loudness: Boolean = false,
)

/**
 * Engancha Equalizer, BassBoost, Virtualizer y LoudnessEnhancer al audioSessionId de
 * ExoPlayer y les aplica el estado guardado en DataStore.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Singleton
@Suppress("DEPRECATION") // Virtualizer: deprecado en API 37 a favor de Spatializer, sigue funcionando
class AudioEffectsController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    @AppScope private val scope: CoroutineScope,
    private val tap: AudioTap,
    private val preamp: PreampGain,
) {
    private var sessionId = 0
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null
    private var current = EqSettings()

    private val _caps = MutableStateFlow(EqCapabilities())
    val capabilities: StateFlow<EqCapabilities> = _caps.asStateFlow()

    init {
        scope.launch(Dispatchers.Main) { settings.eq.collect { current = it; applyAll(it) } }
        probe()
        startLeveler()
    }

    /** Lee las capacidades con una sesión temporal (antes de que haya reproducción). */
    private fun probe() {
        val am = context.getSystemService(AudioManager::class.java)
        val tmp = am.generateAudioSessionId()
        try {
            val e = Equalizer(0, tmp)
            readCaps(e)
            e.release()
        } catch (t: Throwable) {
            Log.w(TAG, "Equalizer no disponible", t)
        }
    }

    private fun readCaps(e: Equalizer) {
        val range = e.bandLevelRange
        _caps.value = EqCapabilities(
            available = true,
            centersHz = (0 until e.numberOfBands).map { e.getCenterFreq(it.toShort()) / 1000f },
            minMb = range[0].toInt(),
            maxMb = range[1].toInt(),
            systemPresets = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) },
            bassBoost = isSupported(BassBoost.EFFECT_TYPE_BASS_BOOST),
            virtualizer = isSupported(Virtualizer.EFFECT_TYPE_VIRTUALIZER),
            loudness = isSupported(LoudnessEnhancer.EFFECT_TYPE_LOUDNESS_ENHANCER),
        )
    }

    private fun isSupported(type: java.util.UUID): Boolean =
        android.media.audiofx.AudioEffect.queryEffects()?.any { it.type == type } == true

    fun attach(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == sessionId) return
        release()
        sessionId = audioSessionId
        eq = runCatching { Equalizer(0, audioSessionId) }.onFailure { Log.w(TAG, "EQ", it) }.getOrNull()
        bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virt = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        loud = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        eq?.let { readCaps(it) }
        applyAll(current)
    }

    /** Niveles de un preset del sistema (milibelios por banda). */
    fun systemPresetLevels(index: Int): List<Int>? {
        val e = eq ?: return null
        return runCatching {
            e.usePreset(index.toShort())
            (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() }
        }.getOrNull()
    }

    /** Aplica sin persistir (vista previa en vivo mientras se arrastra). */
    fun preview(s: EqSettings) = applyAll(s)

    private fun applyAll(s: EqSettings) {
        runCatching {
            eq?.let { e ->
                e.enabled = s.enabled
                if (s.enabled) s.bandLevels.forEachIndexed { i, mb ->
                    if (i < e.numberOfBands) e.setBandLevel(i.toShort(), mb.toShort())
                }
            }
        }.onFailure { Log.w(TAG, "aplicar EQ", it) }
        runCatching {
            bass?.let { b -> b.enabled = s.enabled && s.bassBoost > 0; if (b.strengthSupported) b.setStrength(s.bassBoost.toShort()) }
        }
        runCatching {
            virt?.let { v -> v.enabled = s.enabled && s.virtualizer > 0; if (v.strengthSupported) v.setStrength(s.virtualizer.toShort()) }
        }
        // Margen para los refuerzos del ecualizador: se atenúa antes, en ExoPlayer
        preamp.setDb(if (s.protectClipping) AutoLeveler.eqPreampDb(s.enabled, s.bandLevels, s.bassBoost) else 0f)
        applyLoudness(s)
    }

    private var appliedMb = -1

    /**
     * Volumen extra + nivelador automático. Funcionan aunque el ecualizador esté apagado,
     * porque subir canciones bajas no depende de ecualizar. Con "Priorizar calidad" la
     * ganancia nunca pasa del margen de picos de la canción, así el limitador de
     * LoudnessEnhancer no tiene que aplastar la señal (eso era lo que distorsionaba).
     */
    private fun applyLoudness(s: EqSettings) {
        val totalDb = AutoLeveler.totalGainDb(
            manualGainDb = s.loudnessGainMb / 100f,
            autoGainDb = if (s.autoLevel) autoGainDb else 0f,
            peakDb = tap.peakDb,
            protect = s.protectClipping,
            maxDb = MAX_TOTAL_MB / 100f,
        )
        // Pasos de 0.5 dB para no reconfigurar el efecto en cada tick por cambios mínimos
        val totalMb = ((totalDb * 2).toInt() * 50)
        if (totalMb == appliedMb) return
        runCatching {
            loud?.let { l -> l.setTargetGain(totalMb); l.enabled = totalMb > 0; appliedMb = totalMb }
        }
    }

    /** Ganancia actual del nivelador automático, en dB. */
    @Volatile var autoGainDb = 0f
        private set

    private fun startLeveler() {
        scope.launch(Dispatchers.Main) {
            while (true) {
                delay(LEVELER_TICK_MS)
                val s = current
                if (loud == null) continue
                if (!s.autoLevel) {
                    autoGainDb = 0f
                    // El volumen extra también sigue el margen de picos de cada canción
                    if (s.protectClipping && s.loudnessGainMb > 0) applyLoudness(s)
                    continue
                }
                // Solo con audio sonando: si no llegó PCM hace rato, se mantiene la ganancia
                if (System.nanoTime() - tap.lastWriteNanos > 600_000_000L) continue
                val manualDb = if (s.protectClipping) s.loudnessGainMb / 100f else 0f
                val peakDb = if (s.protectClipping) tap.peakDb else -60f
                autoGainDb = AutoLeveler.next(autoGainDb, tap.rmsDb, peakDb, manualDb)
                applyLoudness(s)
            }
        }
    }

    fun release() {
        listOf(eq, bass, virt, loud).forEach { runCatching { it?.release() } }
        eq = null; bass = null; virt = null; loud = null
        sessionId = 0
        appliedMb = -1
    }

    private companion object {
        const val TAG = "AudioEffects"
        const val LEVELER_TICK_MS = 400L
        /** Tope de volumen extra + nivelador: 18 dB. */
        const val MAX_TOTAL_MB = 1800
    }
}
