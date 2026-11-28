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
    @Inject lateinit var preampGain: com.drmusic.player.audiofx.PreampGain
    @Inject lateinit var hooks: PlaybackHooks
    @Inject lateinit var listeningStats: com.drmusic.player.data.stats.ListeningStatsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var crossfade: CrossfadeController
    @Volatile private var settings = AppSettings()
    private var gapJob: Job? = null

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    /**
     * Cadena de audio: medición (visualizador y nivelador, sobre la señal original) y luego
     * el pre-amplificador que deja margen al ecualizador. Cada reproductor necesita la suya.
     */
    private fun renderersFactory(withTap: Boolean) = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
            context: android.content.Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink {
            val preamp = com.drmusic.player.audiofx.PreampAudioProcessor(preampGain)
            val processors: Array<androidx.media3.common.audio.AudioProcessor> =
                if (withTap) arrayOf(TeeAudioProcessor(audioTap), preamp) else arrayOf(preamp)
            return DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setAudioProcessors(processors)
                .build()
        }
    }

    override fun onCreate() {
        super.onCreate()

        player = ExoPlayer.Builder(this, renderersFactory(withTap = true))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        crossfade = CrossfadeController(this, player, audioAttributes, scope, { renderersFactory(withTap = false) }) {
            settings.crossfadeSec * 1000L
        }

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
                settings = s
                player.playbackParameters = PlaybackParameters(s.playbackSpeed, s.playbackPitch)
            }
        }
        crossfade.start()
        ContextCompat.registerReceiver(
            this, screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        observeSleepTimer()
        startResumeSaver()
        scope.launch { restoreQueue(autoPlay = false) }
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
            } else if (crossfade.isFading) {
                crossfade.cancelFade() // salto manual durante el fundido
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                if (crossfade.isFading && !player.playWhenReady) crossfade.cancelFade()
                scope.launch { saveResume() }
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            hooks.onAudioSessionId(audioSessionId)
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

    private fun startResumeSaver() {
        scope.launch {
            while (isActive) {
                delay(15_000)
                if (player.isPlaying) saveResume()
            }
        }
        // Tiempo escuchado para "Tu resumen": suma solo mientras suena, guarda cada minuto
        scope.launch {
            var last = SystemClock.elapsedRealtime()
            var sinceFlush = 0L
            while (isActive) {
                delay(5_000)
                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - last).coerceIn(0, 10_000)
                last = now
                if (player.isPlaying) listeningStats.add(elapsed)
                sinceFlush += elapsed
                if (sinceFlush >= 60_000 || !player.isPlaying) { listeningStats.flush(); sinceFlush = 0 }
            }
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
    }
}
