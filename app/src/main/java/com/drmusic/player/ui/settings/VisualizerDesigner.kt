package com.drmusic.player.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.visualizer.VisualizerStage
import com.drmusic.player.visualizer.effectiveLayout

private val layoutLabels = mapOf(
    VisualizerLayout.FLOATING to R.string.vl_floating,
    VisualizerLayout.AROUND_ART to R.string.vl_around_art,
    VisualizerLayout.ON_ART to R.string.vl_on_art,
    VisualizerLayout.LIVE_BACKGROUND to R.string.vl_live_background,
)

private val styleLabels = mapOf(
    VisualizerStyle.BARS to R.string.vis_bars,
    VisualizerStyle.MIRROR to R.string.vis_mirror,
    VisualizerStyle.CIRCLE to R.string.vis_circle,
    VisualizerStyle.WAVE to R.string.vis_wave,
    VisualizerStyle.NEON_PEAKS to R.string.vis_neon_peaks,
    VisualizerStyle.RADIAL to R.string.vis_radial,
    VisualizerStyle.LED to R.string.vis_led,
    VisualizerStyle.AURORA to R.string.vis_aurora,
    VisualizerStyle.PARTICLES to R.string.vis_particles,
    VisualizerStyle.CENTER_MIRROR to R.string.vis_center_mirror,
    VisualizerStyle.SPIRAL to R.string.vis_spiral,
    VisualizerStyle.RINGS to R.string.vis_rings,
    VisualizerStyle.MOUNTAIN to R.string.vis_mountain,
    VisualizerStyle.DOT_MATRIX to R.string.vis_dot_matrix,
    VisualizerStyle.STARBURST to R.string.vis_starburst,
    VisualizerStyle.DOUBLE_WAVE to R.string.vis_double_wave,
    VisualizerStyle.BLOCKS_3D to R.string.vis_blocks_3d,
    VisualizerStyle.PETALS to R.string.vis_petals,
    VisualizerStyle.BATTERY to R.string.vis_battery,
)

/**
 * Elegir diseño + estilo con vista previa en vivo (con la canción que suena).
 * No se guarda nada hasta tocar "Aplicar"; "Descartar" vuelve a lo guardado.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualizerDesigner(
    savedLayout: VisualizerLayout,
    savedStyle: VisualizerStyle,
    isPlaying: Boolean,
    song: Song?,
    onApply: (VisualizerLayout, VisualizerStyle) -> Unit,
) {
    var layout by remember(savedLayout) { mutableStateOf(savedLayout) }
    var style by remember(savedStyle) { mutableStateOf(savedStyle) }
    val changed = layout != savedLayout || style != savedStyle

    Column {
        // Vista previa: exactamente lo que se va a ver al aplicar
        VisualizerStage(
            isPlaying = isPlaying,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(300.dp)
                .clip(MaterialTheme.shapes.large)
                .background(Color(0xFF0B0B12))
                .padding(12.dp),
            artwork = { m, shape -> ArtworkImage(song, m, size = null, shape = shape) },
            layoutOverride = layout,
            styleOverride = style,
        )
        if (!isPlaying) Text(
            stringResource(R.string.vis_preview_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (effectiveLayout(style, layout) != layout) Text(
            stringResource(R.string.vis_circular_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )

        Text(
            stringResource(R.string.vis_layout_label), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
        )
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VisualizerLayout.entries.forEach { l ->
                FilterChip(l == layout, { layout = l }, { Text(stringResource(layoutLabels.getValue(l))) })
            }
        }
        Text(
            stringResource(R.string.vis_style_label), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
        )
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VisualizerStyle.entries.forEach { st ->
                FilterChip(st == style, { style = st }, { Text(stringResource(styleLabels.getValue(st))) })
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { layout = savedLayout; style = savedStyle }, enabled = changed) {
                Text(stringResource(R.string.discard))
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onApply(layout, style) }, enabled = changed) {
                Text(stringResource(if (changed) R.string.apply else R.string.applied), fontWeight = FontWeight.Bold)
            }
        }
    }
}
