package com.drmusic.player.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.ui.common.LocalAppActions
import kotlinx.coroutines.launch

/** Pestañas de la biblioteca. Para agregar una, añadirla aquí y en el `when` del pager. */
enum class LibraryTab(val label: Int) {
    SONGS(R.string.tab_songs),
    PLAYLISTS(R.string.tab_playlists),
    ALBUMS(R.string.tab_albums),
    ARTISTS(R.string.tab_artists),
    FOLDERS(R.string.tab_folders),
    GENRES(R.string.tab_genres),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    playlistsTab: @Composable () -> Unit,
) {
    val actions = LocalAppActions.current
    val state by vm.state.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val tabs = LibraryTab.entries
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { BrandTitle() },
            actions = {
                IconButton(onClick = actions.openSearch) { Icon(Icons.Rounded.Search, stringResource(R.string.search)) }
                IconButton(onClick = actions.openCarMode) { Icon(Icons.Rounded.DirectionsCar, stringResource(R.string.car_mode)) }
                IconButton(onClick = actions.openEqualizer) { Icon(Icons.Rounded.Equalizer, stringResource(R.string.equalizer)) }
                IconButton(onClick = actions.openSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings)) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        PrimaryScrollableTabRow(
            selectedTabIndex = pager.currentPage,
            containerColor = Color.Transparent,
            edgePadding = androidx.compose.ui.unit.Dp(12f),
            divider = {},
        ) {
            tabs.forEachIndexed { i, tab ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = {
                        Text(
                            stringResource(tab.label),
                            fontWeight = if (pager.currentPage == i) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (scanning && !state.loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            when (tabs[page]) {
                LibraryTab.SONGS -> SongsTab(state, vm::setSort)
                LibraryTab.PLAYLISTS -> playlistsTab()
                LibraryTab.ALBUMS -> AlbumsTab(state.albums)
                LibraryTab.ARTISTS -> ArtistsTab(state)
                LibraryTab.FOLDERS -> FoldersTab(state)
                LibraryTab.GENRES -> GenresTab(state)
            }
        }
    }
}

@Composable
private fun BrandTitle() {
    val brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(brush = brush, fontWeight = FontWeight.Black)) { append("Dr") }
            withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append("Music") }
        },
        style = MaterialTheme.typography.headlineSmall,
    )
}
