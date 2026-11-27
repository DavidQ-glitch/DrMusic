package com.drmusic.player.domain

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val folder: String,
    val genre: String,
    val track: Int,
    val year: Int,
    val uri: Uri,
    /** Ruta completa del archivo si se conoce (para exportar/importar .m3u). */
    val path: String = "",
    val fileName: String = "",
) {
    val mediaId: String get() = id.toString()
}

@Immutable
data class Album(val id: Long, val title: String, val artist: String, val year: Int, val songs: List<Song>) {
    val coverSong: Song get() = songs.first()
}

@Immutable
data class Artist(val name: String, val songs: List<Song>) {
    val albumCount: Int get() = songs.distinctBy { it.albumId }.size
}

@Immutable
data class Folder(val path: String, val songs: List<Song>) {
    val name: String get() = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }
}

@Immutable
data class Genre(val name: String, val songs: List<Song>)
