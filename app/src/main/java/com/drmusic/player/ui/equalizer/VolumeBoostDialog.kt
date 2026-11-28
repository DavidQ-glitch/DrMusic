package com.drmusic.player.ui.equalizer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import kotlin.math.roundToInt

/** Acceso rápido a "Volumen extra" y al nivelador automático desde Reproduciendo. */
@Composable
fun VolumeBoostDialog(onDismiss: () -> Unit, vm: EqualizerViewModel = hiltViewModel()) {
    val eqState by vm.eq.collectAsStateWithLifecycle()
    val caps by vm.caps.collectAsStateWithLifecycle()
    val eq = eqState
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.volume_boost_title)) },
        text = {
            if (eq == null || !caps.loudness) {
                Text(stringResource(R.string.volume_boost_unavailable))
            } else Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.auto_level), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.auto_level_desc), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(eq.autoLevel, vm::setAutoLevel)
                }
                Row(Modifier.padding(top = 16.dp)) {
                    Text(stringResource(R.string.eq_loudness), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        "+%.1f dB".format(eq.loudnessGainMb / 100f), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(eq.loudnessGainMb.toFloat(), { vm.setLoudness((it / 50).roundToInt() * 50) }, valueRange = 0f..1500f)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.protect_clipping), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.protect_clipping_desc), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(eq.protectClipping, vm::setProtectClipping)
                }
                Text(
                    stringResource(R.string.volume_boost_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
