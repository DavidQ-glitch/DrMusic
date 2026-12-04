package com.drmusic.player.visualizer

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recibe el PCM que ExoPlayer envía a la salida (vía TeeAudioProcessor) y guarda
 * las últimas [WINDOW] muestras en mono. No requiere el permiso RECORD_AUDIO.
 */
@UnstableApi
@Singleton
class AudioTap @Inject constructor() : TeeAudioProcessor.AudioBufferSink {

    private val ring = FloatArray(WINDOW)
    private var writePos = 0
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT
    @Volatile var sampleRate: Int = 44_100
        private set
    @Volatile var lastWriteNanos: Long = 0L
        private set

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        synchronized(ring) {
            sampleRate = sampleRateHz
            channels = channelCount.coerceAtLeast(1)
            this.encoding = encoding
            ring.fill(0f)
            writePos = 0
        }
    }

    /** Cuántos lo están usando (visualizadores en pantalla, nivelador). Con 0 no procesa nada. */
    private val users = java.util.concurrent.atomic.AtomicInteger(0)

    /** true mientras "Enganchar temas" mezcla dos canciones: el nivelador automático espera. */
    @Volatile var mixing: Boolean = false
    fun acquire() { users.incrementAndGet() }
    fun release() { users.updateAndGet { (it - 1).coerceAtLeast(0) } }

    override fun handleBuffer(buffer: ByteBuffer) {
        // Ahorro de batería: si nadie mira el visualizador ni usa el nivelador, no hay nada que calcular
        if (users.get() == 0) return
        val buf = buffer.duplicate().order(ByteOrder.nativeOrder())
        var squares = 0.0
        var frames = 0
        synchronized(ring) {
            when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    val frameBytes = 2 * channels
                    while (buf.remaining() >= frameBytes) {
                        var sum = 0f
                        for (c in 0 until channels) sum += buf.short / 32768f
                        val m = sum / channels
                        ring[writePos] = m
                        writePos = (writePos + 1) % WINDOW
                        squares += m * m; frames++
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    val frameBytes = 4 * channels
                    while (buf.remaining() >= frameBytes) {
                        var sum = 0f
                        for (c in 0 until channels) sum += buf.float
                        val m = sum / channels
                        ring[writePos] = m
                        writePos = (writePos + 1) % WINDOW
                        squares += m * m; frames++
                    }
                }
                else -> return // codificación no soportada para el visualizador
            }
        }
        if (frames > 0) updateLoudness(squares / frames, frames)
        lastWriteNanos = System.nanoTime()
    }

    /** Potencia media (RMS²) con memoria de unos 3 s, para nivelar el volumen entre canciones. */
    @Volatile private var meanSquare = 0.0

    /** Igual que [meanSquare] pero con memoria corta (~0,4 s): sigue rápido a la canción nueva en una mezcla. */
    @Volatile private var fastMeanSquare = 0.0

    private fun updateLoudness(bufferMeanSquare: Double, frames: Int) {
        val alpha = kotlin.math.exp(-frames / (sampleRate * LOUDNESS_WINDOW_SEC))
        meanSquare = meanSquare * alpha + bufferMeanSquare * (1 - alpha)
        val fast = kotlin.math.exp(-frames / (sampleRate * FAST_WINDOW_SEC))
        fastMeanSquare = fastMeanSquare * fast + bufferMeanSquare * (1 - fast)
    }

    /** Nivel reciente (≈ 0,4 s) en dBFS RMS. */
    val fastRmsDb: Float
        get() = (10 * kotlin.math.log10(fastMeanSquare.coerceAtLeast(1e-6))).toFloat()

    /** Nivel actual en dBFS RMS (≈ -60 en silencio, -10 en música muy fuerte). */
    val rmsDb: Float
        get() = (10 * kotlin.math.log10(meanSquare.coerceAtLeast(1e-6))).toFloat()

    /** Copia las últimas [out].size muestras (orden cronológico) en [out]. */
    fun snapshot(out: FloatArray) {
        synchronized(ring) {
            val n = out.size.coerceAtMost(WINDOW)
            var src = (writePos - n + WINDOW) % WINDOW
            for (i in 0 until n) {
                out[i] = ring[src]
                src = (src + 1) % WINDOW
            }
        }
    }

    companion object {
        const val WINDOW = 2048
        private const val LOUDNESS_WINDOW_SEC = 3.0
        private const val FAST_WINDOW_SEC = 0.4
    }
}
