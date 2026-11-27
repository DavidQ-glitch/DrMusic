package com.drmusic.player.data.media

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Lee todos los audios de MediaStore en una sola consulta. */
@Singleton
class MediaStoreScanner @Inject constructor(@ApplicationContext private val context: Context) {

    private val collection =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    @Suppress("DEPRECATION")
    fun scan(): List<Song> {
        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val unknownGenre = context.getString(R.string.unknown_genre)
        val hasGenreColumn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(MediaStore.Audio.Media.RELATIVE_PATH)
            if (hasGenreColumn) add(MediaStore.Audio.Media.GENRE)
        }.toTypedArray()

        // Música + cualquier MP3 (p. ej. descargas que el escáner no marcó como música)
        val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} = 'audio/mpeg')" +
            " AND ${MediaStore.Audio.Media.DURATION} > 0"

        val genresById = if (hasGenreColumn) emptyMap() else legacyGenres()
        val out = ArrayList<Song>(2048)

        context.contentResolver.query(collection, projection, selection, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDuration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val iData = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iRel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH) else -1
            val iGenre = if (hasGenreColumn) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1

            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val data = if (iData >= 0) c.getString(iData) else null
                val folder = data?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }
                    ?: (if (iRel >= 0) c.getString(iRel) else null)?.trimEnd('/')
                    ?: ""
                val rawTitle = c.getString(iTitle)
                out += Song(
                    id = id,
                    title = rawTitle?.takeIf { it.isNotBlank() } ?: c.getString(iName).orEmpty().substringBeforeLast('.'),
                    artist = c.getString(iArtist).clean() ?: unknownArtist,
                    album = c.getString(iAlbum).clean() ?: unknownAlbum,
                    albumId = c.getLong(iAlbumId),
                    durationMs = c.getLong(iDuration),
                    dateAddedSec = c.getLong(iDate),
                    folder = folder,
                    genre = (if (iGenre >= 0) c.getString(iGenre) else genresById[id]).clean() ?: unknownGenre,
                    track = c.getInt(iTrack) % 1000, // MediaStore codifica disco*1000 + pista
                    year = c.getInt(iYear),
                    uri = ContentUris.withAppendedId(collection, id),
                    path = data.orEmpty(),
                    fileName = c.getString(iName).orEmpty(),
                )
            }
        }
        return out
    }

    /** API < 30: no hay columna GENRE, se arma el mapa id → género desde la tabla de géneros. */
    @Suppress("DEPRECATION")
    private fun legacyGenres(): Map<Long, String> {
        val map = HashMap<Long, String>()
        val resolver = context.contentResolver
        resolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null,
        )?.use { g ->
            while (g.moveToNext()) {
                val genreId = g.getLong(0)
                val name = g.getString(1) ?: continue
                resolver.query(
                    MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID), null, null, null,
                )?.use { m -> while (m.moveToNext()) map[m.getLong(0)] = name }
            }
        }
        return map
    }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
}
