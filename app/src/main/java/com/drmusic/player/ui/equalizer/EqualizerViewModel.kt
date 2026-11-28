package com.drmusic.player.ui.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.audiofx.AudioEffectsController
import com.drmusic.player.audiofx.EqCapabilities
import com.drmusic.player.audiofx.EqPresets
import com.drmusic.player.audiofx.UserPreset
import com.drmusic.player.data.prefs.EqSettings
import com.drmusic.player.data.prefs.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val effects: AudioEffectsController,
    private val settings: SettingsRepository,
) : ViewModel() {

    val caps: StateFlow<EqCapabilities> = effects.capabilities
    val userPresets: StateFlow<List<UserPreset>> = settings.userPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _eq = MutableStateFlow<EqSettings?>(null)
    val eq: StateFlow<EqSettings?> = _eq.asStateFlow()

    private var persistJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = settings.eq.first()
            val bands = caps.value.centersHz.size
            _eq.value = if (saved.bandLevels.size == bands) saved else saved.copy(bandLevels = List(bands) { 0 })
        }
        // Si las capacidades llegan después (o cambian de dispositivo), ajusta el número de bandas
        viewModelScope.launch {
            caps.collect { c ->
                val e = _eq.value ?: return@collect
                if (e.bandLevels.size != c.centersHz.size) _eq.value = e.copy(bandLevels = List(c.centersHz.size) { 0 })
            }
        }
    }

    private fun update(persistNow: Boolean = false, transform: (EqSettings) -> EqSettings) {
        val next = transform(_eq.value ?: return)
        _eq.value = next
        effects.preview(next)
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            if (!persistNow) delay(300)
            settings.updateEq { next }
        }
    }

    fun setEnabled(on: Boolean) = update(true) { it.copy(enabled = on) }

    fun setBand(index: Int, mb: Int) = update {
        val c = caps.value
        it.copy(
            enabled = true,
            presetName = null,
            bandLevels = it.bandLevels.toMutableList().also { l -> l[index] = mb.coerceIn(c.minMb, c.maxMb) },
        )
    }

    fun selectBuiltIn(id: String) {
        val preset = EqPresets.builtIn.first { it.id == id }
        val c = caps.value
        update(true) { it.copy(enabled = true, presetName = "b:$id", bandLevels = EqPresets.levelsFor(preset.points, c.centersHz, c.minMb, c.maxMb)) }
    }

    fun selectSystem(index: Int, name: String) {
        val levels = effects.systemPresetLevels(index) ?: return
        update(true) { it.copy(enabled = true, presetName = "s:$name", bandLevels = levels) }
    }

    fun selectUser(p: UserPreset) {
        if (p.levelsMb.size != caps.value.centersHz.size) return
        update(true) { it.copy(enabled = true, presetName = "u:${p.name}", bandLevels = p.levelsMb) }
    }

    fun setBass(v: Int) = update { it.copy(enabled = true, bassBoost = v.coerceIn(0, 1000)) }
    fun setVirtualizer(v: Int) = update { it.copy(enabled = true, virtualizer = v.coerceIn(0, 1000)) }
    /** El volumen extra y el nivelador funcionan aunque el ecualizador esté apagado. */
    fun setLoudness(v: Int) = update { it.copy(loudnessGainMb = v.coerceIn(0, 1500)) }
    fun setAutoLevel(on: Boolean) = update(true) { it.copy(autoLevel = on) }
    fun setProtectClipping(on: Boolean) = update(true) { it.copy(protectClipping = on) }

    fun saveCurrentAs(name: String) {
        val e = _eq.value ?: return
        val clean = name.trim().take(30).ifEmpty { return }
        viewModelScope.launch {
            settings.saveUserPreset(UserPreset(clean, e.bandLevels))
            update(true) { it.copy(presetName = "u:$clean") }
        }
    }

    fun deleteUserPreset(name: String) = viewModelScope.launch {
        settings.deleteUserPreset(name)
        if (_eq.value?.presetName == "u:$name") update(true) { it.copy(presetName = null) }
    }

    fun resetAll() = update(true) {
        it.copy(presetName = "b:${EqPresets.FLAT}", bandLevels = List(it.bandLevels.size) { 0 }, bassBoost = 0, virtualizer = 0, loudnessGainMb = 0)
    }
}
