package com.drmusic.player.data.media

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.di.AppScope
import com.drmusic.player.domain.LibraryOps
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fuente única de la biblioteca. Escanea MediaStore y se re-escanea sola cuando
 * MediaStore notifica cambios (p. ej. un MP3 recién descargado o un archivo borrado).
 */
@OptIn(FlowPreview::class)
@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: MediaStoreScanner,
    settings: SettingsRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private val raw = MutableStateFlow<List<Song>>(emptyList())
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** true tras el primer escaneo completo. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Canciones visibles (filtros de ajustes aplicados). */
    val songs: StateFlow<List<Song>> = combine(raw, settings.settings) { list, s ->
        LibraryOps.filter(list, s.excludedFolders, s.minDurationSec)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Todas las carpetas detectadas (incluye excluidas) para la pantalla de ajustes. */
    val allFolders: StateFlow<List<String>> = raw.map { a -> a.map { it.folder }.distinct().sorted() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutex = Mutex()
    private var observerRegistered = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            changes.tryEmit(Unit)
        }
    }

    init {
        // Ráfagas de notificaciones (descargas, copias masivas) → un solo re-escaneo.
        scope.launch { changes.debounce(800).collect { refresh() } }
    }

    /** Llamar cuando ya hay permiso de lectura de audio. Idempotente. */
    fun start() {
        if (!observerRegistered) {
            context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
            observerRegistered = true
        }
        scope.launch { refresh() }
    }

    suspend fun refresh() = mutex.withLock {
        _scanning.value = true
        try {
            val start = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) { scanner.scan() }
            raw.value = result
            Log.d(TAG, "Escaneo: ${result.size} canciones en ${System.currentTimeMillis() - start} ms")
        } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso para leer audio", e)
        } finally {
            _scanning.value = false
            _loaded.value = true
        }
    }

    fun byMediaId(id: String): Song? = id.toLongOrNull()?.let { l -> raw.value.firstOrNull { it.id == l } }
    fun byMediaIds(ids: List<String>): List<Song> {
        val map = raw.value.associateBy { it.mediaId }
        return ids.mapNotNull { map[it] }
    }

    private companion object { const val TAG = "LibraryRepository" }
}
