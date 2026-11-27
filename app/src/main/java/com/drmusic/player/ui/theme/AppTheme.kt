package com.drmusic.player.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.drmusic.player.R

/** Temas disponibles. El nombre (`name`) es lo que se guarda en DataStore. */
enum class AppTheme(@StringRes val label: Int, val isDark: Boolean?) {
    DARK(R.string.theme_dark, true),
    AMOLED(R.string.theme_amoled, true),
    LIGHT(R.string.theme_light, false),
    NEON(R.string.theme_neon, true),
    SUNSET(R.string.theme_sunset, true),

    /** Material You: sigue el modo claro/oscuro del sistema. */
    DYNAMIC(R.string.theme_dynamic, null);

    companion object {
        fun fromName(name: String?): AppTheme = entries.firstOrNull { it.name == name } ?: NEON
    }
}

/** Colores de muestra para el selector de temas (no dependen de Compose runtime). */
fun AppTheme.swatch(): List<Color> = when (this) {
    AppTheme.DARK -> listOf(Color(0xFF0F1115), Color(0xFF8B9CFF), Color(0xFF5EEAD4))
    AppTheme.AMOLED -> listOf(Color(0xFF000000), Color(0xFF00E5A8), Color(0xFFEDEDED))
    AppTheme.LIGHT -> listOf(Color(0xFFF7F7FA), Color(0xFF4F46E5), Color(0xFFDB2777))
    AppTheme.NEON -> listOf(Color(0xFF111111), Color(0xFF00FFAA), Color(0xFFFF3CAC))
    AppTheme.SUNSET -> listOf(Color(0xFF1A1020), Color(0xFFFF7A59), Color(0xFFFFC857))
    AppTheme.DYNAMIC -> listOf(Color(0xFF6750A4), Color(0xFF625B71), Color(0xFF7D5260))
}
