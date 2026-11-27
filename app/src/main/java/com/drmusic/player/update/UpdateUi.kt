package com.drmusic.player.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.BuildConfig
import com.drmusic.player.R
import com.drmusic.player.ui.settings.ClickItem
import com.drmusic.player.ui.settings.SwitchItem

/** Sección "Actualizaciones" de Ajustes. */
@Composable
fun ColumnScope.UpdateSection(vm: UpdateViewModel, checkOnStart: Boolean, onCheckOnStart: (Boolean) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    SwitchItem(R.string.update_check_on_start, stringResource(R.string.update_check_on_start_desc), checkOnStart, onChange = onCheckOnStart)
    val subtitle = when (val s = state) {
        UpdateState.Idle -> stringResource(R.string.update_current, BuildConfig.VERSION_NAME)
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
        is UpdateState.Available -> stringResource(R.string.update_available, s.release.tag)
        is UpdateState.Downloading -> stringResource(R.string.update_downloading, (s.progress * 100).toInt())
        UpdateState.Verifying -> stringResource(R.string.update_verifying)
        UpdateState.Installing -> stringResource(R.string.update_installing)
        UpdateState.NeedsInstallPermission -> stringResource(R.string.update_needs_permission)
        is UpdateState.Error -> stringResource(R.string.update_error, s.message)
    }
    ClickItem(R.string.update_check_now, subtitle) {
        when (state) {
            is UpdateState.Available, UpdateState.NeedsInstallPermission -> vm.openDialog()
            UpdateState.Checking, is UpdateState.Downloading, UpdateState.Verifying, UpdateState.Installing -> {}
            else -> vm.checkNow()
        }
    }
    (state as? UpdateState.Downloading)?.let {
        LinearProgressIndicator(progress = { it.progress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
    }
}

/** Diálogo de nueva versión con changelog. */
@Composable
fun UpdateDialog(vm: UpdateViewModel) {
    val show by vm.showDialog.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (!show) return
    when (val s = state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.update_available, s.release.tag)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.update_changelog), style = MaterialTheme.typography.titleSmall)
                    Text(s.release.body?.takeIf { it.isNotBlank() } ?: s.release.name.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { vm.downloadAndInstall() }) { Text(stringResource(R.string.update_install)) } },
            dismissButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.update_later)) } },
        )
        is UpdateState.Downloading, UpdateState.Verifying, UpdateState.Installing -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Column {
                    Text(
                        when (s) {
                            is UpdateState.Downloading -> stringResource(R.string.update_downloading, (s.progress * 100).toInt())
                            UpdateState.Verifying -> stringResource(R.string.update_verifying)
                            else -> stringResource(R.string.update_installing)
                        },
                    )
                    if (s is UpdateState.Downloading) LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                    else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            },
            confirmButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.update_background)) } },
        )
        UpdateState.NeedsInstallPermission -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.update_title)) },
            text = { Text(stringResource(R.string.update_needs_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text(stringResource(R.string.open_settings)) }
            },
            dismissButton = { TextButton(onClick = vm::retry) { Text(stringResource(R.string.retry)) } },
        )
        is UpdateState.Error -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.update_title)) },
            text = { Text(stringResource(R.string.update_error, s.message)) },
            confirmButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.close)) } },
        )
        else -> {}
    }
}
