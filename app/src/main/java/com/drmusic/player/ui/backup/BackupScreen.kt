package com.drmusic.player.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.drmusic.player.R
import com.drmusic.player.data.backup.BackupRepository
import com.drmusic.player.ui.common.LocalAppActions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Working : BackupUiState
    data class Exported(val playlists: Int, val favorites: Int) : BackupUiState
    data class Restored(val playlists: Int, val favorites: Int, val missing: Int) : BackupUiState
    data class Failed(val message: String) : BackupUiState
}

@HiltViewModel
class BackupViewModel @Inject constructor(private val repo: BackupRepository) : ViewModel() {
    private val _state = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val state = _state.asStateFlow()

    fun export(uri: android.net.Uri) = viewModelScope.launch {
        _state.value = BackupUiState.Working
        _state.value = runCatching { repo.export(uri) }
            .fold({ BackupUiState.Exported(it.playlists.size, it.favorites.size) }, { BackupUiState.Failed(it.message ?: "") })
    }

    fun import(uri: android.net.Uri) = viewModelScope.launch {
        _state.value = BackupUiState.Working
        _state.value = runCatching { repo.import(uri) }
            .fold({ BackupUiState.Restored(it.playlists, it.favorites, it.songsMissing) }, { BackupUiState.Failed(it.message ?: "") })
    }

    fun dismiss() { _state.value = BackupUiState.Idle }
}

@Composable
fun BackupScreen(vm: BackupViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::export) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirmImport = it }
    val fileName = "DrMusic-copia-" + SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date()) + ".json"

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.backup_body), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(24.dp))
            Button(onClick = { exporter.launch(fileName) }, modifier = Modifier.fillMaxWidth(), enabled = state != BackupUiState.Working) {
                Icon(Icons.Rounded.CloudUpload, null); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.backup_export), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { importer.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(), enabled = state != BackupUiState.Working,
            ) {
                Icon(Icons.Rounded.CloudDownload, null); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.backup_import), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state == BackupUiState.Working) {
                Spacer(Modifier.height(24.dp))
                CircularProgressIndicator(Modifier.size(32.dp).align(Alignment.CenterHorizontally))
            }
        }
    }

    confirmImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmImport = null },
            title = { Text(stringResource(R.string.backup_import)) },
            text = { Text(stringResource(R.string.backup_import_confirm)) },
            confirmButton = { TextButton(onClick = { confirmImport = null; vm.import(uri) }) { Text(stringResource(R.string.backup_restore)) } },
            dismissButton = { TextButton(onClick = { confirmImport = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val message = when (val s = state) {
        is BackupUiState.Exported -> stringResource(R.string.backup_exported, s.playlists, s.favorites)
        is BackupUiState.Restored -> stringResource(R.string.backup_restored, s.playlists, s.favorites) +
            (if (s.missing > 0) "\n" + stringResource(R.string.backup_missing, s.missing) else "")
        is BackupUiState.Failed -> stringResource(R.string.backup_failed, s.message)
        else -> null
    }
    message?.let {
        AlertDialog(
            onDismissRequest = vm::dismiss,
            title = { Text(stringResource(R.string.backup_title)) },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.close)) } },
        )
    }
}
