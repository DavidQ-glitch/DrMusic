package com.drmusic.player.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

enum class RepeatMode { OFF, ALL, ONE }

data class PlayerUiState(
    val current: Song? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
)

/**
 * Puente entre la UI y el servicio: un MediaController + estado observable.
 * La mezcla (shuffle) reordena la cola físicamente para que la cola visible
 * coincida siempre con el orden real de reproducción.
 */
@UnstableApi
@Singleton
class PlayerConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) {
    private val scope = MainScope()
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private var connecting = false

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** Orden original antes de mezclar (para poder des-mezclar). No nulo = aleatorio activo. */
    private var unshuffled: List<String>? = null

    /** Guarda el aleatorio para que siga igual al volver a abrir la app. */
    private fun saveShuffle() {
        val original = unshuffled
        scope.launch { settings.setShuffleState(original != null, original) }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            connecting = false
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            scope.launch {
                // Recupera el aleatorio guardado antes de atender cualquier acción pendiente
                val (on, original) = runCatching { settings.shuffleState() }.getOrDefault(false to emptyList())
                if (on && unshuffled == null) {
                    val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
                    val present = ids.toSet()
                    unshuffled = original.filter { it in present }.ifEmpty { ids }
                }
                controller = c
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = refresh()
                })
                refresh()
                pending.forEach { it(c) }
                pending.clear()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else { pending += block; connect() }
    }

    private fun refresh() {
        val c = controller ?: return
        val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        val queue = library.byMediaIds(ids)
        _state.value = PlayerUiState(
            current = c.currentMediaItem?.mediaId?.let { library.byMediaId(it) },
            isPlaying = c.isPlaying,
            durationMs = c.duration.coerceAtLeast(0),
            shuffle = unshuffled != null,
            repeat = when (c.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            },
            queue = queue,
            currentIndex = c.currentMediaItemIndex,
        )
    }

    /** Posición actual, emitida cada [intervalMs] mientras se observe. */
    fun position(intervalMs: Long = 250): Flow<Long> = flow {
        while (true) {
            emit(controller?.currentPosition ?: 0L)
            delay(intervalMs)
        }
    }.distinctUntilChanged()

    // ---------------------------------------------------------------- acciones

    fun play(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) = withController { c ->
        if (songs.isEmpty()) return@withController
        var list = songs
        // Con el aleatorio activo, una lista nueva también se mezcla (empezando por la elegida)
        val doShuffle = shuffle || unshuffled != null
        // startIndex < 0 con shuffle = "mezclar todo" empezando por una al azar
        var index = if (doShuffle && startIndex < 0) songs.indices.random() else startIndex.coerceIn(0, songs.lastIndex)
        unshuffled = null
        if (doShuffle) {
            unshuffled = songs.map { it.mediaId }
            list = QueueOps.shuffleKeepingCurrent(songs, index)
            index = 0
        }
        c.setMediaItems(list.map { it.toMediaItem() }, index, 0L)
        c.prepare()
        c.play()
        saveShuffle()
    }

    fun playPause() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(0)
            c.play()
        }
    }

    fun next() = withController { it.seekToNext() }
    fun previous() = withController { it.seekToPrevious() }
    fun seekTo(ms: Long) = withController { it.seekTo(ms) }
    fun skipTo(index: Int) = withController { it.seekToDefaultPosition(index); it.play() }

    fun cycleRepeat() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun toggleShuffle() = withController { c ->
        val count = c.mediaItemCount
        if (count < 2) return@withController
        val currentIdx = c.currentMediaItemIndex
        val ids = (0 until count).map { c.getMediaItemAt(it).mediaId }
        val original = unshuffled
        if (original == null) {
            unshuffled = ids
            val shuffled = QueueOps.shuffleKeepingCurrent(ids, currentIdx)
            reorderAroundCurrent(c, currentIdx, shuffled)
        } else {
            unshuffled = null
            // Conserva solo los ids que siguen en la cola, en el orden original
            val present = ids.toSet()
            reorderAroundCurrent(c, currentIdx, original.filter { it in present } + ids.filter { it !in original.toSet() })
        }
        saveShuffle()
        refresh()
    }

    /** Reemplaza todo menos el tema actual, que sigue sonando sin cortes. */
    private fun reorderAroundCurrent(c: MediaController, currentIdx: Int, target: List<String>) {
        val currentId = c.getMediaItemAt(currentIdx).mediaId
        val targetIdx = target.indexOf(currentId)
        val before = target.subList(0, targetIdx).mapNotNull { library.byMediaId(it)?.toMediaItem() }
        val after = target.subList(targetIdx + 1, target.size).mapNotNull { library.byMediaId(it)?.toMediaItem() }
        // quitar todo excepto el actual
        if (currentIdx + 1 < c.mediaItemCount) c.removeMediaItems(currentIdx + 1, c.mediaItemCount)
        if (currentIdx > 0) c.removeMediaItems(0, currentIdx)
        c.addMediaItems(0, before)
        c.addMediaItems(after)
    }

    fun playNext(songs: List<Song>) = withController { c ->
        if (c.mediaItemCount == 0) { play(songs); return@withController }
        c.addMediaItems(QueueOps.insertNextIndex(c.currentMediaItemIndex, c.mediaItemCount), songs.map { it.toMediaItem() })
        unshuffled = unshuffled?.plus(songs.map { it.mediaId })
    }

    fun addToQueue(songs: List<Song>) = withController { c ->
        if (c.mediaItemCount == 0) { play(songs); return@withController }
        c.addMediaItems(songs.map { it.toMediaItem() })
        unshuffled = unshuffled?.plus(songs.map { it.mediaId })
    }

    fun moveQueueItem(from: Int, to: Int) = withController { it.moveMediaItem(from, to) }

    /** Quita todas las apariciones de una canción de la cola (p. ej. tras borrar el archivo). */
    fun removeEverywhere(mediaId: String) = withController { c ->
        for (i in c.mediaItemCount - 1 downTo 0) if (c.getMediaItemAt(i).mediaId == mediaId) c.removeMediaItem(i)
        unshuffled = unshuffled?.filter { it != mediaId }
    }
    fun removeQueueItem(index: Int) = withController { it.removeMediaItem(index) }

    fun currentMediaItem(): MediaItem? = controller?.currentMediaItem
}
