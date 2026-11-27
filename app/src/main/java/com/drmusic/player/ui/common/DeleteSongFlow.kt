package com.drmusic.player.ui.common

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.media3.common.util.UnstableApi
import com.drmusic.player.R
import com.drmusic.player.data.lyrics.LyricsRepository
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.playlist.PlaylistRepository
import com.drmusic.player.domain.Song
import com.drmusic.player.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(UnstableApi::class)
@HiltViewModel
class DeleteSongViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val playlists: PlaylistRepository,
    private val lyrics: LyricsRepository,
    private val player: PlayerConnection,
) : ViewModel() {

    /** Android 8–9: borra directamente (requiere permiso de escritura). */
    suspend fun deleteDirect(context: android.content.Context, song: Song): Boolean = withContext(Dispatchers.IO) {
        context.contentResolver.delete(song.uri, null, null) > 0
    }

    /** Después de borrar el archivo: lo saca de la cola, playlists, favoritos, estadísticas y de la lista. */
    suspend fun afterDeleted(song: Song) {
        player.removeEverywhere(song.mediaId)
        playlists.forgetSong(song.mediaId)
        lyrics.removeImported(song)
        library.refresh()
    }
}

/**
 * Eliminar una canción del teléfono: primero una advertencia propia y después la
 * confirmación del sistema (Android 10+). Al terminar, la canción desaparece de las listas.
 */
@Composable
fun DeleteSongFlow(song: Song, onDone: () -> Unit, vm: DeleteSongViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(R.string.delete_file_done, song.title)
    val failedText = stringResource(R.string.delete_file_failed)

    fun finish(ok: Boolean) {
        scope.launch {
            if (ok) vm.afterDeleted(song)
            Toast.makeText(context, if (ok) deletedText else failedText, Toast.LENGTH_SHORT).show()
            onDone()
        }
    }

    val systemConfirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) { onDone(); return@rememberLauncherForActivityResult }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) finish(true) // el sistema ya lo borró
        else scope.launch { finish(runCatching { vm.deleteDirect(context, song) }.getOrDefault(false)) } // Android 10: reintento
    }
    val legacyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { finish(false); return@rememberLauncherForActivityResult }
        scope.launch { finish(runCatching { vm.deleteDirect(context, song) }.getOrDefault(false)) }
    }

    fun delete() {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val req = MediaStore.createDeleteRequest(context.contentResolver, listOf(song.uri))
                systemConfirm.launch(IntentSenderRequest.Builder(req.intentSender).build())
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> scope.launch {
                try {
                    finish(vm.deleteDirect(context, song))
                } catch (e: RecoverableSecurityException) {
                    systemConfirm.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                } catch (_: Exception) {
                    finish(false)
                }
            }
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED ->
                scope.launch { finish(runCatching { vm.deleteDirect(context, song) }.getOrDefault(false)) }
            else -> legacyPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    AlertDialog(
        onDismissRequest = onDone,
        icon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.delete_file_title)) },
        text = { Text(stringResource(R.string.delete_file_body, song.title, song.artist)) },
        confirmButton = {
            TextButton(onClick = ::delete) {
                Text(stringResource(R.string.delete_file_confirm), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
    )
}
