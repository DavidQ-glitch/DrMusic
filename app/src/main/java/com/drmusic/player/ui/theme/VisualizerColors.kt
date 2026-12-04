package com.drmusic.player.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.drmusic.player.R

/**
 * Paletas del visualizador, independientes del tema de la app.
 * Cada una es un degradado de varios colores: de las barras bajas (primer color)
 * a las altas (último color). THEME = usar los colores del tema activo.
 */
enum class VisualizerColors(@StringRes val label: Int, val stops: List<Color>) {
    THEME(R.string.vc_theme, emptyList()),
    GALAXY(R.string.vc_galaxy, listOf(Color(0xFF7A2BD8), Color(0xFF4A4DF5), Color(0xFF2F8BFF), Color(0xFF3FE0FF))),
    CYBER(R.string.vc_cyber, listOf(Color(0xFFFF5FB4), Color(0xFFB28BE0), Color(0xFF7FB0F0), Color(0xFF43E6E6))),
    OCEAN(R.string.vc_ocean, listOf(Color(0xFF1E2BFF), Color(0xFF0077FF), Color(0xFF00B4FF), Color(0xFF7CF7FF))),
    NEBULA(R.string.vc_nebula, listOf(Color(0xFF3A1C9C), Color(0xFF6A2CF5), Color(0xFFB44BFF), Color(0xFFFF4FD8))),
    ELECTRIC(R.string.vc_electric, listOf(Color(0xFF00C6FF), Color(0xFF3D7BFF), Color(0xFF5B6CFF), Color(0xFFB14BFF))),
    SYNTHWAVE(R.string.vc_synthwave, listOf(Color(0xFF2E5BFF), Color(0xFF7A3CFF), Color(0xFFC23CFF), Color(0xFFFF2E97))),
    BOREAL(R.string.vc_boreal, listOf(Color(0xFF39FF9F), Color(0xFF00D4FF), Color(0xFF5B7CFF), Color(0xFF9B5CFF))),
    FIRE(R.string.vc_fire, listOf(Color(0xFFFF1E1E), Color(0xFFFF6A00), Color(0xFFFFB300), Color(0xFFFFF35C))),
    LAVA(R.string.vc_lava, listOf(Color(0xFF5A0000), Color(0xFFB30000), Color(0xFFFF4500), Color(0xFFFFA200))),
    ICE(R.string.vc_ice, listOf(Color(0xFF2A6CFF), Color(0xFF5FB8FF), Color(0xFFA8E6FF), Color(0xFFFFFFFF))),
    RAINBOW(R.string.vc_rainbow, listOf(Color(0xFFFF3B3B), Color(0xFFFFB800), Color(0xFF3BFF6F), Color(0xFF2FB5FF), Color(0xFFB84BFF)));

    companion object {
        fun fromName(name: String?, default: VisualizerColors = THEME): VisualizerColors =
            entries.firstOrNull { it.name == name } ?: default
    }
}

/** Color en la posición [t] (0..1) de un degradado de varios colores. */
fun gradientAt(stops: List<Color>, t: Float): Color {
    if (stops.isEmpty()) return Color.White
    if (stops.size == 1) return stops[0]
    val pos = t.coerceIn(0f, 1f) * (stops.size - 1)
    val i = pos.toInt().coerceAtMost(stops.size - 2)
    return lerp(stops[i], stops[i + 1], pos - i)
}
