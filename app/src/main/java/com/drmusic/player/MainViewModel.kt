package com.drmusic.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.data.prefs.AppSettings
import com.drmusic.player.data.prefs.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    fun finishOnboarding() = viewModelScope.launch { settingsRepository.setOnboardingDone() }
    fun setUserName(name: String) = viewModelScope.launch { settingsRepository.setUserName(name) }

    /** null mientras DataStore carga: el splash se mantiene visible hasta entonces. */
    val settings: StateFlow<AppSettings?> = settingsRepository.settings
        .map<AppSettings, AppSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
