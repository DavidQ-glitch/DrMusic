package com.drmusic.player.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.BuildConfig
import com.drmusic.player.R
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.domain.BottomBarStyle
import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.player.PlayerViewModel
import com.drmusic.player.ui.player.SleepTimerDialog
import com.drmusic.player.ui.player.SpeedDialog
import com.drmusic.player.ui.theme.AppTheme
import com.drmusic.player.ui.theme.VisualizerColors
import com.drmusic.player.ui.theme.swatch
import com.drmusic.player.visualizer.Visualizer
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    updateSection: @Composable ColumnScope.(checkOnStart: Boolean, onCheckOnStart: (Boolean) -> Unit) -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val actions = LocalAppActions.current
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val player: PlayerViewModel = hiltViewModel(androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity)
    val playerState by player.state.collectAsStateWithLifecycle()

    var showFolders by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showOverlayInfo by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var pickingAvatar by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomInset.current + 24.dp)) {

            Section(R.string.set_appearance) {
                ClickItem(R.string.set_your_name, s.userName.ifBlank { stringResource(R.string.set_your_name_empty) }) { editingName = true }
                ClickItem(R.string.profile_picture, stringResource(R.string.profile_picture_desc)) { pickingAvatar = true }
                Label(R.string.set_theme)
                ThemePicker(s.theme, vm::setTheme)
                Label(R.string.set_bottom_bar)
                BottomBarPicker(s.bottomBarStyle, vm::setBottomBarStyle)
                Label(R.string.set_visualizer_colors)
                VisualizerColorsPicker(s.visualizerColors, vm::setVisualizerColors)
                Label(R.string.set_visualizer_layout)
                VisualizerDesigner(s.visualizerLayout, s.visualizerStyle, playerState.isPlaying, playerState.current) { l, st ->
                    vm.setVisualizerLayout(l); vm.setVisualizer(st)
                }
            }

            Section(R.string.set_playback) {
                // Enganchar temas: el final de una canción se mezcla con el inicio de la siguiente
                val mixOn = s.crossfadeSec > 0
                SwitchItem(R.string.set_mix, stringResource(R.string.set_mix_desc), mixOn, onChange = vm::setMixEnabled)
                if (mixOn) {
                    var mix by remember(s.mixLengthSec) { mutableFloatStateOf(s.mixLengthSec.toFloat()) }
                    SliderItem(
                        R.string.set_mix_length,
                        stringResource(R.string.seconds_value, mix.roundToInt()),
                        mix, 1f..5f, 3, { mix = it }, { vm.setMixLength(mix.roundToInt()) },
                    )
                }
                SwitchItem(
                    R.string.set_gapless,
                    stringResource(if (s.crossfadeSec > 0) R.string.set_gapless_disabled else R.string.set_gapless_desc),
                    s.gapless && s.crossfadeSec == 0, enabled = s.crossfadeSec == 0, onChange = vm::setGapless,
                )
                ClickItem(R.string.sleep_timer, stringResource(R.string.set_sleep_desc)) { showSleep = true }
                ClickItem(R.string.speed_and_pitch, "%.2fx · %.2fx".format(s.playbackSpeed, s.playbackPitch)) { showSpeed = true }
            }

            Section(R.string.set_library) {
                var md by remember(s.minDurationSec) { mutableFloatStateOf(s.minDurationSec.toFloat()) }
                SliderItem(
                    R.string.set_min_duration,
                    stringResource(R.string.seconds_value, md.roundToInt()) + " · " + stringResource(R.string.set_min_duration_desc),
                    md, 0f..120f, 23, { md = it }, { vm.setMinDuration(md.roundToInt()) },
                )
                ClickItem(
                    R.string.set_excluded_folders,
                    if (s.excludedFolders.isEmpty()) stringResource(R.string.none) else s.excludedFolders.joinToString { it.substringAfterLast('/') },
                ) { showFolders = true }
                ClickItem(R.string.set_rescan, stringResource(if (scanning) R.string.scanning else R.string.set_rescan_desc)) { vm.rescan() }
                ClickItem(R.string.backup_title, stringResource(R.string.backup_settings_desc)) { actions.openBackup() }
            }

            Section(R.string.set_battery) {
                SwitchItem(R.string.set_battery_saver, stringResource(R.string.set_battery_saver_desc), s.batterySaver, onChange = vm::setBatterySaver)
                ClickItem(R.string.set_battery_system, stringResource(R.string.set_battery_system_desc)) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }

            Section(R.string.set_lockscreen) {
                SwitchItem(R.string.set_lockscreen_player, stringResource(R.string.set_lockscreen_desc), s.lockscreenPlayer) { on ->
                    vm.setLockscreen(on)
                    if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) showOverlayInfo = true
                }
                Label(R.string.set_lockscreen_visualizer_layout)
                VisualizerDesigner(s.lockscreenVisualizerLayout, s.lockscreenVisualizerStyle, playerState.isPlaying, playerState.current) { l, st ->
                    vm.setLockscreenVisualizerLayout(l); vm.setLockscreenVisualizer(st)
                }
            }

            Section(R.string.set_updates) {
                updateSection(s.checkUpdatesOnStart, vm::setCheckUpdates)
            }

            Section(R.string.set_about) {
                ClickItem(R.string.about_title, stringResource(R.string.about_settings_desc)) { actions.openAbout() }
                ClickItem(R.string.set_version, BuildConfig.VERSION_NAME) {}
                ClickItem(R.string.set_licenses, stringResource(R.string.set_licenses_desc)) { showLicenses = true }
            }
        }
    }

    if (showSleep) SleepTimerDialog(player) { showSleep = false }
    if (showSpeed) SpeedDialog(player) { showSpeed = false }
    if (showFolders) FoldersDialog(vm, s.excludedFolders) { showFolders = false }
    if (showOverlayInfo) AlertDialog(
        onDismissRequest = { showOverlayInfo = false },
        title = { Text(stringResource(R.string.set_overlay_title)) },
        text = { Text(stringResource(R.string.set_overlay_body)) },
        confirmButton = {
            TextButton(onClick = {
                showOverlayInfo = false
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }) { Text(stringResource(R.string.open_settings)) }
        },
        dismissButton = { TextButton(onClick = { showOverlayInfo = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickingAvatar) com.drmusic.player.ui.profile.AvatarPickerSheet(onDismiss = { pickingAvatar = false })
    if (editingName) com.drmusic.player.ui.greeting.NamePromptDialog(
        initial = s.userName,
        onSave = { vm.setUserName(it); editingName = false },
        onSkip = { editingName = false },
    )
    if (showLicenses) AlertDialog(
        onDismissRequest = { showLicenses = false },
        title = { Text(stringResource(R.string.set_licenses)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(OPEN_SOURCE) { (name, license) ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(stringResource(R.string.close)) } },
    )
}

private val OPEN_SOURCE = listOf(
    "AndroidX (Compose, Media3, Room, DataStore, Navigation, Lifecycle, Palette, SplashScreen)" to "Apache License 2.0 · The Android Open Source Project",
    "Dagger / Hilt" to "Apache License 2.0 · Google",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0 · JetBrains",
    "Coil" to "Apache License 2.0 · Coil Contributors",
    "Reorderable (sh.calvin.reorderable)" to "Apache License 2.0 · Calvin Liang",
    "Material Symbols / Icons" to "Apache License 2.0 · Google",
)

@Composable
fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        Text(
            stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        content()
        HorizontalDivider(Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    }
}

@Composable
private fun Label(text: Int) = Text(
    stringResource(text), style = MaterialTheme.typography.titleSmall,
    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
)

@Composable
fun ClickItem(title: Int, subtitle: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        if (!subtitle.isNullOrEmpty()) Text(
            subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SwitchItem(title: Int, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp).alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SliderItem(
    title: Int, value: String, current: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    onChange: (Float) -> Unit, onDone: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value.substringBefore(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        value.substringAfter(" · ", "").takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(current, onChange, valueRange = range, steps = steps, onValueChangeFinished = onDone)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(current: AppTheme, onPick: (AppTheme) -> Unit) {
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppTheme.entries.forEach { t ->
            if (t == AppTheme.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@forEach
            val c = t.swatch()
            val selected = t == current
            Column(
                Modifier.width(100.dp).clip(MaterialTheme.shapes.medium)
                    .border(
                        BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        MaterialTheme.shapes.medium,
                    )
                    .clickable { onPick(t) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.small).background(c[0]),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c[1], c[2]))))
                        Box(Modifier.size(18.dp).clip(CircleShape).background(c[2]))
                    }
                    if (selected) Icon(Icons.Rounded.Check, null, tint = c[1], modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(t.label), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Diseño del visualizador respecto de la carátula (flotante, alrededor, sobre la carátula o de fondo). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualizerLayoutPicker(current: VisualizerLayout, onPick: (VisualizerLayout) -> Unit) {
    val labels = mapOf(
        VisualizerLayout.FLOATING to R.string.vl_floating,
        VisualizerLayout.AROUND_ART to R.string.vl_around_art,
        VisualizerLayout.ON_ART to R.string.vl_on_art,
        VisualizerLayout.LIVE_BACKGROUND to R.string.vl_live_background,
    )
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VisualizerLayout.entries.forEach { l ->
            FilterChip(l == current, { onPick(l) }, { Text(stringResource(labels.getValue(l))) })
        }
    }
}

/** Estilo de la base de la pantalla: cómo se separa la lista del mini-reproductor y los botones de Android. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomBarPicker(current: BottomBarStyle, onPick: (BottomBarStyle) -> Unit) {
    val labels = mapOf(
        BottomBarStyle.SOLID to R.string.bb_solid,
        BottomBarStyle.FADE to R.string.bb_fade,
        BottomBarStyle.INTEGRATED to R.string.bb_integrated,
        BottomBarStyle.GLASS to R.string.bb_glass,
    )
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BottomBarStyle.entries.forEach { st ->
            FilterChip(st == current, { onPick(st) }, { Text(stringResource(labels.getValue(st))) })
        }
    }
}

/** Paletas épicas del visualizador: cada opción muestra su degradado. Aplica en la app y en la pantalla bloqueada. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualizerColorsPicker(current: VisualizerColors, onPick: (VisualizerColors) -> Unit) {
    val themeStops = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VisualizerColors.entries.forEach { c ->
            val selected = c == current
            val stops = c.stops.ifEmpty { themeStops }
            Column(
                Modifier.width(76.dp).clip(MaterialTheme.shapes.medium).clickable { onPick(c) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(40.dp).clip(MaterialTheme.shapes.small)
                        .background(Brush.horizontalGradient(stops))
                        .border(
                            BorderStroke(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.Transparent),
                            MaterialTheme.shapes.small,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(Icons.Rounded.Check, null, tint = androidx.compose.ui.graphics.Color.White)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(c.label), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

private val visualizerLabels = mapOf(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualizerPicker(current: VisualizerStyle, isPlaying: Boolean, onPick: (VisualizerStyle) -> Unit) {
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VisualizerStyle.entries.forEach { st ->
            FilterChip(st == current, { onPick(st) }, { Text(stringResource(visualizerLabels.getValue(st))) })
        }
    }
    val height = if (current.isCircular) 200.dp else 120.dp
    Visualizer(isPlaying, Modifier.padding(16.dp).fillMaxWidth().height(height), styleOverride = current)
    if (!isPlaying) Text(
        stringResource(R.string.vis_preview_hint), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun FoldersDialog(vm: SettingsViewModel, excluded: Set<String>, onDismiss: () -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    var selection by remember { mutableStateOf(excluded) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_excluded_folders)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(folders) { f ->
                    Row(
                        Modifier.fillMaxWidth().clickable { selection = if (f in selection) selection - f else selection + f }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(f in selection, { selection = if (it) selection + f else selection - f })
                        Column {
                            Text(f.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge)
                            Text(f, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.setExcluded(selection); onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
