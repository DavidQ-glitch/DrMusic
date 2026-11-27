package com.drmusic.player.ui.player

import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.Song
import com.drmusic.player.playback.PlayerConnection
import com.drmusic.player.playback.PlayerUiState
import com.drmusic.player.playback.SleepTimer
import com.drmusic.player.playback.SleepTimerState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val connection: PlayerConnection,
    private val sleepTimer: SleepTimer,
    private val settings: SettingsRepository,
    private val lyrics: com.drmusic.player.data.lyrics.LyricsRepository,
) : ViewModel() {

    suspend fun lyricsFor(song: Song) = lyrics.load(song)
    suspend fun importLyrics(song: Song, uri: android.net.Uri) = lyrics.import(song, uri)

    val state: StateFlow<PlayerUiState> = connection.state
    val sleep: StateFlow<SleepTimerState> = sleepTimer.state
    val position: Flow<Long> get() = connection.position()

    val speedPitch: StateFlow<Pair<Float, Float>> = settings.settings.map { it.playbackSpeed to it.playbackPitch }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1f to 1f)

    init { connection.connect() }

    fun play(songs: List<Song>, index: Int = 0) = connection.play(songs, index)
    fun shuffleAll(songs: List<Song>) = connection.play(songs, -1, shuffle = true)
    fun playPause() = connection.playPause()
    fun next() = connection.next()
    fun previous() = connection.previous()
    fun seekTo(ms: Long) = connection.seekTo(ms)
    fun skipTo(index: Int) = connection.skipTo(index)
    fun toggleShuffle() = connection.toggleShuffle()
    fun cycleRepeat() = connection.cycleRepeat()
    fun playNext(songs: List<Song>) = connection.playNext(songs)
    fun addToQueue(songs: List<Song>) = connection.addToQueue(songs)
    fun moveQueueItem(from: Int, to: Int) = connection.moveQueueItem(from, to)
    fun removeQueueItem(index: Int) = connection.removeQueueItem(index)

    fun sleepIn(minutes: Int) = sleepTimer.startMinutes(minutes)
    fun sleepEndOfTrack() = sleepTimer.endOfTrack()
    fun cancelSleep() = sleepTimer.cancel()

    fun setSpeedPitch(speed: Float, pitch: Float) = viewModelScope.launch { settings.setSpeedPitch(speed, pitch) }
}
