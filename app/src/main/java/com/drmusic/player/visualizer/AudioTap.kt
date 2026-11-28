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

    override fun handleBuffer(buffer: ByteBuffer) {
        val buf = buffer.duplicate().order(ByteOrder.nativeOrder())
        var squares = 0.0
        var frames = 0
        var peak = 0f
        synchronized(ring) {
            when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    val frameBytes = 2 * channels
                    while (buf.remaining() >= frameBytes) {
                        var sum = 0f
                        for (c in 0 until channels) {
                            val v = buf.short / 32768f
                            sum += v
                            peak = maxOf(peak, kotlin.math.abs(v))
                        }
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
                        for (c in 0 until channels) {
                            val v = buf.float
                            sum += v
                            peak = maxOf(peak, kotlin.math.abs(v))
                        }
                        val m = sum / channels
                        ring[writePos] = m
                        writePos = (writePos + 1) % WINDOW
                        squares += m * m; frames++
                    }
                }
                else -> return // codificación no soportada para el visualizador
            }
        }
        if (frames > 0) updateLoudness(squares / frames, peak, frames)
        lastWriteNanos = System.nanoTime()
    }

    /** Potencia media (RMS²) con memoria de unos 3 s, para nivelar el volumen entre canciones. */
    @Volatile private var meanSquare = 0.0

    /** Pico (por canal, no la mezcla mono) con retención larga: recuerda los golpes fuertes. */
    @Volatile private var peakHold = 0f

    private fun updateLoudness(bufferMeanSquare: Double, bufferPeak: Float, frames: Int) {
        val alpha = kotlin.math.exp(-frames / (sampleRate * LOUDNESS_WINDOW_SEC))
        meanSquare = meanSquare * alpha + bufferMeanSquare * (1 - alpha)
        val decay = kotlin.math.exp(-frames / (sampleRate * PEAK_HOLD_SEC)).toFloat()
        peakHold = maxOf(bufferPeak, peakHold * decay)
    }

    /** Pico reciente en dBFS (0 = máximo digital). Sirve para no subir de más y saturar. */
    val peakDb: Float
        get() = (20 * kotlin.math.log10(peakHold.coerceAtLeast(1e-4f).toDouble())).toFloat()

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
        private const val PEAK_HOLD_SEC = 60.0
    }
}
