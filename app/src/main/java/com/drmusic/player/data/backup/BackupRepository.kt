package com.drmusic.player.data.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.drmusic.player.data.db.FavoriteDao
import com.drmusic.player.data.db.FavoriteEntity
import com.drmusic.player.data.db.PlaylistDao
import com.drmusic.player.data.lyrics.LyricsRepository
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.playlist.M3u
import com.drmusic.player.data.playlist.PlaylistRepository
import com.drmusic.player.domain.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable data class BackupSong(val path: String, val fileName: String, val title: String, val artist: String)
@Serializable data class BackupPlaylist(val name: String, val songs: List<BackupSong>)
@Serializable data class BackupPref(val key: String, val type: String, val value: String)
@Serializable data class BackupLyric(val song: BackupSong, val text: String)

@Serializable
data class Backup(
    val format: Int = 1,
    val app: String = "Dr. Music",
    val createdAt: Long,
    val playlists: List<BackupPlaylist> = emptyList(),
    val favorites: List<BackupSong> = emptyList(),
    val prefs: List<BackupPref> = emptyList(),
    val lyrics: List<BackupLyric> = emptyList(),
)

data class RestoreResult(val playlists: Int, val favorites: Int, val songsMissing: Int, val settings: Int)

/** Conversión pura entre preferencias y texto (testeable). */
object BackupCodec {
    /** Claves que no se copian: dependen del teléfono o de la sesión. */
    private val SKIP = setOf("resume_ids", "resume_index", "resume_pos", "last_update_check")

    fun encodePrefs(map: Map<String, Any?>): List<BackupPref> = map.mapNotNull { (k, v) ->
        if (k in SKIP) return@mapNotNull null
        when (v) {
            is String -> BackupPref(k, "s", v)
            is Int -> BackupPref(k, "i", v.toString())
            is Boolean -> BackupPref(k, "b", v.toString())
            is Float -> BackupPref(k, "f", v.toString())
            is Long -> BackupPref(k, "l", v.toString())
            is Set<*> -> BackupPref(k, "ss", v.filterIsInstance<String>().joinToString("\n"))
            else -> null
        }
    }

    fun toSongRef(s: Song) = BackupSong(s.path, s.fileName, s.title, s.artist)

    /** Busca cada referencia en la biblioteca (ruta, nombre de archivo o "Artista - Título"). */
    fun match(refs: List<BackupSong>, library: List<Song>): List<Song?> = refs.map { r ->
        M3u.match(listOf(M3u.Entry(r.path.ifEmpty { r.fileName }, "${r.artist} - ${r.title}")), library).firstOrNull()
            ?: M3u.match(listOf(M3u.Entry(r.fileName, null)), library).firstOrNull()
    }
}

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DataStore<Preferences>,
    private val playlistDao: PlaylistDao,
    private val favorites: FavoriteDao,
    private val playlists: PlaylistRepository,
    private val library: LibraryRepository,
    private val lyrics: LyricsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    suspend fun export(target: Uri): Backup = withContext(Dispatchers.IO) {
        val songs = library.songs.value.associateBy { it.mediaId }
        val bySongId = library.songs.value.associateBy { it.id }
        val lists = playlistDao.observeSummaries().first().map { p ->
            BackupPlaylist(p.name, playlistDao.mediaIds(p.id).mapNotNull { songs[it]?.let(BackupCodec::toSongRef) })
        }
        val favs = favorites.observeIds().first().mapNotNull { songs[it]?.let(BackupCodec::toSongRef) }
        val prefs = BackupCodec.encodePrefs(store.data.first().asMap().mapKeys { it.key.name })
        val lrc = lyrics.importedFiles().mapNotNull { (id, text) -> bySongId[id]?.let { BackupLyric(BackupCodec.toSongRef(it), text) } }
        val backup = Backup(createdAt = System.currentTimeMillis(), playlists = lists, favorites = favs, prefs = prefs, lyrics = lrc)
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(json.encodeToString(backup).toByteArray()) }
            ?: error("No se pudo escribir el archivo")
        backup
    }

    suspend fun import(source: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().decodeToString() } ?: error("No se pudo leer el archivo")
        val backup = json.decodeFromString<Backup>(text)
        if (library.songs.value.isEmpty()) library.refresh()
        val lib = library.songs.value
        var missing = 0

        backup.playlists.forEach { p ->
            val found = BackupCodec.match(p.songs, lib)
            missing += found.count { it == null }
            playlists.create(p.name, found.filterNotNull())
        }
        val favs = BackupCodec.match(backup.favorites, lib)
        missing += favs.count { it == null }
        val now = System.currentTimeMillis()
        favs.filterNotNull().forEach { favorites.add(FavoriteEntity(it.mediaId, now)) }

        backup.lyrics.forEach { l -> BackupCodec.match(listOf(l.song), lib).first()?.let { lyrics.restoreImported(it.id, l.text) } }

        store.edit { p ->
            backup.prefs.forEach { pr ->
                runCatching {
                    when (pr.type) {
                        "s" -> p[stringPreferencesKey(pr.key)] = pr.value
                        "i" -> p[intPreferencesKey(pr.key)] = pr.value.toInt()
                        "b" -> p[booleanPreferencesKey(pr.key)] = pr.value.toBoolean()
                        "f" -> p[floatPreferencesKey(pr.key)] = pr.value.toFloat()
                        "l" -> p[longPreferencesKey(pr.key)] = pr.value.toLong()
                        "ss" -> p[stringSetPreferencesKey(pr.key)] = pr.value.split("\n").filter { it.isNotEmpty() }.toSet()
                    }
                }
            }
        }
        RestoreResult(backup.playlists.size, favs.count { it != null }, missing, backup.prefs.size)
    }
}
