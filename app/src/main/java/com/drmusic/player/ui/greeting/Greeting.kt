package com.drmusic.player.ui.greeting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.drmusic.player.R
import com.drmusic.player.domain.Greeting
import kotlinx.coroutines.delay

/**
 * Saludo de bienvenida al abrir la app: una frase distinta cada día, con tu nombre.
 * Aparece animado y se recoge solo a los pocos segundos (o al tocarlo).
 */
@Composable
fun GreetingBanner(
    name: String,
    profile: com.drmusic.player.ui.profile.Profile? = null,
    modifier: Modifier = Modifier,
) {
    // Una vez por apertura de la app (sobrevive a rotaciones)
    var visible by rememberSaveable { mutableStateOf(true) }
    val named = stringArrayResource(R.array.greetings_named).toList()
    val plain = stringArrayResource(R.array.greetings_plain).toList()
    val text = remember(name, named, plain) { Greeting.pick(named, plain, name) }
    LaunchedEffect(Unit) { delay(7_000); visible = false }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(600)) + expandVertically(tween(600)),
        exit = fadeOut(tween(500)) + shrinkVertically(tween(500)),
        modifier = modifier,
    ) {
        val brush = Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)),
        )
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
                .clip(MaterialTheme.shapes.large).background(brush)
                .clickable { visible = false }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (profile != null) com.drmusic.player.ui.profile.ProfileAvatar(profile, 44.dp)
            else Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                val accent = MaterialTheme.colorScheme.primary
                Text(
                    buildAnnotatedString {
                        // Resalta el nombre dentro de la frase
                        val i = if (name.isNotBlank()) text.indexOf(name.trim()) else -1
                        if (i < 0) append(text) else {
                            append(text.substring(0, i))
                            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Black)) { append(name.trim()) }
                            append(text.substring(i + name.trim().length))
                        }
                    },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Pregunta el nombre (se puede saltear). */
@Composable
fun NamePromptDialog(initial: String = "", onSave: (String) -> Unit, onSkip: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onSkip,
        icon = { Icon(Icons.Rounded.MusicNote, null) },
        title = { Text(stringResource(R.string.name_prompt_title)) },
        text = {
            Column {
                Text(stringResource(R.string.name_prompt_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.padding(top = 12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(30) }, singleLine = true,
                    label = { Text(stringResource(R.string.name_prompt_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onSkip) { Text(stringResource(R.string.name_prompt_skip)) } },
    )
}
