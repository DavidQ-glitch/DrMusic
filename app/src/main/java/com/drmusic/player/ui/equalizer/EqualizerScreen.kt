package com.drmusic.player.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.audiofx.EqCapabilities
import com.drmusic.player.audiofx.EqPresets
import com.drmusic.player.ui.common.EmptyState
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EqualizerScreen(vm: EqualizerViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val caps by vm.caps.collectAsStateWithLifecycle()
    val eqState by vm.eq.collectAsStateWithLifecycle()
    val userPresets by vm.userPresets.collectAsStateWithLifecycle()
    var saveDialog by remember { mutableStateOf(false) }
    var deleteName by remember { mutableStateOf<String?>(null) }
    val eq = eqState

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.equalizer), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (eq != null) {
                IconButton(onClick = vm::resetAll) { Icon(Icons.Rounded.RestartAlt, stringResource(R.string.reset)) }
                Switch(checked = eq.enabled, onCheckedChange = vm::setEnabled, modifier = Modifier.padding(end = 12.dp))
            }
        }

        if (!caps.available || eq == null) {
            EmptyState(Icons.Rounded.GraphicEq, stringResource(R.string.eq_unavailable_title), stringResource(R.string.eq_unavailable_body))
            return@Column
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(bottom = LocalBottomInset.current + 24.dp)
                .alpha(if (eq.enabled) 1f else 0.55f),
        ) {
            // Presets
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                items(EqPresets.builtIn, key = { "b" + it.id }) { p ->
                    FilterChip(eq.presetName == "b:${p.id}", { vm.selectBuiltIn(p.id) }, { Text(stringResource(p.nameRes)) })
                }
                items(userPresets, key = { "u" + it.name }) { p ->
                    FilterChip(
                        selected = eq.presetName == "u:${p.name}",
                        onClick = { vm.selectUser(p) },
                        label = {
                            Text(
                                p.name,
                                modifier = Modifier.pointerInput(p.name) { detectTapGestures(onLongPress = { deleteName = p.name }, onTap = { vm.selectUser(p) }) },
                            )
                        },
                    )
                }
                itemsIndexedSystem(caps) { i, name ->
                    FilterChip(eq.presetName == "s:$name", { vm.selectSystem(i, name) }, { Text(name) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (eq.presetName == null) stringResource(R.string.eq_custom) else stringResource(R.string.eq_drag_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { saveDialog = true }) {
                    Icon(Icons.Rounded.Save, null)
                    Spacer(Modifier.padding(start = 6.dp))
                    Text(stringResource(R.string.eq_save_preset))
                }
            }

            ResponseCurve(caps, eq.bandLevels, vm::setBand, Modifier.fillMaxWidth().height(260.dp).padding(16.dp))

            // Efectos
            EffectSlider(R.string.eq_bass_boost, eq.bassBoost, 1000, caps.bassBoost, vm::setBass)
            EffectSlider(R.string.eq_virtualizer, eq.virtualizer, 1000, caps.virtualizer, vm::setVirtualizer)
            EffectSlider(R.string.eq_loudness, eq.loudnessGainMb, 1500, caps.loudness, vm::setLoudness)
            if (caps.loudness) Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.auto_level), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.auto_level_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(eq.autoLevel, vm::setAutoLevel)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.protect_clipping), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.protect_clipping_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(eq.protectClipping, vm::setProtectClipping)
            }
        }
    }

    if (saveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text(stringResource(R.string.eq_save_preset)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.name)) }) },
            confirmButton = { TextButton(onClick = { vm.saveCurrentAs(name); saveDialog = false }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    deleteName?.let { n ->
        AlertDialog(
            onDismissRequest = { deleteName = null },
            title = { Text(stringResource(R.string.eq_delete_preset_title, n)) },
            confirmButton = { TextButton(onClick = { vm.deleteUserPreset(n); deleteName = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleteName = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedSystem(
    caps: EqCapabilities,
    content: @Composable (Int, String) -> Unit,
) {
    caps.systemPresets.forEachIndexed { i, name -> item(key = "s$i$name") { content(i, name) } }
}

private fun formatHz(hz: Float): String =
    if (hz >= 1000) "${(hz / 100).roundToInt() / 10f}".removeSuffix(".0") + "k" else hz.roundToInt().toString()

/** Curva de respuesta interactiva: arrastrar los puntos sube/baja cada banda. */
@Composable
private fun ResponseCurve(caps: EqCapabilities, levels: List<Int>, onBand: (Int, Int) -> Unit, modifier: Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val haptic = LocalHapticFeedback.current
    val currentLevels by rememberUpdatedState(levels)
    var active by remember { mutableIntStateOf(-1) }
    val n = levels.size
    if (n == 0) return

    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            levels.forEachIndexed { i, mb ->
                Text(
                    (if (mb > 0) "+" else "") + "%.1f".format(mb / 100f),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (i == active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (i == active) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        Canvas(
            Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .pointerInput(caps) {
                    fun xOf(i: Int) = size.width * (i + 0.5f) / n
                    fun mbAt(y: Float): Int {
                        val t = 1f - (y / size.height).coerceIn(0f, 1f)
                        val raw = caps.minMb + t * (caps.maxMb - caps.minMb)
                        return ((raw / 50f).roundToInt() * 50) // pasos de 0.5 dB
                    }
                    detectDragGestures(
                        onDragStart = { o ->
                            active = (0 until n).minBy { abs(xOf(it) - o.x) }
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onBand(active, mbAt(o.y))
                        },
                        onDragEnd = { active = -1 },
                        onDragCancel = { active = -1 },
                    ) { change, _ ->
                        if (active >= 0) {
                            val mb = mbAt(change.position.y)
                            if (mb != currentLevels[active]) {
                                if (mb == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBand(active, mb)
                            }
                        }
                    }
                },
        ) {
            fun x(i: Int) = size.width * (i + 0.5f) / n
            fun y(mb: Int) = size.height * (1f - (mb - caps.minMb).toFloat() / (caps.maxMb - caps.minMb))
            // cuadrícula: 0 dB y líneas por banda
            drawLine(grid, Offset(0f, y(0)), Offset(size.width, y(0)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            for (i in 0 until n) drawLine(grid, Offset(x(i), 0f), Offset(x(i), size.height), 1f)

            val pts = levels.mapIndexed { i, mb -> Offset(x(i), y(mb)) }
            val curve = Path().apply {
                moveTo(0f, pts.first().y)
                lineTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val p0 = pts[i - 1]; val p1 = pts[i]
                    val mx = (p0.x + p1.x) / 2
                    cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                }
                lineTo(size.width, pts.last().y)
            }
            val fill = Path().apply { addPath(curve); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.35f), primary.copy(alpha = 0.02f))))
            drawPath(curve, Brush.horizontalGradient(listOf(primary, tertiary)), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            pts.forEachIndexed { i, p ->
                drawCircle(if (i == active) tertiary else primary, radius = if (i == active) 12.dp.toPx() else 8.dp.toPx(), center = p)
                drawCircle(androidx.compose.ui.graphics.Color.White, radius = 3.dp.toPx(), center = p)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            caps.centersHz.forEach { hz ->
                Text(
                    formatHz(hz) + "Hz", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EffectSlider(label: Int, value: Int, max: Int, supported: Boolean, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                if (supported) "${(value * 100f / max).roundToInt()}%" else stringResource(R.string.eq_not_supported),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(value.toFloat(), { onChange(it.roundToInt()) }, valueRange = 0f..max.toFloat(), enabled = supported)
    }
}
