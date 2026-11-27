package com.drmusic.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.media.Permissions
import com.drmusic.player.ui.navigation.AppRoot
import com.drmusic.player.ui.navigation.FeatureSlots
import com.drmusic.player.ui.equalizer.EqualizerScreen
import com.drmusic.player.ui.onboarding.OnboardingScreen
import com.drmusic.player.ui.settings.SettingsScreen
import com.drmusic.player.update.UpdateDialog
import com.drmusic.player.update.UpdateSection
import com.drmusic.player.update.UpdateViewModel
import androidx.compose.runtime.remember
import com.drmusic.player.ui.playlists.AddToPlaylistSheet
import com.drmusic.player.ui.playlists.FavoriteButton
import com.drmusic.player.ui.playlists.PlaylistScreen
import com.drmusic.player.ui.playlists.PlaylistsTab
import com.drmusic.player.ui.player.PlayerViewModel
import com.drmusic.player.visualizer.VisualizerStage
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.drmusic.player.ui.theme.DrMusicTheme
import com.drmusic.player.ui.theme.LocalIsDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    @Inject lateinit var library: LibraryRepository

    private var hasPermission by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.settings.value == null }
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            DrMusicTheme(theme = s.theme, visualizerColors = s.visualizerColors) {
                SystemBars()
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!s.onboardingDone) {
                        OnboardingScreen(onFinished = {
                            checkPermission()
                            viewModel.finishOnboarding()
                        })
                    } else {
                        val slots = remember { featureSlots() }
                        AppRoot(hasAudioPermission = hasPermission, slots = slots, bottomBarStyle = s.bottomBarStyle, userName = s.userName)
                        // Primera vez: pedir el nombre para el saludo diario (se puede saltear)
                        if (!s.namePromptDone) com.drmusic.player.ui.profile.ProfileSetupDialog(onDone = {})
                        val updates: UpdateViewModel = hiltViewModel(this@MainActivity)
                        LaunchedEffect(Unit) { updates.autoCheck() }
                        UpdateDialog(updates)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkPermission() // también re-escanea la biblioteca al volver a la app
    }

    private fun checkPermission() {
        hasPermission = Permissions.hasAudio(this)
        if (hasPermission) library.start()
    }

    private fun featureSlots() = FeatureSlots(
        playlistsTab = { PlaylistsTab() },
        playlistScreen = { id -> PlaylistScreen(id) },
        equalizerScreen = { EqualizerScreen() },
        settingsScreen = {
            val updates: UpdateViewModel = hiltViewModel(this)
            SettingsScreen(updateSection = { on, set -> UpdateSection(updates, on, set) })
        },
        visualizer = { m, artwork ->
            val player: PlayerViewModel = hiltViewModel()
            val state by player.state.collectAsStateWithLifecycle()
            VisualizerStage(isPlaying = state.isPlaying, modifier = m, artwork = artwork)
        },
        favoriteButton = { song -> FavoriteButton(song) },
        addToPlaylist = { songs, dismiss -> AddToPlaylistSheet(songs, dismiss) },
    )

    @Composable
    private fun Placeholder() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("…") }

    @Composable
    private fun SystemBars() {
        val dark = LocalIsDarkTheme.current
        LaunchedEffect(dark) {
            val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
}
