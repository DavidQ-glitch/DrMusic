package com.drmusic.player.ui.playlists

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.data.playlist.PlaylistInfo
import com.drmusic.player.data.playlist.PlaylistRepository
import com.drmusic.player.domain.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PlaylistEvent {
    data class Imported(val id: Long, val found: Int, val total: Int) : PlaylistEvent
    data object Exported : PlaylistEvent
    data class Added(val name: String, val count: Int) : PlaylistEvent
    data object Failed : PlaylistEvent
}

@HiltViewModel
class PlaylistsViewModel @Inject constructor(private val repo: PlaylistRepository) : ViewModel() {

    val playlists: StateFlow<List<PlaylistInfo>> = repo.summaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = MutableSharedFlow<PlaylistEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PlaylistEvent> = _events

    fun songs(id: Long): Flow<List<Song>> = repo.songs(id)
    fun name(id: Long): Flow<String?> = repo.name(id)
    fun isFavorite(mediaId: String): Flow<Boolean> = repo.isFavorite(mediaId)

    fun create(name: String, songs: List<Song> = emptyList()) = viewModelScope.launch {
        repo.create(name, songs)
        if (songs.isNotEmpty()) _events.tryEmit(PlaylistEvent.Added(name, songs.size))
    }

    fun addTo(p: PlaylistInfo, songs: List<Song>) = viewModelScope.launch {
        if (songs.isEmpty()) return@launch
        repo.add(p.id, songs)
        _events.tryEmit(PlaylistEvent.Added(p.name, songs.size))
    }

    /** Canciones de [songs] que ya están en la playlist (para avisar antes de agregarlas). */
    suspend fun duplicatesIn(p: PlaylistInfo, songs: List<Song>): List<Song> {
        val present = repo.mediaIdsIn(p.id).toSet()
        return songs.filter { it.mediaId in present }
    }

    fun rename(id: Long, name: String) = viewModelScope.launch { repo.rename(id, name) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun move(id: Long, from: Int, to: Int) = viewModelScope.launch { repo.move(id, from, to) }
    fun removeAt(id: Long, position: Int) = viewModelScope.launch { repo.removeAt(id, position) }
    fun toggleFavorite(mediaId: String) = viewModelScope.launch { repo.toggleFavorite(mediaId) }
    fun clearHistory() = viewModelScope.launch { repo.clearHistory() }

    fun export(id: Long, target: Uri) = viewModelScope.launch {
        runCatching { repo.exportM3u(id, target) }
            .onSuccess { _events.tryEmit(PlaylistEvent.Exported) }
            .onFailure { _events.tryEmit(PlaylistEvent.Failed) }
    }

    fun import(source: Uri, fallbackName: String) = viewModelScope.launch {
        runCatching { repo.importM3u(source, fallbackName) }
            .onSuccess { (id, found, total) -> _events.tryEmit(PlaylistEvent.Imported(id, found, total)) }
            .onFailure { _events.tryEmit(PlaylistEvent.Failed) }
    }
}
