package com.drmusic.player.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.drmusic.player.audiofx.AudioEffectsController
import com.drmusic.player.data.playlist.PlaylistRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Punto único donde el servicio avisa a otros módulos (efectos de audio, historial). */
@UnstableApi
@Singleton
class PlaybackHooks @Inject constructor(
    private val effects: AudioEffectsController,
    private val playlists: PlaylistRepository,
) {
    fun onPlayerCreated(player: ExoPlayer) = effects.attach(player.audioSessionId)
    fun onAudioSessionId(audioSessionId: Int) = effects.attach(audioSessionId)
    fun onTrackStarted(mediaId: String) = playlists.recordPlay(mediaId)
    fun onPlayerReleased() = effects.release()
    fun onPlayingChanged(isPlaying: Boolean) = effects.setPlaying(isPlaying)
}
