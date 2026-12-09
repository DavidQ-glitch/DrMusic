package com.drmusic.player.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.drmusic.player.ui.lockscreen.LockscreenActivity
import com.drmusic.player.ui.lockscreen.LockscreenGate
import com.drmusic.player.ui.lockscreen.PlayerLaunchActivity
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.drmusic.player.MainActivity
import com.drmusic.player.R
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.prefs.AppSettings
import com.drmusic.player.data.prefs.ResumeState
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.LibraryOps
import com.drmusic.player.visualizer.AudioTap
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@UnstableApi
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var sleepTimer: SleepTimer
    @Inject lateinit var audioTap: AudioTap
    @Inject lateinit var hooks: PlaybackHooks
    @Inject lateinit var listeningStats: com.drmusic.player.data.stats.ListeningStatsRepository

    /** Un error en una tarea interna se registra en vez de cerrar el servicio (y cortar la música). */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> PlaybackLog.write(this, "error interno", e) },
    )
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var crossfade: CrossfadeController
    @Volatile private var settings = AppSettings()
    private var gapJob: Job? = null
    private var recoverJob: Job? = null
    private var recentErrors = 0
    private var lastErrorAt = 0L

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    override fun onCreate() {
        super.onCreate()

        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(audioTap)))
                .build()
        }

        player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        crossfade = CrossfadeController(this, player, audioAttributes, scope, audioTap) { settings.crossfadeSec * 1000L }

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, PlayerLaunchActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setBitmapLoader(CacheBitmapLoader(ArtworkBitmapLoader(this)))
            // Botón extra en el reproductor del sistema (notificación / pantalla bloqueada)
            .setMediaButtonPreferences(
                ImmutableList.of(
                    CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                        .setCustomIconResId(R.drawable.ic_stat_drmusic)
                        .setDisplayName(getString(R.string.open_visualizer))
                        .setSessionCommand(openVisualizerCommand)
                        .setSlots(CommandButton.SLOT_OVERFLOW)
                        .build(),
                ),
            )
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_drmusic) },
        )

        player.addListener(PlayerEvents())
        hooks.onPlayerCreated(player)

        scope.launch {
            settingsRepository.settings.collect { s ->
                val crossfadeChanged = s.crossfadeSec != settings.crossfadeSec
                settings = s
                player.playbackParameters = PlaybackParameters(s.playbackSpeed, s.playbackPitch)
                if (crossfadeChanged) crossfade.setActive(player.isPlaying && s.crossfadeSec > 0)
            }
        }
        ContextCompat.registerReceiver(
            this, screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        observeSleepTimer()
        PlaybackLog.write(this, "servicio iniciado")
        scope.launch {
            player.repeatMode = settingsRepository.repeatMode()
            restoreQueue(autoPlay = false)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    /**
     * Al apagar la pantalla con música sonando, abre el reproductor sobre el bloqueo.
     * Desde Android 10 el sistema solo deja abrir actividades en segundo plano si la app
     * tiene el permiso "mostrar sobre otras apps", que se pide al activar la opción.
     */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Pantalla apagada: se olvida la X, así al prenderla vuelve el visualizador
            LockscreenGate.onScreenOff()
            val canDraw = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)
            if (!LockscreenGate.shouldLaunch(settings.lockscreenPlayer, player.isPlaying, canDraw)) return
            // Se abre "dormido": NO enciende la pantalla, se ve cuando el usuario la prende
            runCatching {
                startActivity(
                    Intent(context, LockscreenActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
                )
            }
        }
    }

    override fun onDestroy() {
        PlaybackLog.write(this, "servicio cerrado")
        recoverJob?.cancel()
        runCatching { unregisterReceiver(screenOffReceiver) }
        saveResumeBlocking()
        kotlinx.coroutines.runBlocking { listeningStats.flush() }
        hooks.onPlayerReleased()
        crossfade.release()
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- eventos

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Solo cuenta como reproducción si de verdad va a sonar (no al restaurar la cola en pausa)
            if (player.playWhenReady) mediaItem?.let { hooks.onTrackStarted(it.mediaId) }
            // Canción nueva: el crossfade recalcula cuándo despertar según su duración
            if (player.isPlaying) crossfade.setActive(settings.crossfadeSec > 0)

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                // Temporizador "al terminar la canción"
                if (sleepTimer.state.value == SleepTimerState.EndOfTrack) {
                    player.pause()
                    sleepTimer.cancel()
                    return
                }
                // Gapless desactivado (y sin crossfade): breve silencio entre temas
                if (!settings.gapless && settings.crossfadeSec == 0) {
                    gapJob?.cancel()
                    gapJob = scope.launch {
                        player.pause()
                        delay(GAP_MS)
                        player.play()
                    }
                }
            } else if (crossfade.isFading && !crossfade.consumeOwnSkip()) {
                crossfade.cancelFade() // salto manual durante la mezcla (no el que hace la propia mezcla)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                if (crossfade.isFading && !player.playWhenReady) crossfade.cancelFade()
                scope.launch { saveResume() }
            }
            onPlayingChanged(isPlaying)
        }

        /** Al adelantar/retroceder, el crossfade recalcula cuándo despertar. */
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (player.isPlaying) crossfade.setActive(settings.crossfadeSec > 0)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            scope.launch { settingsRepository.setRepeatMode(repeatMode) }
        }

        /** Registra por qué se pausó sola (foco de audio, Bluetooth desconectado...). */
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                val why = when (reason) {
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "otra app tomó el audio"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "se desconectó la salida de audio"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "fin de la lista"
                    else -> "motivo $reason"
                }
                PlaybackLog.write(this@PlaybackService, "pausa automática: $why")
            }
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                PlaybackLog.write(this@PlaybackService, "audio suspendido por el sistema: motivo $reason")
            }
        }

        override fun onPlayerError(error: PlaybackException) = recoverFromError(error)

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            hooks.onAudioSessionId(audioSessionId)
        }
    }

    // ---------------------------------------------------------------- errores

    /**
     * Sin esto, un error (p. ej. la salida Bluetooth del auto que se cae un instante, o un
     * archivo dañado) deja el reproductor detenido para siempre. Se reintenta solo, o se pasa
     * a la siguiente canción si el problema es el archivo.
     */
    private fun recoverFromError(error: PlaybackException) {
        val now = SystemClock.elapsedRealtime()
        recentErrors = if (now - lastErrorAt < QueueOps.ERROR_WINDOW_MS) recentErrors + 1 else 1
        lastErrorAt = now
        if (crossfade.isFading) crossfade.cancelFade()
        player.volume = 1f
        val action = QueueOps.errorAction(error.errorCode, recentErrors, player.hasNextMediaItem())
        PlaybackLog.write(
            this, "error ${error.errorCodeName} (${recentErrors}º seguido) en ${player.currentMediaItem?.mediaId} " +
                "pos=${player.currentPosition} -> $action",
            error,
        )
        recoverJob?.cancel()
        if (!player.playWhenReady || action == QueueOps.ErrorAction.GIVE_UP) return
        recoverJob = scope.launch {
            delay(if (action == QueueOps.ErrorAction.SKIP) 300L else QueueOps.errorRetryDelayMs(recentErrors))
            if (player.playerError == null || !player.playWhenReady) return@launch
            if (action == QueueOps.ErrorAction.SKIP) player.seekToNextMediaItem()
            player.prepare()
            player.play()
        }
    }

    // ---------------------------------------------------------------- temporizador

    private fun observeSleepTimer() {
        scope.launch {
            sleepTimer.state.collect { state ->
                if (state !is SleepTimerState.At) return@collect
                while (isActive && sleepTimer.state.value == state) {
                    val left = state.endElapsedRealtime - SystemClock.elapsedRealtime()
                    if (left <= 0) {
                        fadeOutAndPause()
                        sleepTimer.cancel()
                        break
                    }
                    delay(left.coerceAtMost(1000))
                }
            }
        }
    }

    private suspend fun fadeOutAndPause() {
        val steps = 30
        for (i in steps downTo 0) {
            player.volume = i / steps.toFloat()
            delay(100)
        }
        player.pause()
        player.volume = 1f
    }

    // ---------------------------------------------------------------- reanudar

    private var playingJob: Job? = null
    private var playingSince = 0L

    /**
     * Tareas periódicas (guardar "reanudar" y sumar tiempo escuchado) SOLO mientras suena:
     * en pausa no queda nada despertando al teléfono.
     */
    private fun onPlayingChanged(isPlaying: Boolean) {
        hooks.onPlayingChanged(isPlaying)
        crossfade.setActive(isPlaying && settings.crossfadeSec > 0)
        playingJob?.cancel()
        if (isPlaying) {
            playingSince = SystemClock.elapsedRealtime()
            playingJob = scope.launch {
                var sinceFlush = 0L
                while (isActive) {
                    delay(TICK_MS)
                    val now = SystemClock.elapsedRealtime()
                    listeningStats.add((now - playingSince).coerceIn(0, 2 * TICK_MS))
                    playingSince = now
                    saveResume()
                    sinceFlush += TICK_MS
                    if (sinceFlush >= 60_000) { listeningStats.flush(); sinceFlush = 0 }
                }
            }
        } else if (playingSince > 0) {
            // Suma el último tramo escuchado y guarda todo al pausar
            listeningStats.add((SystemClock.elapsedRealtime() - playingSince).coerceIn(0, 2 * TICK_MS))
            playingSince = 0
            scope.launch { listeningStats.flush() }
        }
    }

    private suspend fun saveResume() {
        if (player.mediaItemCount == 0) return
        val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        settingsRepository.saveResume(ResumeState(ids, player.currentMediaItemIndex, player.currentPosition))
    }

    private fun saveResumeBlocking() {
        if (player.mediaItemCount == 0) return
        val state = ResumeState(
            (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId },
            player.currentMediaItemIndex, player.currentPosition,
        )
        kotlinx.coroutines.runBlocking { settingsRepository.saveResume(state) }
    }

    /** Restaura la última cola. Devuelve los items y la posición, o null. */
    private suspend fun loadResumeItems(): MediaSession.MediaItemsWithStartPosition? {
        val state = settingsRepository.loadResume() ?: return null
        if (library.songs.value.isEmpty()) {
            library.refresh()
        }
        val songs = library.byMediaIds(state.mediaIds)
        if (songs.isEmpty()) return null
        val currentId = state.mediaIds.getOrNull(state.index)
        val index = songs.indexOfFirst { it.mediaId == currentId }.takeIf { it >= 0 } ?: 0
        val pos = if (index == state.index) state.positionMs else 0L
        return MediaSession.MediaItemsWithStartPosition(songs.map { it.toMediaItem() }, index, pos)
    }

    private suspend fun restoreQueue(autoPlay: Boolean) {
        if (player.mediaItemCount > 0) return
        val r = loadResumeItems() ?: return
        if (player.mediaItemCount > 0) return
        player.setMediaItems(r.mediaItems, r.startIndex, r.startPositionMs)
        player.prepare()
        if (autoPlay) player.play()
    }

    // ---------------------------------------------------------------- sesión / Android Auto

    private val openVisualizerCommand = SessionCommand(ACTION_OPEN_VISUALIZER, android.os.Bundle.EMPTY)

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        /** Habilita el comando del botón "Visualizador" para todos los controladores (incluida la notificación). */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(openVisualizerCommand)
                .build()
            return MediaSession.ConnectionResult.accept(commands, MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
        }

        /** Botón "Visualizador": lo abre sobre el bloqueo (aunque se haya cerrado con la X). */
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction != ACTION_OPEN_VISUALIZER) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            LockscreenGate.onScreenOff() // el botón lo abre aunque se haya cerrado con la X
            runCatching {
                startActivity(Intent(this@PlaybackService, PlayerLaunchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        private val rootItem = MediaItem.Builder()
            .setMediaId(ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(getString(R.string.app_name))
                    .setIsBrowsable(true).setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build(),
            ).build()

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (parentId != ROOT_ID) return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(), params))
            val all = library.songs.value
            val from = (page * pageSize).coerceAtMost(all.size)
            val to = (from + pageSize).coerceAtMost(all.size)
            val items = all.subList(from, to).map { it.toMediaItem() }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val song = library.byMediaId(mediaId)
            return Futures.immediateFuture(
                if (song != null) LibraryResult.ofItem(song.toMediaItem(), null)
                else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE),
            )
        }

        /** Los controladores envían MediaItems sin URI: se reconstruyen desde la biblioteca. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.flatMap { item ->
                val query = item.requestMetadata.searchQuery
                when {
                    item.localConfiguration != null -> listOf(item)
                    // Búsqueda por voz (Android Auto / Asistente): "pon <canción o artista>"
                    !query.isNullOrBlank() -> LibraryOps.search(library.songs.value, query).take(50).map { it.toMediaItem() }
                    else -> listOfNotNull(library.byMediaId(item.mediaId)?.toMediaItem())
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        /** Reanudar desde Bluetooth / el sistema tras reiniciar. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                val r = loadResumeItems()
                if (r != null) future.set(r) else future.setException(IllegalStateException("Nada que reanudar"))
            }
            return future
        }
    }

    companion object {
        private const val ROOT_ID = "drmusic_root"
        private const val ACTION_OPEN_VISUALIZER = "com.drmusic.player.OPEN_VISUALIZER"
        private const val GAP_MS = 1500L
        private const val TICK_MS = 15_000L
    }
}
