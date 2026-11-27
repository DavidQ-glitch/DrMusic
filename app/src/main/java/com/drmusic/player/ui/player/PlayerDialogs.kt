package com.drmusic.player.ui.player

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.playback.SleepTimerState
import com.drmusic.player.ui.common.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun SleepTimerDialog(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val state by vm.sleep.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state) { while (true) { now = SystemClock.elapsedRealtime(); delay(1000) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer)) },
        text = {
            Column {
                when (val s = state) {
                    is SleepTimerState.At -> Text(
                        stringResource(R.string.sleep_remaining, formatDuration(s.endElapsedRealtime - now)),
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp),
                    )
                    SleepTimerState.EndOfTrack -> Text(
                        stringResource(R.string.sleep_end_of_track_active),
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp),
                    )
                    SleepTimerState.Off -> {}
                }
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    Option(pluralStringResource(R.plurals.minutes, m, m)) { vm.sleepIn(m); onDismiss() }
                }
                Option(stringResource(R.string.sleep_end_of_track)) { vm.sleepEndOfTrack(); onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            if (state != SleepTimerState.Off) TextButton(onClick = { vm.cancelSleep(); onDismiss() }) { Text(stringResource(R.string.sleep_cancel)) }
        },
    )
}

@Composable
private fun Option(text: String, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
fun SpeedDialog(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val current by vm.speedPitch.collectAsStateWithLifecycle()
    var speed by remember { mutableFloatStateOf(current.first) }
    var pitch by remember { mutableFloatStateOf(current.second) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.speed_and_pitch)) },
        text = {
            Column {
                Text(stringResource(R.string.speed_value, speed))
                Slider(speed, { speed = (it * 20).roundToInt() / 20f; vm.setSpeedPitch(speed, pitch) }, valueRange = 0.5f..2f)
                Text(stringResource(R.string.pitch_value, pitch))
                Slider(pitch, { pitch = (it * 20).roundToInt() / 20f; vm.setSpeedPitch(speed, pitch) }, valueRange = 0.5f..2f)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            TextButton(onClick = { speed = 1f; pitch = 1f; vm.setSpeedPitch(1f, 1f) }) { Text(stringResource(R.string.reset)) }
        },
    )
}
