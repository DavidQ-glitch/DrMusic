package com.drmusic.player.domain

import com.drmusic.player.data.stats.ListeningStats
import com.drmusic.player.testSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SummaryOpsTest {

    private val lib = listOf(
        testSong(1, artist = "A"), testSong(2, artist = "B"), testSong(3, artist = "A"),
    )

    @Test
    fun `top de canciones ordena por reproducciones e ignora las que ya no estan`() {
        val counts = listOf("1" to 3, "2" to 10, "99" to 50)
        assertEquals(listOf(2L, 1L), SummaryOps.topSongs(counts, lib).map { it.song.id })
    }

    @Test
    fun `top de artistas suma todas sus canciones`() {
        val counts = listOf("1" to 3, "2" to 5, "3" to 4)
        val top = SummaryOps.topArtists(counts, lib)
        assertEquals(listOf("A" to 7, "B" to 5), top.map { it.name to it.plays })
    }

    @Test
    fun `horas y minutos`() {
        assertEquals(2L to 5L, SummaryOps.formatHours((2 * 60 + 5) * 60_000L))
    }

    @Test
    fun `dia y hora favoritos salen del histograma`() {
        val hist = LongArray(ListeningStats.BUCKETS)
        hist[3 * 24 + 21] = 500 // miércoles 21 h
        hist[0 * 24 + 9] = 100
        val s = ListeningStats(0, 0, hist)
        assertEquals(3, s.favoriteDay)
        assertEquals(21, s.favoriteHour)
        assertNull(ListeningStats(0, 0, LongArray(ListeningStats.BUCKETS)).favoriteHour)
    }
}
