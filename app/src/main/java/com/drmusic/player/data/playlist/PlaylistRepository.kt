package com.drmusic.player.data.playlist

import android.content.Context
import android.net.Uri
import com.drmusic.player.data.db.FavoriteDao
import com.drmusic.player.data.db.PlaylistDao
import com.drmusic.player.data.db.PlaylistEntity
import com.drmusic.player.data.db.PlaylistSummary
import com.drmusic.player.data.db.StatsDao
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.di.AppScope
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Listas automáticas (ids negativos para no chocar con las de Room). */
enum class SmartList(val id: Long) {
    FAVORITES(-1), MOST_PLAYED(-2), RECENTLY_ADDED(-3), HISTORY(-4);
    companion object { fun of(id: Long) = entries.firstOrNull { it.id == id } }
}

data class PlaylistInfo(val id: Long, val name: String, val songCount: Int, val cover: Song?)

@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlists: PlaylistDao,
    private val favorites: FavoriteDao,
    private val stats: StatsDao,
    private val library: LibraryRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private val now get() = System.currentTimeMillis()

    private fun Flow<List<String>>.toSongs(): Flow<List<Song>> =
        combine(this, library.songs) { ids, songs ->
            val map = songs.associateBy { it.mediaId }
            ids.mapNotNull { map[it] } // ignora archivos que ya no existen
        }

    val summaries: Flow<List<PlaylistInfo>> = combine(playlists.observeSummaries(), library.songs) { list, songs ->
        val map = songs.associateBy { it.mediaId }
        list.map { s: PlaylistSummary -> PlaylistInfo(s.id, s.name, s.songCount, s.firstMediaId?.let { map[it] }) }
    }

    val favoriteIds: Flow<Set<String>> = favorites.observeIds().map { it.toSet() }

    fun songs(id: Long): Flow<List<Song>> = when (SmartList.of(id)) {
        SmartList.FAVORITES -> favorites.observeIds().toSongs()
        SmartList.MOST_PLAYED -> stats.observeMostPlayed(100).toSongs()
        SmartList.HISTORY -> stats.observeHistory(100).toSongs()
        SmartList.RECENTLY_ADDED -> library.songs.map { l -> l.sortedByDescending { it.dateAddedSec }.take(100) }
        null -> playlists.observeMediaIds(id).toSongs()
    }

    fun name(id: Long): Flow<String?> = playlists.observe(id).map { it?.name }

    suspend fun create(name: String, initial: List<Song> = emptyList()): Long {
        val id = playlists.insert(PlaylistEntity(name = name.trim(), createdAt = now, updatedAt = now))
        if (initial.isNotEmpty()) playlists.replaceSongs(id, initial.map { it.mediaId }, now)
        return id
    }

    suspend fun rename(id: Long, name: String) = playlists.rename(id, name.trim(), now)
    suspend fun delete(id: Long) = playlists.delete(id)
    suspend fun add(id: Long, songs: List<Song>) = playlists.appendSongs(id, songs.map { it.mediaId }, now)
    suspend fun mediaIdsIn(id: Long): List<String> = playlists.mediaIds(id)

    /** Tras borrar un archivo del teléfono: lo quita de favoritos, playlists y estadísticas. */
    suspend fun forgetSong(mediaId: String) {
        favorites.remove(mediaId)
        playlists.removeMediaEverywhere(mediaId)
        stats.forget(mediaId)
    }
    suspend fun move(id: Long, from: Int, to: Int) = playlists.move(id, from, to, now)
    suspend fun removeAt(id: Long, position: Int) = playlists.removeAt(id, position, now)

    fun isFavorite(mediaId: String): Flow<Boolean> = favorites.observeIsFavorite(mediaId)
    suspend fun toggleFavorite(mediaId: String): Boolean = favorites.toggle(mediaId, now)

    fun recordPlay(mediaId: String) { scope.launch { stats.recordPlay(mediaId, now) } }
    suspend fun clearHistory() = stats.clear()

    // ---------------------------------------------------------------- .m3u

    suspend fun exportM3u(id: Long, target: Uri) = withContext(Dispatchers.IO) {
        val ids = playlists.mediaIds(id)
        val songs = library.byMediaIds(ids)
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(M3u.write(songs).toByteArray()) }
    }

    /** Importa un .m3u como playlist nueva. Devuelve (id, encontradas, total). */
    suspend fun importM3u(source: Uri, fallbackName: String): Triple<Long, Int, Int> = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().decodeToString() }.orEmpty()
        val entries = M3u.parse(text)
        val matched = M3u.match(entries, library.songs.value)
        val name = source.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: fallbackName
        Triple(create(name, matched), matched.size, entries.size)
    }
}
