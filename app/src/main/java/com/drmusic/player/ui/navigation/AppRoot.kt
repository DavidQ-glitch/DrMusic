package com.drmusic.player.ui.navigation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import com.drmusic.player.ui.common.AppActions
import com.drmusic.player.ui.common.EmptyState
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.common.LocalCurrentMediaId
import com.drmusic.player.ui.common.SongActionsSheet
import com.drmusic.player.ui.library.CollectionScreen
import com.drmusic.player.ui.library.HomeScreen
import com.drmusic.player.ui.library.LibraryViewModel
import com.drmusic.player.ui.library.SearchScreen
import com.drmusic.player.ui.player.MiniPlayer
import com.drmusic.player.ui.player.MiniPlayerHeight
import com.drmusic.player.ui.player.NowPlayingScreen
import com.drmusic.player.ui.player.PlayerViewModel
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object SearchRoute
@Serializable object SettingsRoute
@Serializable object EqualizerRoute
@Serializable data class AlbumRoute(val id: Long)
@Serializable data class ArtistRoute(val name: String)
@Serializable data class FolderRoute(val path: String)
@Serializable data class GenreRoute(val name: String)
@Serializable data class PlaylistRoute(val id: Long)

/** Pantallas que se agregan en fases posteriores, inyectadas desde MainActivity. */
class FeatureSlots(
    val playlistsTab: @Composable () -> Unit,
    val playlistScreen: @Composable (Long) -> Unit,
    val equalizerScreen: @Composable () -> Unit,
    val settingsScreen: @Composable () -> Unit,
    val visualizer: @Composable (Modifier) -> Unit,
    val favoriteButton: @Composable (Song) -> Unit,
    val addToPlaylist: @Composable (songs: List<Song>, onDismiss: () -> Unit) -> Unit,
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(hasAudioPermission: Boolean, slots: FeatureSlots) {
    val nav = rememberNavController()
    val library: LibraryViewModel = hiltViewModel()
    val player: PlayerViewModel = hiltViewModel()
    val playerState by player.state.collectAsStateWithLifecycle()
    val libState by library.state.collectAsStateWithLifecycle()

    var expanded by rememberSaveable { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var playlistPicker by remember { mutableStateOf<List<Song>?>(null) }

    val actions = remember(nav, player) {
        AppActions(
            play = { songs, i -> player.play(songs, i) },
            shuffle = { songs -> player.shuffleAll(songs) },
            openSongMenu = { menuSong = it },
            openAlbum = { nav.go(AlbumRoute(it)) },
            openArtist = { nav.go(ArtistRoute(it)) },
            openFolder = { nav.go(FolderRoute(it)) },
            openGenre = { nav.go(GenreRoute(it)) },
            openPlaylist = { nav.go(PlaylistRoute(it)) },
            openSearch = { nav.go(SearchRoute) },
            openSettings = { nav.go(SettingsRoute) },
            openEqualizer = { expanded = false; nav.go(EqualizerRoute) },
            back = { nav.popBackStack() },
        )
    }
    val hasMini = playerState.current != null

    CompositionLocalProvider(
        LocalAppActions provides actions,
        LocalCurrentMediaId provides playerState.current?.mediaId,
        LocalBottomInset provides if (hasMini) MiniPlayerHeight + 24.dp else 0.dp,
    ) {
        SharedTransitionLayout(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.fillMaxSize()) {
                NavHost(
                    navController = nav,
                    startDestination = HomeRoute,
                    enterTransition = { slideInHorizontally(tween(300)) { it / 6 } + fadeIn(tween(300)) },
                    exitTransition = { fadeOut(tween(200)) },
                    popEnterTransition = { fadeIn(tween(300)) },
                    popExitTransition = { slideOutHorizontally(tween(300)) { it / 6 } + fadeOut(tween(250)) },
                ) {
                    composable<HomeRoute> {
                        if (hasAudioPermission) HomeScreen(library, slots.playlistsTab) else PermissionNeeded()
                    }
                    composable<SearchRoute> { SearchScreen(library) }
                    composable<AlbumRoute> { entry ->
                        val id = entry.toRoute<AlbumRoute>().id
                        val album = libState.albums.firstOrNull { it.id == id }
                        CollectionScreen(
                            title = album?.title.orEmpty(), songs = album?.songs.orEmpty(),
                            subtitle = album?.let { a -> listOfNotNull(a.artist, a.year.takeIf { it > 0 }?.toString()).joinToString(" · ") },
                            showTrackNumbers = true,
                        )
                    }
                    composable<ArtistRoute> { entry ->
                        val name = entry.toRoute<ArtistRoute>().name
                        CollectionScreen(title = name, songs = libState.artists.firstOrNull { it.name == name }?.songs.orEmpty())
                    }
                    composable<FolderRoute> { entry ->
                        val path = entry.toRoute<FolderRoute>().path
                        val folder = libState.folders.firstOrNull { it.path == path }
                        CollectionScreen(
                            title = folder?.name ?: path, songs = folder?.songs.orEmpty(), subtitle = path,
                            icon = Icons.Rounded.Folder, showArtwork = false,
                        )
                    }
                    composable<GenreRoute> { entry ->
                        val name = entry.toRoute<GenreRoute>().name
                        CollectionScreen(
                            title = name, songs = libState.genres.firstOrNull { it.name == name }?.songs.orEmpty(),
                            icon = Icons.Rounded.Sell, showArtwork = false,
                        )
                    }
                    composable<PlaylistRoute> { entry -> slots.playlistScreen(entry.toRoute<PlaylistRoute>().id) }
                    composable<EqualizerRoute> { slots.equalizerScreen() }
                    composable<SettingsRoute> { slots.settingsScreen() }
                }

                AnimatedContent(
                    targetState = expanded && hasMini,
                    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) },
                    label = "player",
                ) { isExpanded ->
                    if (isExpanded) {
                        NowPlayingScreen(
                            vm = player,
                            onCollapse = { expanded = false },
                            onOpenEqualizer = actions.openEqualizer,
                            shared = this@SharedTransitionLayout,
                            animated = this@AnimatedContent,
                            visualizer = slots.visualizer,
                            favoriteButton = slots.favoriteButton,
                            onSongMenu = { menuSong = it },
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            MiniPlayer(
                                state = playerState, vm = player, onExpand = { expanded = true },
                                shared = this@SharedTransitionLayout, animated = this@AnimatedContent,
                            )
                        }
                    }
                }
            }
        }

        menuSong?.let { song ->
            SongActionsSheet(
                song = song,
                onDismiss = { menuSong = null },
                onPlayNext = { player.playNext(listOf(song)) },
                onAddToQueue = { player.addToQueue(listOf(song)) },
                onAddToPlaylist = { playlistPicker = listOf(song) },
                onGoAlbum = { expanded = false; actions.openAlbum(song.albumId) },
                onGoArtist = { expanded = false; actions.openArtist(song.artist) },
            )
        }
        playlistPicker?.let { songs -> slots.addToPlaylist(songs) { playlistPicker = null } }
    }
}

/** Navega evitando duplicar la misma pantalla al tocar dos veces. */
private fun NavHostController.go(route: Any) = navigate(route) { launchSingleTop = true }

@Composable
private fun PermissionNeeded() {
    val context = LocalContext.current
    EmptyState(
        icon = Icons.Rounded.LockOpen,
        title = stringResource(R.string.perm_denied_title),
        body = stringResource(R.string.perm_denied_body),
        actionLabel = stringResource(R.string.open_settings),
        onAction = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}
