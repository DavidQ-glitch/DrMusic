package com.drmusic.player.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SleepTimerState {
    data object Off : SleepTimerState
    data class At(val endElapsedRealtime: Long) : SleepTimerState
    data object EndOfTrack : SleepTimerState
}

/** Estado del temporizador de apagado; el servicio lo observa y pausa al vencer. */
@Singleton
class SleepTimer @Inject constructor() {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun startMinutes(minutes: Int, now: Long = android.os.SystemClock.elapsedRealtime()) {
        _state.value = SleepTimerState.At(now + minutes * 60_000L)
    }

    fun endOfTrack() { _state.value = SleepTimerState.EndOfTrack }
    fun cancel() { _state.value = SleepTimerState.Off }
}
