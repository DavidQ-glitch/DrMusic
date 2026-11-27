package com.drmusic.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.Album
import com.drmusic.player.domain.Artist
import com.drmusic.player.domain.Folder
import com.drmusic.player.domain.Genre
import com.drmusic.player.domain.LibraryOps
import com.drmusic.player.domain.Song
import com.drmusic.player.domain.SongSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryState(
    val loaded: Boolean = false,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val sort: SongSort = SongSort.TITLE,
    val descending: Boolean = false,
)

data class SearchResults(
    val query: String = "",
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
)

@OptIn(FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    val scanning: StateFlow<Boolean> = library.scanning

    val state: StateFlow<LibraryState> = combine(library.songs, library.loaded, settings.settings) { songs, loaded, s ->
        LibraryState(
            loaded = loaded,
            songs = LibraryOps.sort(songs, s.songSort, s.sortDescending),
            albums = LibraryOps.albums(songs),
            artists = LibraryOps.artists(songs),
            folders = LibraryOps.folders(songs),
            genres = LibraryOps.genres(songs),
            sort = s.songSort,
            descending = s.sortDescending,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    val query = MutableStateFlow("")

    val search: StateFlow<SearchResults> = combine(query.debounce(120), library.songs) { q, songs ->
        if (q.isBlank()) SearchResults(q) else {
            val hits = LibraryOps.search(songs, q)
            val nq = LibraryOps.normalize(q.trim())
            SearchResults(
                query = q,
                songs = hits.take(100),
                albums = LibraryOps.albums(songs).filter { LibraryOps.normalize(it.title).contains(nq) }.take(20),
                artists = LibraryOps.artists(songs).filter { LibraryOps.normalize(it.name).contains(nq) }.take(20),
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun setSort(sort: SongSort, descending: Boolean) = viewModelScope.launch { settings.setSort(sort, descending) }
    fun refresh() = viewModelScope.launch { library.refresh() }

    fun album(id: Long): StateFlow<Album?> = state.map { s -> s.albums.firstOrNull { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
