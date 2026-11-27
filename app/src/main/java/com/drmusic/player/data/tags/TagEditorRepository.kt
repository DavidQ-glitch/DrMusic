package com.drmusic.player.data.tags

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/** Edita título, artista, álbum y carátula de un MP3 escribiendo su etiqueta ID3. */
@Singleton
class TagEditorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
) {
    fun canEdit(song: Song): Boolean =
        song.fileName.endsWith(".mp3", ignoreCase = true) || song.path.endsWith(".mp3", ignoreCase = true)

    /** Reduce la imagen elegida a JPEG de como mucho 800 px (las carátulas enormes inflan el MP3). */
    suspend fun prepareCover(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: error("Imagen no válida")
        val scale = 800f / max(src.width, src.height)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        ByteArrayOutputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, out); out.toByteArray() }
    }

    /**
     * Escribe la etiqueta. Requiere que el sistema ya haya dado permiso de escritura sobre el archivo.
     * Antes de escribir comprueba que la etiqueta nueva sea legible y que el audio quede idéntico.
     */
    suspend fun save(song: Song, edit: Id3.Edit) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val original = resolver.openInputStream(song.uri)?.use { it.readBytes() } ?: error("No se pudo leer el archivo")
        val updated = Id3.rewrite(original, edit)

        // Verificación: etiqueta válida y mismo audio
        val newTag = Id3.parse(updated) ?: error("La etiqueta nueva no es válida")
        val oldAudio = original.size - (Id3.parse(original)?.size ?: 0)
        check(updated.size - newTag.size == oldAudio) { "El audio cambiaría: se cancela para no dañar el archivo" }

        resolver.openOutputStream(song.uri, "wt")?.use { it.write(updated) } ?: error("No se pudo escribir el archivo")

        // MediaStore: actualizar columnas (si el sistema lo permite) y volver a escanear el archivo
        runCatching {
            val values = ContentValues().apply {
                edit.title?.let { put(MediaStore.Audio.Media.TITLE, it) }
                edit.artist?.let { put(MediaStore.Audio.Media.ARTIST, it) }
                edit.album?.let { put(MediaStore.Audio.Media.ALBUM, it) }
            }
            if (values.size() > 0) resolver.update(song.uri, values, null, null)
        }
        if (song.path.isNotEmpty()) MediaScannerConnection.scanFile(context, arrayOf(song.path), arrayOf("audio/mpeg"), null)
        library.refresh()
    }
}
