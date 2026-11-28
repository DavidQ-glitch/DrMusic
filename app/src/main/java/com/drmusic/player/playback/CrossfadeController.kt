package com.drmusic.player.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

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
    private val crossfadeMs: () -> Long,
) {
    private var monitor: Job? = null
    private var fadeJob: Job? = null
    private var tail: ExoPlayer? = null

    val isFading: Boolean get() = fadeJob?.isActive == true

    /**
     * Vigila el final de la canción SOLO mientras suena música con crossfade activo.
     * En vez de revisar cada 0,1 s, duerme hasta cerca del momento del fundido (ahorra batería).
     * Llamar de nuevo al cambiar de canción, adelantar, pausar o cambiar el ajuste.
     */
    fun setActive(active: Boolean) {
        monitor?.cancel()
        monitor = null
        if (!active) return
        monitor = scope.launch {
            while (isActive) {
                val cf = crossfadeMs()
                if (cf <= 0 || !main.isPlaying) break
                if (!isFading && QueueOps.shouldStartCrossfade(
                        main.currentPosition, main.duration, cf,
                        main.hasNextMediaItem(), main.repeatMode == Player.REPEAT_MODE_ONE,
                    )
                ) beginFade(cf)
                delay(QueueOps.crossfadeCheckDelay(main.currentPosition, main.duration, cf))
            }
        }
    }

    private fun beginFade(durationMs: Long) {
        val item = main.currentMediaItem ?: return
        val position = main.currentPosition
        val aux = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, false) // sin foco propio: lo tiene el principal
            .build()
            .apply {
                setAudioSessionId(main.audioSessionId) // el ecualizador también aplica a la cola
                setMediaItem(item, position)
                volume = 1f
                prepare()
                play()
            }
        tail = aux
        main.volume = 0f
        main.seekToNextMediaItem()

        fadeJob = scope.launch {
            val start = System.currentTimeMillis()
            try {
                while (isActive) {
                    val t = ((System.currentTimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                    // Curva de potencia constante: sin "hueco" de volumen a mitad del fundido
                    aux.volume = cos(t * Math.PI / 2).toFloat()
                    main.volume = sin(t * Math.PI / 2).toFloat()
                    if (t >= 1f) break
                    delay(40)
                }
            } finally {
                finishFade()
            }
        }
    }

    /** Llamar si el usuario pausa o salta durante el fundido. */
    fun cancelFade() {
        fadeJob?.cancel()
        finishFade()
    }

    private fun finishFade() {
        tail?.release()
        tail = null
        main.volume = 1f
    }

    fun release() {
        monitor?.cancel()
        cancelFade()
    }
}
