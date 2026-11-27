package com.drmusic.player.playback

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.drmusic.player.R

/**
 * Botón de Ajustes rápidos: reproducir/pausar Dr. Music desde la cortina de notificaciones.
 * Muestra la canción actual como subtítulo (Android 10+).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackTileService : TileService() {

    private var controller: MediaController? = null
    private var connecting = false
    private var pendingToggle = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    private fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            connecting = false
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            if (pendingToggle) { pendingToggle = false; toggle(c) }
            refresh()
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStartListening() {
        super.onStartListening()
        connect()
        refresh()
    }

    override fun onStopListening() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val c = controller
        if (c == null) { pendingToggle = true; connect() } else toggle(c)
    }

    private fun toggle(c: MediaController) {
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val c = controller
        val playing = c?.isPlaying == true
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_drmusic)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = c?.mediaMetadata?.title?.toString() ?: getString(R.string.tile_tap_to_play)
        }
        tile.updateTile()
    }
}
