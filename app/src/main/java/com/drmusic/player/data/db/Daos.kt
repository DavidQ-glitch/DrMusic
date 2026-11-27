package com.drmusic.player.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query(
        """
        SELECT p.id, p.name,
               (SELECT COUNT(*) FROM playlist_songs s WHERE s.playlist_id = p.id) AS song_count,
               (SELECT s.media_id FROM playlist_songs s WHERE s.playlist_id = p.id ORDER BY s.position LIMIT 1) AS first_media_id
        FROM playlists p ORDER BY p.updated_at DESC
        """,
    )
    fun observeSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: Long): Flow<PlaylistEntity?>

    @Query("SELECT media_id FROM playlist_songs WHERE playlist_id = :id ORDER BY position")
    fun observeMediaIds(id: Long): Flow<List<String>>

    @Query("SELECT media_id FROM playlist_songs WHERE playlist_id = :id ORDER BY position")
    suspend fun mediaIds(id: Long): List<String>

    @Insert
    suspend fun insert(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updated_at = :now WHERE id = :id")
    suspend fun rename(id: Long, name: String, now: Long)

    @Query("UPDATE playlists SET updated_at = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertSongs(rows: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :id")
    suspend fun clearSongs(id: Long)

    /** Reescribe la playlist completa con las posiciones 0..n-1. */
    @Transaction
    suspend fun replaceSongs(id: Long, mediaIds: List<String>, now: Long) {
        clearSongs(id)
        insertSongs(mediaIds.mapIndexed { i, m -> PlaylistSongEntity(playlistId = id, position = i, mediaId = m) })
        touch(id, now)
    }

    @Transaction
    suspend fun appendSongs(id: Long, newIds: List<String>, now: Long) {
        replaceSongs(id, mediaIds(id) + newIds, now)
    }

    @Transaction
    suspend fun move(id: Long, from: Int, to: Int, now: Long) {
        val list = mediaIds(id).toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        replaceSongs(id, list, now)
    }

    @Query("SELECT DISTINCT playlist_id FROM playlist_songs WHERE media_id = :mediaId")
    suspend fun playlistsContaining(mediaId: String): List<Long>

    /** Quita una canción de todas las playlists, reescribiendo posiciones. */
    @Transaction
    suspend fun removeMediaEverywhere(mediaId: String) {
        val now = System.currentTimeMillis()
        playlistsContaining(mediaId).forEach { id -> replaceSongs(id, mediaIds(id).filter { it != mediaId }, now) }
    }

    @Transaction
    suspend fun removeAt(id: Long, position: Int, now: Long) {
        val list = mediaIds(id).toMutableList()
        if (position !in list.indices) return
        list.removeAt(position)
        replaceSongs(id, list, now)
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT media_id FROM favorites ORDER BY added_at DESC")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE media_id = :mediaId)")
    fun observeIsFavorite(mediaId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE media_id = :mediaId)")
    suspend fun isFavorite(mediaId: String): Boolean

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun add(f: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE media_id = :mediaId")
    suspend fun remove(mediaId: String)

    @Transaction
    suspend fun toggle(mediaId: String, now: Long): Boolean {
        val fav = isFavorite(mediaId)
        if (fav) remove(mediaId) else add(FavoriteEntity(mediaId, now))
        return !fav
    }
}

@Dao
interface StatsDao {
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertStat(e: PlayStatEntity): Long

    @Query("UPDATE play_stats SET play_count = play_count + 1, last_played = :now WHERE media_id = :mediaId")
    suspend fun bump(mediaId: String, now: Long)

    /** Sin "ON CONFLICT DO UPDATE": el SQLite de Android 8–10 no lo soporta. */
    @Transaction
    suspend fun recordPlay(mediaId: String, now: Long) {
        if (insertStat(PlayStatEntity(mediaId, 1, now)) == -1L) bump(mediaId, now)
    }

    @Query("SELECT media_id FROM play_stats ORDER BY play_count DESC, last_played DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int): Flow<List<String>>

    /** Para "Tu resumen": cuántas veces se escuchó cada canción (no cambia el esquema). */
    @Query("SELECT media_id, play_count FROM play_stats ORDER BY play_count DESC")
    fun observeCounts(): Flow<List<MediaPlayCount>>

    @Query("SELECT media_id FROM play_stats ORDER BY last_played DESC LIMIT :limit")
    fun observeHistory(limit: Int): Flow<List<String>>

    @Query("DELETE FROM play_stats")
    suspend fun clear()

    @Query("DELETE FROM play_stats WHERE media_id = :mediaId")
    suspend fun forget(mediaId: String)
}
