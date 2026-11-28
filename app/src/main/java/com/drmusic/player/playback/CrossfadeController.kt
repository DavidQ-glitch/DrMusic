package com.drmusic.player.playback

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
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
    private var tapAcquired = false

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
                // Se arranca un poco antes para tener lista la cola de la canción que termina
                if (!isFading && QueueOps.shouldStartCrossfade(
                        main.currentPosition, main.duration, cf + QueueOps.MIX_LEAD_MS,
                        main.hasNextMediaItem(), main.repeatMode == Player.REPEAT_MODE_ONE,
                    )
                ) beginFade(cf)
                delay(QueueOps.crossfadeCheckDelay(main.currentPosition, main.duration, cf + QueueOps.MIX_LEAD_MS))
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
    private fun beginFade(durationMs: Long) {
        val item = main.currentMediaItem ?: return
        if (item === attempted) return
        attempted = item
        val mixStart = main.duration - durationMs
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
        // Se mide el volumen de la canción que sale para igualarlo con la que entra
        if (!tapAcquired) { tap.acquire(); tapAcquired = true }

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
                // Relevo: la cola sigue sonando y el principal pasa a la siguiente canción
                val outDb = tap.fastRmsDb
                aux.volume = 1f
                main.volume = 0f
                ownSkip = true
                main.seekToNextMediaItem()
                Log.i(TAG, "mezclando: cola=${aux.currentPosition}")

                // La mezcla dura lo que le queda a la canción anterior (dentro de lo elegido)
                val remaining = (aux.duration - aux.currentPosition).takeIf { aux.duration > 0 } ?: durationMs
                val length = remaining.coerceIn(durationMs, durationMs + 1_000)
                val start = System.currentTimeMillis()
                var outGain = 1f
                var inGain = 1f
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - start
                    val t = (elapsed.toFloat() / length).coerceIn(0f, 1f)
                    // El medidor ya escucha solo a la canción nueva: se iguala el nivel de a poco
                    if (elapsed > LEVEL_AFTER_MS) {
                        val (o, i) = QueueOps.mixLevelGains(outDb, tap.fastRmsDb)
                        outGain += (o - outGain) * 0.15f
                        inGain += (i - inGain) * 0.15f
                    }
                    val (vo, vi) = QueueOps.mixVolumes(t, outGain, inGain)
                    aux.volume = vo
                    main.volume = vi
                    if (t >= 1f || aux.playbackState == Player.STATE_ENDED) break
                    delay(40)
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
        if (tapAcquired) { tap.release(); tapAcquired = false }
        tail?.release()
        tail = null
        main.volume = 1f
    }

    private companion object {
        /** Tiempo para que el medidor deje de escuchar la canción anterior. */
        const val LEVEL_AFTER_MS = 450L
        const val TAG = "DrMix"
    }

    fun release() {
        monitor?.cancel()
        cancelFade()
    }
}
