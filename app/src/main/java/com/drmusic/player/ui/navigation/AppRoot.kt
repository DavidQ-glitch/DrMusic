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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.drmusic.player.domain.BottomBarStyle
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
@Serializable object SummaryRoute
@Serializable object CarModeRoute
@Serializable object BackupRoute
@Serializable object AboutRoute
@Serializable data class TagEditorRoute(val songId: Long)

/** Pantallas que se agregan en fases posteriores, inyectadas desde MainActivity. */
class FeatureSlots(
    val playlistsTab: @Composable () -> Unit,
    val playlistScreen: @Composable (Long) -> Unit,
    val equalizerScreen: @Composable () -> Unit,
    val settingsScreen: @Composable () -> Unit,
    /** Carátula + visualizador: recibe el modificador del área y cómo dibujar la carátula. */
    val visualizer: @Composable (Modifier, @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit) -> Unit,
    val favoriteButton: @Composable (Song) -> Unit,
    val addToPlaylist: @Composable (songs: List<Song>, onDismiss: () -> Unit) -> Unit,
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(
    hasAudioPermission: Boolean,
    slots: FeatureSlots,
    bottomBarStyle: BottomBarStyle = BottomBarStyle.SOLID,
    userName: String = "",
) {
    val nav = rememberNavController()
    val library: LibraryViewModel = hiltViewModel()
    val player: PlayerViewModel = hiltViewModel()
    val playlistsVm: com.drmusic.player.ui.playlists.PlaylistsViewModel = hiltViewModel()
    val playerState by player.state.collectAsStateWithLifecycle()
    val libState by library.state.collectAsStateWithLifecycle()

    var expanded by rememberSaveable { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var playlistPicker by remember { mutableStateOf<List<Song>?>(null) }
    var deleteSong by remember { mutableStateOf<Song?>(null) }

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
            openSummary = { nav.go(SummaryRoute) },
            openCarMode = { expanded = false; nav.go(CarModeRoute) },
            openBackup = { nav.go(BackupRoute) },
            openAbout = { nav.go(AboutRoute) },
            openTagEditor = { expanded = false; nav.go(TagEditorRoute(it.id)) },
        )
    }
    val hasMini = playerState.current != null
    // Altura de los botones de Android: la lista tiene que reservarla para no quedar debajo
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = navBar + miniBlockHeight(bottomBarStyle, hasMini) +
        (if (bottomBarStyle == BottomBarStyle.FADE) 24.dp else 8.dp)

    CompositionLocalProvider(
        LocalAppActions provides actions,
        LocalCurrentMediaId provides playerState.current?.mediaId,
        LocalBottomInset provides bottomInset,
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
                        if (hasAudioPermission) HomeScreen(library, slots.playlistsTab, userName) else PermissionNeeded()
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
                    composable<SummaryRoute> { com.drmusic.player.ui.summary.SummaryScreen() }
                    composable<CarModeRoute> { com.drmusic.player.ui.carmode.CarModeScreen(player) }
                    composable<BackupRoute> { com.drmusic.player.ui.backup.BackupScreen() }
                    composable<AboutRoute> { com.drmusic.player.ui.about.AboutScreen() }
                    composable<TagEditorRoute> { entry -> com.drmusic.player.ui.tags.TagEditorScreen(entry.toRoute<TagEditorRoute>().songId) }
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
                            onToggleFavorite = { playlistsVm.toggleFavorite(it.mediaId) },
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            BottomBackdrop(bottomBarStyle, hasMini, navBar)
                            MiniPlayer(
                                state = playerState, vm = player, onExpand = { expanded = true },
                                shared = this@SharedTransitionLayout, animated = this@AnimatedContent,
                                integrated = bottomBarStyle == BottomBarStyle.INTEGRATED,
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
                onEditTags = { actions.openTagEditor(song) },
                onDeleteFile = { deleteSong = song },
            )
        }
        playlistPicker?.let { songs -> slots.addToPlaylist(songs) { playlistPicker = null } }
        deleteSong?.let { s -> com.drmusic.player.ui.common.DeleteSongFlow(s, onDone = { deleteSong = null }) }
    }
}

/** Alto que ocupa el mini-reproductor (sin contar los botones de Android). */
private fun miniBlockHeight(style: BottomBarStyle, hasMini: Boolean): Dp = when {
    !hasMini -> 0.dp
    style == BottomBarStyle.INTEGRATED -> MiniPlayerHeight + 8.dp
    else -> MiniPlayerHeight + 16.dp
}

/**
 * Base de la pantalla detrás del mini-reproductor y de los botones de Android,
 * para que la lista no se vea "pisada" ni transparente debajo de ellos.
 */
@Composable
private fun BottomBackdrop(style: BottomBarStyle, hasMini: Boolean, navBar: Dp) {
    val scheme = MaterialTheme.colorScheme
    val height = navBar + miniBlockHeight(style, hasMini)
    val base = Modifier.fillMaxWidth()
    when (style) {
        BottomBarStyle.SOLID -> Box(base.height(height).background(scheme.background))
        BottomBarStyle.FADE -> Box(
            base.height(height + 64.dp).background(
                Brush.verticalGradient(0f to Color.Transparent, 0.45f to scheme.background, 1f to scheme.background),
            ),
        )
        BottomBarStyle.INTEGRATED -> Column(base) {
            HorizontalDivider(color = scheme.outline.copy(alpha = 0.35f))
            Box(base.height(height).background(scheme.surfaceContainerHigh))
        }
        BottomBarStyle.GLASS -> Column(base) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Box(base.height(height).background(scheme.surfaceContainer.copy(alpha = 0.82f)))
        }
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
