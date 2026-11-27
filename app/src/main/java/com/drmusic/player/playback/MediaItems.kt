package com.drmusic.player.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.drmusic.player.domain.Song

fun Song.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(artist)
                .setGenre(genre)
                .setTrackNumber(track)
                .setDurationMs(durationMs)
                // La carátula embebida se obtiene de la propia canción (ver ArtworkBitmapLoader)
                .setArtworkUri(uri)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()
