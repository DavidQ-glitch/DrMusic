package com.drmusic.player.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "playlist_songs",
    foreignKeys = [ForeignKey(PlaylistEntity::class, ["id"], ["playlist_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("playlist_id", "position")],
)
data class PlaylistSongEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    val position: Int,
    @ColumnInfo(name = "media_id") val mediaId: String,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: String,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

/** Contador de reproducciones + última vez (alimenta "Más escuchadas" e "Historial"). */
@Entity(tableName = "play_stats", indices = [Index("last_played")])
data class PlayStatEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: String,
    @ColumnInfo(name = "play_count") val playCount: Int,
    @ColumnInfo(name = "last_played") val lastPlayed: Long,
)

data class MediaPlayCount(
    @ColumnInfo(name = "media_id") val mediaId: String,
    @ColumnInfo(name = "play_count") val playCount: Int,
)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "song_count") val songCount: Int,
    @ColumnInfo(name = "first_media_id") val firstMediaId: String?,
)
