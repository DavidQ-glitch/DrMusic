package com.drmusic.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drmusic.player.domain.LibraryOps
import kotlinx.coroutines.launch

/** Letras del índice: "#" agrupa números y símbolos. */
val INDEX_LETTERS: List<Char> = listOf('#') + ('A'..'Z').toList()

/** Letra del índice para un texto (sin tildes; números y símbolos → '#'). */
fun indexLetter(text: String): Char {
    val c = LibraryOps.normalize(text).trimStart().firstOrNull()?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}

/** Posición del primer elemento cuya letra es ≥ [letter] (o el último si no hay). */
fun firstIndexFor(keys: List<Char>, letter: Char): Int {
    if (keys.isEmpty()) return 0
    val target = INDEX_LETTERS.indexOf(letter)
    val i = keys.indexOfFirst { INDEX_LETTERS.indexOf(it) >= target }
    return if (i >= 0) i else keys.lastIndex
}

/**
 * Barra A–Z a la derecha de la lista: tocar o arrastrar salta a la letra.
 * [keys] = letra de cada elemento de la lista, en el mismo orden. [headerItems] = items
 * que hay antes del primer elemento (p. ej. la fila de "Aleatorio").
 */
@Composable
fun FastScroller(
    listState: LazyListState,
    keys: List<Char>,
    headerItems: Int,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var active by remember { mutableStateOf<Char?>(null) }
    var barHeight by remember { mutableStateOf(1f) }

    fun jump(y: Float) {
        val idx = ((y / barHeight) * INDEX_LETTERS.size).toInt().coerceIn(0, INDEX_LETTERS.lastIndex)
        val letter = INDEX_LETTERS[idx]
        if (letter != active) {
            active = letter
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch { listState.scrollToItem(headerItems + firstIndexFor(keys, letter)) }
        }
    }

    Box(modifier.fillMaxHeight().width(28.dp)) {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(vertical = 8.dp)
                .pointerInput(keys) {
                    barHeight = size.height.toFloat()
                    detectVerticalDragGestures(
                        onDragStart = { jump(it.y) },
                        onDragEnd = { active = null },
                        onDragCancel = { active = null },
                    ) { change, _ -> jump(change.position.y) }
                }
                .pointerInput(keys) {
                    barHeight = size.height.toFloat()
                    detectTapGestures(onPress = { jump(it.y); tryAwaitRelease(); active = null })
                },
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            INDEX_LETTERS.forEach { l ->
                Text(
                    l.toString(), fontSize = 10.sp, fontWeight = if (l == active) FontWeight.Black else FontWeight.SemiBold,
                    color = if (l == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Burbuja con la letra mientras se arrastra
        active?.let { l ->
            Box(
                Modifier.align(Alignment.Center).offset(x = (-56).dp).size(56.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) { Text(l.toString(), color = MaterialTheme.colorScheme.onPrimary, fontSize = 26.sp, fontWeight = FontWeight.Black) }
        }
    }
}
