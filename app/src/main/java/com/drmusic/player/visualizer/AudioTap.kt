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
        synchronized(ring) {
            when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    val frameBytes = 2 * channels
                    while (buf.remaining() >= frameBytes) {
                        var sum = 0f
                        for (c in 0 until channels) sum += buf.short / 32768f
                        ring[writePos] = sum / channels
                        writePos = (writePos + 1) % WINDOW
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    val frameBytes = 4 * channels
                    while (buf.remaining() >= frameBytes) {
                        var sum = 0f
                        for (c in 0 until channels) sum += buf.float
                        ring[writePos] = sum / channels
                        writePos = (writePos + 1) % WINDOW
                    }
                }
                else -> return // codificación no soportada para el visualizador
            }
        }
        lastWriteNanos = System.nanoTime()
    }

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

    companion object { const val WINDOW = 2048 }
}
