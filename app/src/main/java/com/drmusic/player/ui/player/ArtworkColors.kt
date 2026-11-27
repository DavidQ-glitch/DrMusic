package com.drmusic.player.ui.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.drmusic.player.data.media.artwork
import com.drmusic.player.domain.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class ArtworkColors(val accent: Color, val dark: Color, val muted: Color)

/** Colores dinámicos extraídos de la carátula (Palette). Cae al tema si no hay imagen. */
@Composable
fun rememberArtworkColors(song: Song?): ArtworkColors {
    val scheme = MaterialTheme.colorScheme
    val fallback = ArtworkColors(scheme.primary, scheme.surface, scheme.surfaceVariant)
    val context = LocalContext.current
    var colors by remember(song?.id) { mutableStateOf(fallback) }
    LaunchedEffect(song?.id, fallback) {
        if (song == null) { colors = fallback; return@LaunchedEffect }
        val request = ImageRequest.Builder(context).data(song.artwork()).size(160).allowHardware(false).build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        colors = if (bitmap == null) fallback else withContext(Dispatchers.Default) {
            val p = Palette.from(bitmap).maximumColorCount(16).generate()
            fun Int?.c(d: Color) = this?.let { Color(it) } ?: d
            ArtworkColors(
                accent = (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.dominantSwatch)?.rgb.c(fallback.accent),
                dark = (p.darkMutedSwatch ?: p.darkVibrantSwatch)?.rgb.c(fallback.dark),
                muted = (p.mutedSwatch ?: p.dominantSwatch)?.rgb.c(fallback.muted),
            )
        }
    }
    return colors
}
