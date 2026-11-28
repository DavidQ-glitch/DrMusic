package com.drmusic.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.prefs.AppSettings
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.domain.BottomBarStyle
import com.drmusic.player.ui.theme.AppTheme
import com.drmusic.player.ui.theme.VisualizerColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val folders: StateFlow<List<String>> = library.allFolders
    val scanning: StateFlow<Boolean> = library.scanning

    fun setTheme(t: AppTheme) = viewModelScope.launch { repo.setTheme(t) }
    fun setVisualizer(s: VisualizerStyle) = viewModelScope.launch { repo.setVisualizerStyle(s) }
    fun setMixEnabled(on: Boolean) = viewModelScope.launch { repo.setMixEnabled(on) }
    fun setMixLength(sec: Int) = viewModelScope.launch { repo.setMixLength(sec) }
    fun setGapless(v: Boolean) = viewModelScope.launch { repo.setGapless(v) }
    fun setMinDuration(sec: Int) = viewModelScope.launch { repo.setMinDuration(sec) }
    fun setExcluded(folders: Set<String>) = viewModelScope.launch { repo.setExcludedFolders(folders) }
    fun setLockscreen(v: Boolean) = viewModelScope.launch { repo.setLockscreenPlayer(v) }
    fun setBottomBarStyle(s: BottomBarStyle) = viewModelScope.launch { repo.setBottomBarStyle(s) }
    fun setVisualizerColors(c: VisualizerColors) = viewModelScope.launch { repo.setVisualizerColors(c) }
    fun setVisualizerLayout(l: VisualizerLayout) = viewModelScope.launch { repo.setVisualizerLayout(l) }
    fun setLockscreenVisualizerLayout(l: VisualizerLayout) = viewModelScope.launch { repo.setLockscreenVisualizerLayout(l) }
    fun setLockscreenVisualizer(s: VisualizerStyle) = viewModelScope.launch { repo.setLockscreenVisualizerStyle(s) }
    fun setCheckUpdates(v: Boolean) = viewModelScope.launch { repo.setCheckUpdatesOnStart(v) }
    fun rescan() = viewModelScope.launch { library.refresh() }
    fun setUserName(name: String) = viewModelScope.launch { repo.setUserName(name) }
    fun setBatterySaver(v: Boolean) = viewModelScope.launch { repo.setBatterySaver(v) }
}
