package com.drmusic.player.data.lyrics

import android.content.Context
import android.net.Uri
import com.drmusic.player.data.tags.Id3
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Busca la letra de una canción, sin internet, en este orden:
 * 1) una .lrc importada por el usuario, 2) un .lrc con el mismo nombre junto al MP3,
 * 3) la letra embebida en la etiqueta ID3 (USLT).
 */
@Singleton
class LyricsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val cache = ConcurrentHashMap<Long, Lyrics>()
    private val misses = ConcurrentHashMap.newKeySet<Long>()
    private val importedDir get() = File(context.filesDir, "lyrics").apply { mkdirs() }

    suspend fun load(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        cache[song.id]?.let { return@withContext it }
        if (song.id in misses) return@withContext null
        val found = imported(song) ?: sidecar(song) ?: embedded(song)
        if (found != null) cache[song.id] = found else misses += song.id
        found
    }

    private fun imported(song: Song): Lyrics? =
        File(importedDir, "${song.id}.lrc").takeIf { it.exists() }
            ?.let { runCatching { Lrc.parse(it.readText(), Lyrics.Source.IMPORTED) }.getOrNull() }

    /** .lrc junto al MP3 (en Android 13+ solo se puede leer si el sistema lo permite). */
    private fun sidecar(song: Song): Lyrics? {
        if (song.path.isEmpty()) return null
        val lrc = File(song.path.substringBeforeLast('.') + ".lrc")
        return runCatching { if (lrc.canRead()) Lrc.parse(lrc.readText(), Lyrics.Source.LRC_FILE) else null }.getOrNull()
    }

    /** Lee solo la etiqueta ID3 del principio del archivo y extrae USLT. */
    private fun embedded(song: Song): Lyrics? = runCatching {
        context.contentResolver.openInputStream(song.uri)?.use { input ->
            val header = ByteArray(10)
            if (input.read(header) != 10) return@use null
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return@use null
            val size = ((header[6].toInt() and 0x7f) shl 21) or ((header[7].toInt() and 0x7f) shl 14) or
                ((header[8].toInt() and 0x7f) shl 7) or (header[9].toInt() and 0x7f)
            if (size <= 0 || size > MAX_TAG) return@use null
            val body = ByteArray(size)
            var read = 0
            while (read < size) {
                val n = input.read(body, read, size - read)
                if (n < 0) break
                read += n
            }
            val tag = Id3.parse(header + body.copyOf(read)) ?: return@use null
            Id3.lyrics(tag)?.let { Lrc.parse(it, Lyrics.Source.EMBEDDED) }
        }
    }.getOrNull()

    /** Copia un .lrc elegido por el usuario y lo asocia a la canción. */
    suspend fun import(song: Song, source: Uri): Lyrics? = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().decodeToString() } ?: return@withContext null
        val parsed = Lrc.parse(text, Lyrics.Source.IMPORTED) ?: return@withContext null
        File(importedDir, "${song.id}.lrc").writeText(text)
        cache[song.id] = parsed
        misses -= song.id
        parsed
    }

    fun removeImported(song: Song) {
        File(importedDir, "${song.id}.lrc").delete()
        cache.remove(song.id)
        misses.remove(song.id)
    }

    /** Para la copia de seguridad: todas las letras importadas (id de canción → texto). */
    fun importedFiles(): Map<Long, String> =
        importedDir.listFiles().orEmpty().mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { it to f.readText() } }.toMap()

    fun restoreImported(songId: Long, text: String) {
        File(importedDir, "$songId.lrc").writeText(text)
        cache.remove(songId); misses.remove(songId)
    }

    private companion object { const val MAX_TAG = 16 * 1024 * 1024 }
}
