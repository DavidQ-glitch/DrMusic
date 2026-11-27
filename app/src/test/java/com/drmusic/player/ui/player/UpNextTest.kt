package com.drmusic.player.ui.player

import com.drmusic.player.playback.PlayerUiState
import com.drmusic.player.playback.RepeatMode
import com.drmusic.player.testSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpNextTest {
    private val q = listOf(testSong(1), testSong(2), testSong(3))

    @Test
    fun `sigue la proxima de la cola`() {
        assertEquals(2L, nextInQueue(PlayerUiState(queue = q, currentIndex = 0))?.id)
    }

    @Test
    fun `al final no sigue nada salvo con repetir todo`() {
        assertNull(nextInQueue(PlayerUiState(queue = q, currentIndex = 2)))
        assertEquals(1L, nextInQueue(PlayerUiState(queue = q, currentIndex = 2, repeat = RepeatMode.ALL))?.id)
    }

    @Test
    fun `con repetir una sigue la misma`() {
        assertEquals(2L, nextInQueue(PlayerUiState(queue = q, currentIndex = 1, repeat = RepeatMode.ONE))?.id)
    }
}
