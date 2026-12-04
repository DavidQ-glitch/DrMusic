package com.drmusic.player.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.max

/** Dónde empieza y termina de verdad la música de un archivo (sin los silencios) y qué tan fuerte suena ahí. */
data class TrackStart(val contentStartMs: Long, val levelDb: Float)
data class TrackEnd(val contentEndMs: Long, val levelDb: Float)

/** Cálculos sobre el nivel (dB) de ventanas consecutivas de audio. Sin Android: se prueba en tests. */
object EdgeMath {
    const val WINDOW_MS = 50
    /** Por debajo de esto se considera silencio (o el final apagado de una canción). */
    const val END_SILENCE_DB = -42f
    /** Para el comienzo se usa un umbral más bajo: no saltear intros suaves. */
    const val START_SILENCE_DB = -50f
    /** Nunca se saltea más que esto del comienzo de una canción. */
    const val MAX_START_SKIP_MS = 3_000L

    /** Fin de la última ventana con sonido; null si todo es silencio. */
    fun lastSoundEndMs(db: FloatArray, offsetMs: Long): Long? {
        for (i in db.indices.reversed()) if (db[i] > END_SILENCE_DB) return offsetMs + (i + 1L) * WINDOW_MS
        return null
    }

    /** Comienzo de la primera ventana con sonido (con tope). */
    fun firstSoundMs(db: FloatArray): Long {
        val i = db.indexOfFirst { it > START_SILENCE_DB }
        return if (i < 0) 0L else (i.toLong() * WINDOW_MS).coerceAtMost(MAX_START_SKIP_MS)
    }

    /** Nivel promedio (en potencia) de las ventanas [from, to). */
    fun averageDb(db: FloatArray, from: Int, to: Int): Float {
        val a = from.coerceIn(0, db.size)
        val b = to.coerceIn(a, db.size)
        if (b == a) return -99f
        var sum = 0.0
        for (i in a until b) sum += Math.pow(10.0, db[i] / 10.0)
        return (10 * log10(max(sum / (b - a), 1e-10))).toFloat()
    }

    fun start(db: FloatArray): TrackStart {
        val s = firstSoundMs(db)
        val from = (s / WINDOW_MS).toInt()
        return TrackStart(s, averageDb(db, from, from + 3_000 / WINDOW_MS))
    }

    fun end(db: FloatArray, offsetMs: Long, mixMs: Long, fallbackEndMs: Long): TrackEnd {
        val e = lastSoundEndMs(db, offsetMs) ?: fallbackEndMs
        val to = ((e - offsetMs) / WINDOW_MS).toInt()
        return TrackEnd(e, averageDb(db, to - (mixMs / WINDOW_MS).toInt(), to))
    }
}

/**
 * Decodifica un tramo del archivo (sin reproducirlo) y mide el nivel cada 50 ms.
 * Se usa para saber dónde termina la música de la canción que suena y dónde empieza la siguiente.
 */
object TrackEdgeScanner {

    /** Niveles (dB) del tramo [fromMs, fromMs + lengthMs). */
    fun levels(context: Context, uri: Uri, fromMs: Long, lengthMs: Long): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            extractor.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()

            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var float = false
            val windows = (lengthMs / EdgeMath.WINDOW_MS).toInt()
            val power = DoubleArray(windows)
            val count = IntArray(windows)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val endUs = (fromMs + lengthMs) * 1000
            val deadline = System.currentTimeMillis() + 4_000

            while (System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0 || extractor.sampleTime > endUs) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (o >= 0) {
                    val out = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    out.position(info.offset); out.limit(info.offset + info.size)
                    val frameStep = 1_000_000.0 / rate
                    var frameIndex = 0L
                    val bytes = if (float) 4 else 2
                    while (out.remaining() >= bytes * channels) {
                        var m = 0f
                        for (c in 0 until channels) m += if (float) out.float else out.short / 32768f
                        m /= channels
                        val us = info.presentationTimeUs + (frameIndex * frameStep).toLong()
                        val w = ((us / 1000 - fromMs) / EdgeMath.WINDOW_MS).toInt()
                        if (w in 0 until windows) { power[w] += (m * m).toDouble(); count[w]++ }
                        frameIndex++
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return FloatArray(windows) { w ->
                if (count[w] == 0) -99f else (10 * log10(max(power[w] / count[w], 1e-10))).toFloat()
            }
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
