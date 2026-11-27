package com.drmusic.player.ui.tags

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.drmusic.player.R
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.tags.Id3
import com.drmusic.player.data.tags.TagEditorRepository
import com.drmusic.player.domain.Song
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TagEditorViewModel @Inject constructor(
    val repo: TagEditorRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    fun song(id: Long): Song? = library.byMediaId(id.toString())
}

@Composable
fun TagEditorScreen(songId: Long, vm: TagEditorViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val song = remember(songId) { vm.song(songId) }
    if (song == null) { LaunchedEffect(Unit) { actions.back() }; return }

    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    var cover by remember { mutableStateOf<ByteArray?>(null) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val okText = stringResource(R.string.tags_saved)
    val errText = stringResource(R.string.tags_error)

    fun edit() = Id3.Edit(
        title = title.trim().takeIf { it != song.title },
        artist = artist.trim().takeIf { it != song.artist },
        album = album.trim().takeIf { it != song.album },
        picture = cover?.let { it to "image/jpeg" },
    )

    var retryAfterGrant by remember { mutableStateOf(false) }
    fun doSave(onNeedsGrant: (android.content.IntentSender) -> Unit) {
        working = true
        scope.launch {
            try {
                vm.repo.save(song, edit())
                message = okText
            } catch (e: SecurityException) {
                // Android 10: el sistema pide confirmación con una excepción recuperable
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    onNeedsGrant(e.userAction.actionIntent.intentSender)
                } else message = errText + " " + (e.message ?: "")
            } catch (e: Exception) {
                message = errText + " " + (e.message ?: "")
            } finally { working = false }
        }
    }

    lateinit var grantLauncher: androidx.activity.result.ActivityResultLauncher<IntentSenderRequest>
    grantLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) doSave { grantLauncher.launch(IntentSenderRequest.Builder(it).build()) }
        retryAfterGrant = false
    }
    val legacyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) doSave { } else message = errText
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { cover = runCatching { vm.repo.prepareCover(uri) }.getOrNull() }
    }

    /** Pide permiso de escritura según la versión de Android y guarda. */
    fun save() {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val req = MediaStore.createWriteRequest(context.contentResolver, listOf(song.uri))
                grantLauncher.launch(IntentSenderRequest.Builder(req.intentSender).build())
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q ->
                doSave { grantLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED ->
                doSave { }
            else -> legacyPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.edit_tags), style = MaterialTheme.typography.titleLarge)
        }
        if (!vm.repo.canEdit(song)) {
            Text(stringResource(R.string.tags_only_mp3), modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = LocalBottomInset.current),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val c = cover
            if (c != null) {
                val bmp = remember(c) { BitmapFactory.decodeByteArray(c, 0, c.size)?.asImageBitmap() }
                if (bmp != null) Image(bmp, null, Modifier.size(180.dp).clip(MaterialTheme.shapes.large), contentScale = ContentScale.Crop)
            } else ArtworkImage(song, size = 180.dp, shape = MaterialTheme.shapes.large)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.tags_change_cover))
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.tags_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(artist, { artist = it }, label = { Text(stringResource(R.string.tags_artist)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            OutlinedTextField(album, { album = it }, label = { Text(stringResource(R.string.tags_album)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(20.dp))
            val e = edit()
            val changed = e.title != null || e.artist != null || e.album != null || e.picture != null
            Button(onClick = ::save, enabled = changed && !working && title.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                if (working) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.tags_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
