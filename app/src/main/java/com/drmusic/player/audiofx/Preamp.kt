package com.drmusic.player.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import kotlin.math.roundToInt

/** Ganancia compartida del pre-amplificador (la fija AudioEffectsController). */
@Singleton
class PreampGain @Inject constructor() {
    @Volatile var linear: Float = 1f
        private set

    fun setDb(db: Float) {
        linear = if (db >= 0f) 1f else 10f.pow(db / 20f)
    }
}

/**
 * Atenúa el PCM dentro de ExoPlayer, antes de que el sistema aplique el ecualizador,
 * para dejarle margen a sus refuerzos. Con ganancia 1 copia las muestras tal cual.
 * Cada reproductor necesita su propia instancia (una por AudioSink).
 */
@UnstableApi
class PreampAudioProcessor(private val gain: PreampGain) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val g = gain.linear
        when {
            g >= 1f -> out.put(inputBuffer)
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT -> while (inputBuffer.remaining() >= 2) {
                out.putShort((inputBuffer.short * g).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            else -> while (inputBuffer.remaining() >= 4) out.putFloat(inputBuffer.float * g)
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }
}
