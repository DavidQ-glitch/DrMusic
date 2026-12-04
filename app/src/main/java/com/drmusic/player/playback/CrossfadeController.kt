package com.drmusic.player.playback

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.drmusic.player.visualizer.AudioTap

/**
 * Crossfade con un segundo reproductor: al acercarse el final, la cola del tema actual
 * sigue sonando en un ExoPlayer auxiliar (que baja) mientras el principal salta al
 * siguiente tema (que sube). La MediaSession siempre ve un solo reproductor.
 */
@UnstableApi
class CrossfadeController(
    private val context: Context,
    private val main: ExoPlayer,
    private val audioAttributes: AudioAttributes,
    private val scope: CoroutineScope,
    private val tap: AudioTap,
    private val crossfadeMs: () -> Long,
) {
    /** Inicio y final reales (sin silencios) de las canciones, analizados por adelantado. */
    private val starts = HashMap<String, TrackStart>()
    private val ends = HashMap<String, TrackEnd>()
    private val scanning = HashSet<String>()

    /** Canción para la que ya se intentó la mezcla (evita reintentar en bucle si falla). */
    private var attempted: MediaItem? = null
    private var monitor: Job? = null
    private var fadeJob: Job? = null
    private var tail: ExoPlayer? = null

    /** true desde que se empieza a preparar la mezcla hasta que termina. */
    val isFading: Boolean get() = fadeJob?.isActive == true

    /** Marca el salto a la siguiente canción que hace la propia mezcla (no es un salto manual). */
    private var ownSkip = false

    /** El servicio pregunta esto al cambiar de canción: si el salto lo hizo la mezcla, no la cancela. */
    fun consumeOwnSkip(): Boolean = ownSkip.also { ownSkip = false }

    /**
     * Vigila el final de la canción SOLO mientras suena música con la mezcla activa.
     * En vez de revisar cada 0,1 s, duerme hasta cerca del momento de mezclar (ahorra batería).
     * Llamar de nuevo al cambiar de canción, adelantar, pausar o cambiar el ajuste.
     */
    fun setActive(active: Boolean) {
        monitor?.cancel()
        monitor = null
        attempted = null
        if (!active) return
        monitor = scope.launch {
            while (isActive) {
                val cf = crossfadeMs()
                if (cf <= 0 || !main.isPlaying) break
                analyzeAround(cf)
                val end = realEnd()
                // Se arranca un poco antes para tener lista la cola de la canción que termina
                if (!isFading && QueueOps.shouldStartCrossfade(
                        main.currentPosition, end, cf + QueueOps.MIX_LEAD_MS,
                        main.hasNextMediaItem(), main.repeatMode == Player.REPEAT_MODE_ONE,
                    )
                ) beginFade(cf, end)
                delay(QueueOps.crossfadeCheckDelay(main.currentPosition, end, cf + QueueOps.MIX_LEAD_MS))
            }
        }
    }

    /** Dónde termina de verdad la música de la canción actual (si ya se analizó). */
    private fun realEnd(): Long {
        val dur = main.duration
        val id = main.currentMediaItem?.mediaId ?: return dur
        return ends[id]?.contentEndMs?.takeIf { it in 1..dur } ?: dur
    }

    private fun nextItem(): MediaItem? =
        main.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let { main.getMediaItemAt(it) }

    /** Analiza en segundo plano el final de la canción actual y el comienzo de la siguiente. */
    private fun analyzeAround(cf: Long) {
        if (ends.size > 200) { ends.clear(); starts.clear() }
        val cur = main.currentMediaItem
        val dur = main.duration
        val curUri = cur?.localConfiguration?.uri
        if (cur != null && curUri != null && dur > 0 && cur.mediaId !in ends && scanning.add("e" + cur.mediaId)) {
            scope.launch {
                val from = (dur - SCAN_END_MS).coerceAtLeast(0)
                val db = withContext(Dispatchers.IO) { TrackEdgeScanner.levels(context, curUri, from, dur - from) }
                ends[cur.mediaId] = db?.let { EdgeMath.end(it, from, cf, dur) } ?: TrackEnd(dur, -99f)
                Log.i(TAG, "final real: ${ends[cur.mediaId]} (archivo=$dur)")
            }
        }
        val next = nextItem()
        val nextUri = next?.localConfiguration?.uri
        if (next != null && nextUri != null && next.mediaId !in starts && scanning.add("s" + next.mediaId)) {
            scope.launch {
                val db = withContext(Dispatchers.IO) { TrackEdgeScanner.levels(context, nextUri, 0, SCAN_START_MS) }
                starts[next.mediaId] = db?.let { EdgeMath.start(it) } ?: TrackStart(0, -99f)
                Log.i(TAG, "comienzo real de la siguiente: ${starts[next.mediaId]}")
            }
        }
    }

    /**
     * 1) Con varios segundos de anticipación, prepara en un reproductor auxiliar (en silencio y
     *    en pausa) el tramo final de la canción actual, desde el punto donde empieza la mezcla.
     * 2) Un instante antes de ese punto lo pone a sonar en silencio y espera a que el audio
     *    realmente avance (así no queda ningún hueco).
     * 3) Relevo: la cola suena por el auxiliar y el principal pasa a la siguiente canción;
     *    las dos suenan juntas, una baja y la otra sube.
     * Si algo falla, no se toca nada: la canción termina de forma normal.
     */
    private fun beginFade(durationMs: Long, endMs: Long) {
        val item = main.currentMediaItem ?: return
        if (item === attempted) return
        attempted = item
        val mixStart = endMs - durationMs
        if (mixStart <= main.currentPosition) return
        Log.i(TAG, "preparar: pos=${main.currentPosition} dur=${main.duration} mezcla=$durationMs desde=$mixStart")
        val aux = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, false) // sin foco propio: lo tiene el principal
            .build()
            .apply {
                setAudioSessionId(main.audioSessionId) // el ecualizador también aplica a la cola
                volume = 0f
                setMediaItem(item, mixStart)
                playWhenReady = false
                prepare()
            }
        tail = aux
        tap.mixing = true // el nivelador automático no corrige mientras se mezcla

        fadeJob = scope.launch {
            try {
                fun mainLeft() = main.currentMediaItem != item
                // Esperar a que la cola esté lista (hay varios segundos de margen)
                while (isActive && aux.playbackState != Player.STATE_READY) {
                    if (aux.playerError != null) { Log.w(TAG, "cola con error", aux.playerError); return@launch }
                    if (mainLeft() || main.currentPosition > mixStart - QueueOps.MIX_AUX_LATENCY_MS) {
                        Log.w(TAG, "la cola no estuvo lista a tiempo"); return@launch
                    }
                    delay(20)
                }
                // Esperar al punto de la mezcla (un poco antes, por la demora en empezar a sonar)
                while (isActive && main.currentPosition < mixStart - QueueOps.MIX_AUX_LATENCY_MS) {
                    if (mainLeft()) return@launch
                    delay(10)
                }
                aux.play() // suena en silencio hasta el relevo
                val playDeadline = System.currentTimeMillis() + QueueOps.MIX_START_TIMEOUT_MS
                while (isActive && !(aux.isPlaying && aux.currentPosition >= mixStart + 20)) {
                    if (mainLeft() || System.currentTimeMillis() > playDeadline) {
                        Log.w(TAG, "la cola no empezó a sonar"); return@launch
                    }
                    delay(5)
                }
                // Relevo: la cola sigue sonando y el principal pasa a la siguiente canción,
                // directo a donde empieza su música (sin el silencio inicial)
                val nextIndex = main.nextMediaItemIndex
                if (nextIndex == C.INDEX_UNSET) return@launch
                val next = main.getMediaItemAt(nextIndex)
                val nextStart = starts[next.mediaId]
                val outEnd = ends[item.mediaId]
                // Volúmenes medidos ANTES de mezclar: el ajuste queda fijo (no sube y baja en el medio)
                val (outGain, inGain) = QueueOps.mixLevelGains(outEnd?.levelDb ?: -99f, nextStart?.levelDb ?: -99f)
                aux.volume = 1f
                main.volume = 0f
                ownSkip = true
                main.seekTo(nextIndex, nextStart?.contentStartMs ?: 0L)
                Log.i(TAG, "mezclando: cola=${aux.currentPosition} siguiente desde=${nextStart?.contentStartMs} ajuste=($outGain, $inGain)")

                val start = System.currentTimeMillis()
                while (isActive) {
                    val t = ((System.currentTimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                    val (vo, vi) = QueueOps.mixVolumes(t, outGain, inGain)
                    if (aux.playbackState != Player.STATE_ENDED) aux.volume = vo
                    main.volume = vi
                    if (t >= 1f) break
                    delay(30)
                }
                Log.i(TAG, "mezcla terminada")
            } finally {
                ownSkip = false
                finishFade()
            }
        }
    }

    /** Llamar si el usuario pausa o salta durante la mezcla. */
    fun cancelFade() {
        fadeJob?.cancel()
        fadeJob = null
        finishFade()
    }

    private fun finishFade() {
        tap.mixing = false
        tail?.release()
        tail = null
        main.volume = 1f
    }

    private companion object {
        /** Tramo final que se analiza para encontrar dónde termina la música. */
        const val SCAN_END_MS = 15_000L
        /** Tramo inicial que se analiza en la canción siguiente. */
        const val SCAN_START_MS = 6_000L
        const val TAG = "DrMix"
    }

    fun release() {
        monitor?.cancel()
        cancelFade()
    }
}
