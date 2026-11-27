package com.drmusic.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8B9CFF), onPrimary = Color(0xFF0B1033),
    secondary = Color(0xFF5EEAD4), onSecondary = Color(0xFF00201C),
    tertiary = Color(0xFFF0ABFC),
    background = Color(0xFF0F1115), onBackground = Color(0xFFE6E8EE),
    surface = Color(0xFF15181E), onSurface = Color(0xFFE6E8EE),
    surfaceVariant = Color(0xFF1E222A), onSurfaceVariant = Color(0xFFA6ADBB),
    surfaceContainer = Color(0xFF181B22), surfaceContainerHigh = Color(0xFF1E222A),
    surfaceContainerHighest = Color(0xFF252A33), outline = Color(0xFF3A404C),
)

private val AmoledScheme = darkColorScheme(
    primary = Color(0xFF00E5A8), onPrimary = Color(0xFF00281C),
    secondary = Color(0xFFEDEDED), onSecondary = Color.Black,
    tertiary = Color(0xFF7DD3FC),
    background = Color.Black, onBackground = Color(0xFFF2F2F2),
    surface = Color.Black, onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF121212), onSurfaceVariant = Color(0xFF9E9E9E),
    surfaceContainer = Color(0xFF0A0A0A), surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF1A1A1A), outline = Color(0xFF2A2A2A),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    secondary = Color(0xFFDB2777), onSecondary = Color.White,
    tertiary = Color(0xFF0891B2),
    background = Color(0xFFF7F7FA), onBackground = Color(0xFF14151A),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14151A),
    surfaceVariant = Color(0xFFEDEEF3), onSurfaceVariant = Color(0xFF5B6070),
    surfaceContainer = Color(0xFFF1F2F6), surfaceContainerHigh = Color(0xFFEAEBF0),
    surfaceContainerHighest = Color(0xFFE2E4EA), outline = Color(0xFFC9CCD6),
)

private val NeonScheme = darkColorScheme(
    primary = Color(0xFF00FFAA), onPrimary = Color(0xFF111111),
    secondary = Color(0xFFFF3CAC), onSecondary = Color(0xFF111111),
    tertiary = Color(0xFF7CF7FF),
    background = Color(0xFF111111), onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF1A1A1A), onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF222222), onSurfaceVariant = Color(0xFFA8A8A8),
    surfaceContainer = Color(0xFF181818), surfaceContainerHigh = Color(0xFF202020),
    surfaceContainerHighest = Color(0xFF2A2A2A), outline = Color(0xFF333333),
)

private val SunsetScheme = darkColorScheme(
    primary = Color(0xFFFF7A59), onPrimary = Color(0xFF2B0A00),
    secondary = Color(0xFFFFC857), onSecondary = Color(0xFF2A1C00),
    tertiary = Color(0xFFC147E9),
    background = Color(0xFF1A1020), onBackground = Color(0xFFF7E9F0),
    surface = Color(0xFF221528), onSurface = Color(0xFFF7E9F0),
    surfaceVariant = Color(0xFF2D1D34), onSurfaceVariant = Color(0xFFC9AFC0),
    surfaceContainer = Color(0xFF26182D), surfaceContainerHigh = Color(0xFF2D1D34),
    surfaceContainerHighest = Color(0xFF36243E), outline = Color(0xFF4B3554),
)

/** Paleta del visualizador. `barColor(v)` recibe la magnitud 0..255 de la barra. */
@Immutable
class VisualizerPalette(
    val background: Color,
    val glow: Color,
    private val low: Color,
    private val high: Color,
    private val neonFormula: Boolean,
    /** Degradado de una paleta épica; vacío = colores del tema. */
    private val stops: List<Color> = emptyList(),
) {
    /** true si el usuario eligió una paleta propia del visualizador (no la del tema). */
    val isCustom: Boolean get() = stops.isNotEmpty()

    /** Color según la altura de la barra ([v] = 0..255). */
    fun barColor(v: Int): Color = when {
        stops.isNotEmpty() -> gradientAt(stops, v / 255f)
        // Fórmula exacta del visualizador web original: rgb(v+50, 255 - v/2, 150)
        neonFormula -> Color(red = (v + 50).coerceAtMost(255), green = 255 - v / 2, blue = 150)
        else -> lerp(low, high, (v / 255f).coerceIn(0f, 1f))
    }

    /** Color según la posición horizontal ([t] = 0..1), para estilos que pintan por posición. */
    fun positionColor(t: Float): Color =
        if (stops.isNotEmpty()) gradientAt(stops, t) else barColor((t * 255).toInt())
}

val LocalVisualizerPalette = staticCompositionLocalOf {
    VisualizerPalette(Color(0xFF1A1A1A), Color(0x3300FFAA), Color(0xFF00FFAA), Color(0xFFFF3CAC), true)
}

/** true si el tema activo es oscuro (útil para iconos de barras del sistema). */
val LocalIsDarkTheme = staticCompositionLocalOf { true }

private fun paletteFor(theme: AppTheme, scheme: ColorScheme, colors: VisualizerColors): VisualizerPalette = when {
    colors != VisualizerColors.THEME -> VisualizerPalette(
        background = if (theme.isDark == false) Color(0xFF14141C) else Color(0xFF0B0B12),
        glow = gradientAt(colors.stops, 0.6f).copy(alpha = 0.3f),
        low = colors.stops.first(),
        high = colors.stops.last(),
        neonFormula = false,
        stops = colors.stops,
    )
    theme == AppTheme.NEON -> VisualizerPalette(Color(0xFF1A1A1A), Color(0x3300FFAA), scheme.primary, scheme.secondary, true)
    else -> VisualizerPalette(
        background = scheme.surfaceContainer,
        glow = scheme.primary.copy(alpha = 0.2f),
        low = scheme.primary,
        high = scheme.tertiary,
        neonFormula = false,
    )
}

val DrMusicTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Black, fontSize = 36.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
)

val DrMusicShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun DrMusicTheme(
    theme: AppTheme,
    visualizerColors: VisualizerColors = VisualizerColors.THEME,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when (theme) {
        AppTheme.DARK -> DarkScheme
        AppTheme.AMOLED -> AmoledScheme
        AppTheme.LIGHT -> LightScheme
        AppTheme.NEON -> NeonScheme
        AppTheme.SUNSET -> SunsetScheme
        AppTheme.DYNAMIC ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else if (systemDark) DarkScheme else LightScheme
    }
    val isDark = theme.isDark ?: systemDark
    CompositionLocalProvider(
        LocalVisualizerPalette provides paletteFor(theme, scheme, visualizerColors),
        LocalIsDarkTheme provides isDark,
    ) {
        MaterialTheme(colorScheme = scheme, typography = DrMusicTypography, shapes = DrMusicShapes, content = content)
    }
}
