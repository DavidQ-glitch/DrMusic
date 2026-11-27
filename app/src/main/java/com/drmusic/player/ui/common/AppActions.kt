package com.drmusic.player.ui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drmusic.player.domain.Song

/** Acciones globales disponibles para cualquier pantalla. */
@Stable
class AppActions(
    val play: (songs: List<Song>, index: Int) -> Unit,
    val shuffle: (songs: List<Song>) -> Unit,
    val openSongMenu: (Song) -> Unit,
    val openAlbum: (Long) -> Unit,
    val openArtist: (String) -> Unit,
    val openFolder: (String) -> Unit,
    val openGenre: (String) -> Unit,
    val openPlaylist: (Long) -> Unit,
    val openSearch: () -> Unit,
    val openSettings: () -> Unit,
    val openEqualizer: () -> Unit,
    val back: () -> Unit,
    val openSummary: () -> Unit = {},
    val openCarMode: () -> Unit = {},
    val openBackup: () -> Unit = {},
    val openAbout: () -> Unit = {},
    val openTagEditor: (com.drmusic.player.domain.Song) -> Unit = {},
)

val LocalAppActions = staticCompositionLocalOf<AppActions> { error("AppActions no provisto") }

/** mediaId de la canción en reproducción (para resaltarla en las listas). */
val LocalCurrentMediaId = compositionLocalOf<String?> { null }

/** Espacio inferior que ocupa el mini-reproductor. */
val LocalBottomInset = compositionLocalOf<Dp> { 0.dp }
