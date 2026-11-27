package com.drmusic.player.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerColorsTest {

    private val stops = listOf(Color.Red, Color.Green, Color.Blue)

    @Test
    fun `los extremos y el medio caen en los colores de la paleta`() {
        assertEquals(Color.Red, gradientAt(stops, 0f))
        assertEquals(Color.Green, gradientAt(stops, 0.5f))
        assertEquals(Color.Blue, gradientAt(stops, 1f))
        assertEquals(Color.Blue, gradientAt(stops, 7f)) // fuera de rango se recorta
    }

    @Test
    fun `todas las paletas epicas tienen al menos dos colores y el tema ninguno`() {
        assertTrue(VisualizerColors.THEME.stops.isEmpty())
        VisualizerColors.entries.filter { it != VisualizerColors.THEME }.forEach { assertTrue(it.name, it.stops.size >= 2) }
        assertEquals(VisualizerColors.THEME, VisualizerColors.fromName("no-existe"))
    }

    @Test
    fun `con paleta propia la barra usa el degradado por altura`() {
        val p = VisualizerPalette(Color.Black, Color.Black, Color.Black, Color.Black, false, stops)
        assertTrue(p.isCustom)
        assertEquals(Color.Red, p.barColor(0))
        assertEquals(Color.Blue, p.barColor(255))
    }
}
