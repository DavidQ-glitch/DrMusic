package com.drmusic.player.visualizer

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.domain.VisualizerStyle

/** Los estilos circulares solo lucen alrededor de la carátula: en una franja quedan chicos. */
fun effectiveLayout(style: VisualizerStyle, layout: VisualizerLayout): VisualizerLayout =
    if (style == VisualizerStyle.RADIAL || style == VisualizerStyle.CIRCLE) VisualizerLayout.AROUND_ART else layout

/**
 * Carátula + visualizador juntos, sin la caja negra, según el diseño elegido.
 * Ocupa todo el espacio que le den. [artwork] dibuja la carátula con el modificador
 * y la forma indicados (así cada pantalla conserva sus animaciones y sombras).
 */
@OptIn(UnstableApi::class)
@Composable
fun VisualizerStage(
    isPlaying: Boolean,
    modifier: Modifier,
    artwork: @Composable (Modifier, Shape) -> Unit,
    layoutOverride: VisualizerLayout? = null,
    styleOverride: VisualizerStyle? = null,
    artworkColors: List<Color>? = null,
) {
    val vm: VisualizerViewModel = hiltViewModel()
    val savedStyle by vm.style.collectAsStateWithLifecycle()
    val savedLayout by vm.layout.collectAsStateWithLifecycle()
    val style = styleOverride ?: savedStyle
    val layout = effectiveLayout(style, layoutOverride ?: savedLayout)
    val square = MaterialTheme.shapes.large

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = maxWidth
        val h = maxHeight
        when (layout) {
            // A · barras flotando debajo de la carátula, con reflejo (sin fondo)
            VisualizerLayout.FLOATING -> {
                val visH = (h * 0.18f).coerceIn(56.dp, 120.dp)
                val side = minOf(w, h - visH - 16.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    artwork(Modifier.size(side), square)
                    Spacer(Modifier.height(16.dp))
                    Visualizer(isPlaying, Modifier.width(side).height(visH), style, framed = false, artworkColors = artworkColors)
                }
            }
            // B · carátula redonda con el espectro radial alrededor (como en la pantalla bloqueada)
            VisualizerLayout.AROUND_ART -> {
                val side = minOf(w, h)
                Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                    // Versión en anillo del estilo elegido (onda, LED, partículas, aurora o barras radiales)
                    Visualizer(isPlaying, Modifier.fillMaxSize(), style, framed = false, artworkColors = artworkColors, ring = true)
                    artwork(Modifier.size(side * RADIAL_INNER * 0.95f), CircleShape)
                }
            }
            // C · el espectro sube desde el borde inferior de la carátula
            VisualizerLayout.ON_ART -> {
                val side = minOf(w, h)
                Box(Modifier.size(side)) {
                    artwork(Modifier.fillMaxSize(), square)
                    Box(
                        Modifier.fillMaxSize().clip(square),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(0.55f)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))),
                        )
                        Visualizer(isPlaying, Modifier.fillMaxWidth().fillMaxHeight(0.42f), style, framed = false, artworkColors = artworkColors)
                    }
                }
            }
            // D · barras gigantes y suaves de fondo, la carátula encima
            VisualizerLayout.LIVE_BACKGROUND -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Visualizer(
                        isPlaying, Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f },
                        style, framed = false, artworkColors = artworkColors,
                    )
                    artwork(Modifier.size(minOf(w, h) * 0.8f), square)
                }
            }
        }
    }
}
