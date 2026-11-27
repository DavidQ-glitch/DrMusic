package com.drmusic.player.visualizer

import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.domain.VisualizerStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class VisualizerStageTest {

    @Test
    fun `los estilos circulares siempre van alrededor de la caratula`() {
        VisualizerLayout.entries.forEach { layout ->
            assertEquals(VisualizerLayout.AROUND_ART, effectiveLayout(VisualizerStyle.RADIAL, layout))
            assertEquals(VisualizerLayout.AROUND_ART, effectiveLayout(VisualizerStyle.CIRCLE, layout))
        }
    }

    @Test
    fun `los estilos de barras respetan el diseno elegido`() {
        VisualizerLayout.entries.forEach { layout ->
            assertEquals(layout, effectiveLayout(VisualizerStyle.NEON_PEAKS, layout))
            assertEquals(layout, effectiveLayout(VisualizerStyle.PARTICLES, layout))
        }
    }
}
