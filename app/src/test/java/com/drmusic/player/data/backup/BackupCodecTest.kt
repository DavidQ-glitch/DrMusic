package com.drmusic.player.data.backup

import com.drmusic.player.testSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupCodecTest {

    @Test
    fun `codifica cada tipo de ajuste y omite los de sesion`() {
        val prefs = BackupCodec.encodePrefs(
            mapOf(
                "theme" to "NEON", "crossfade_sec" to 6, "gapless" to true, "playback_speed" to 1.25f,
                "stats_total_ms" to 123L, "excluded_folders" to setOf("/a", "/b"),
                "resume_ids" to "1,2", "last_update_check" to 5L,
            ),
        ).associateBy { it.key }
        assertEquals("s", prefs.getValue("theme").type)
        assertEquals("6", prefs.getValue("crossfade_sec").value)
        assertEquals("b", prefs.getValue("gapless").type)
        assertEquals("1.25", prefs.getValue("playback_speed").value)
        assertEquals("l", prefs.getValue("stats_total_ms").type)
        assertEquals(setOf("/a", "/b"), prefs.getValue("excluded_folders").value.split("\n").toSet())
        assertTrue("resume_ids" !in prefs && "last_update_check" !in prefs)
    }

    @Test
    fun `encuentra canciones en otro telefono por nombre de archivo o etiqueta`() {
        val lib = listOf(
            testSong(1, title = "Uno", artist = "A").copy(path = "/storage/X/Music/uno.mp3", fileName = "uno.mp3"),
            testSong(2, title = "Dos", artist = "B").copy(path = "/storage/X/Music/otro.mp3", fileName = "otro.mp3"),
        )
        val refs = listOf(
            BackupSong("/sdcard/Music/uno.mp3", "uno.mp3", "Uno", "A"),   // otra ruta, mismo archivo
            BackupSong("/sdcard/dos.mp3", "dos.mp3", "Dos", "B"),           // renombrado: por etiqueta
            BackupSong("/sdcard/nada.mp3", "nada.mp3", "Nada", "Nadie"),    // no existe
        )
        val found = BackupCodec.match(refs, lib)
        assertEquals(1L, found[0]?.id)
        assertEquals(2L, found[1]?.id)
        assertNull(found[2])
    }
}
