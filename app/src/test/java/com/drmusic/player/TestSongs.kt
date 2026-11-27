package com.drmusic.player

import android.net.Uri
import com.drmusic.player.domain.Song

fun testSong(
    id: Long,
    title: String = "Song $id",
    artist: String = "Artist",
    album: String = "Album",
    albumId: Long = 1,
    durationMs: Long = 180_000,
    dateAdded: Long = id,
    folder: String = "/storage/emulated/0/Music",
    genre: String = "Pop",
    track: Int = id.toInt(),
) = Song(
    id = id, title = title, artist = artist, album = album, albumId = albumId, durationMs = durationMs,
    dateAddedSec = dateAdded, folder = folder, genre = genre, track = track, year = 2020,
    uri = Uri.parse("content://media/external/audio/media/$id"),
)
