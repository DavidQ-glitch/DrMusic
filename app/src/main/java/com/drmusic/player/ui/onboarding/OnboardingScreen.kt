package com.drmusic.player.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drmusic.player.R
import com.drmusic.player.data.media.Permissions
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onFinished() }
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(primary.copy(alpha = 0.18f), bg, bg)),
        ),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                if (pager.currentPage < 2) {
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(2) } }) { Text(stringResource(R.string.onb_skip)) }
                } else Spacer(Modifier.height(48.dp))
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> WelcomePage()
                    1 -> FeaturesPage()
                    else -> PermissionsPage()
                }
            }
            Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { i ->
                    val w by animateDpAsState(if (pager.currentPage == i) 28.dp else 8.dp, label = "dot")
                    val c by animateColorAsState(
                        if (pager.currentPage == i) primary else MaterialTheme.colorScheme.outline, label = "dotColor",
                    )
                    Box(Modifier.padding(end = 6.dp).height(8.dp).width(w).clip(CircleShape).background(c))
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    if (pager.currentPage < 2) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    else launcher.launch(Permissions.onboarding)
                }) {
                    Text(
                        stringResource(if (pager.currentPage < 2) R.string.onb_next else R.string.onb_grant),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedBars(Modifier.size(180.dp, 120.dp))
        Spacer(Modifier.height(40.dp))
        Text(stringResource(R.string.onb_title_1), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.onb_body_1), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FeaturesPage() {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.onb_title_2), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(28.dp))
        Feature(Icons.Rounded.Equalizer, R.string.onb_feat_eq)
        Feature(Icons.AutoMirrored.Rounded.QueueMusic, R.string.onb_feat_playlists)
        Feature(Icons.Rounded.Lock, R.string.onb_feat_lock)
        Feature(Icons.Rounded.Palette, R.string.onb_feat_themes)
    }
}

@Composable
private fun PermissionsPage() {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.onb_title_3), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.onb_body_3), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        Feature(Icons.Rounded.LibraryMusic, R.string.onb_perm_audio)
        Feature(Icons.Rounded.Notifications, R.string.onb_perm_notifications)
    }
}

@Composable
private fun Feature(icon: ImageVector, text: Int) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(16.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Barras animadas decorativas (no dependen del audio). */
@Composable
fun AnimatedBars(modifier: Modifier = Modifier, bars: Int = 9) {
    val t by rememberInfiniteTransition(label = "bars").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "t",
    )
    val start = MaterialTheme.colorScheme.primary
    val end = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        val gap = size.width * 0.04f
        val w = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val phase = (t * 2 * PI + i * 0.7).toFloat()
            val h = size.height * (0.25f + 0.75f * ((sin(phase) + 1f) / 2f))
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(start, end), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}
