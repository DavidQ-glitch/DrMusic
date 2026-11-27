package com.drmusic.player.data.playlist

import com.drmusic.player.testSong
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M3uTest {

    private val lib = listOf(
        testSong(1, title = "Uno", artist = "A").copy(path = "/sdcard/Music/uno.mp3", fileName = "uno.mp3"),
        testSong(2, title = "Dos", artist = "B").copy(path = "/sdcard/Download/dos.mp3", fileName = "dos.mp3"),
        testSong(3, title = "Tres", artist = "C").copy(path = "/sdcard/Music/tres.mp3", fileName = "tres.mp3"),
    )

    @Test
    fun `escribir y volver a leer da las mismas canciones`() {
        val text = M3u.write(listOf(lib[2], lib[0]))
        assertEquals(listOf(3L, 1L), M3u.match(M3u.parse(text), lib).map { it.id })
    }

    @Test
    fun `ignora la marca BOM al inicio del archivo`() {
        val text = 0xFEFF.toChar() + "#EXTM3U\n/sdcard/Music/uno.mp3\n"
        assertEquals(listOf(1L), M3u.match(M3u.parse(text), lib).map { it.id })
    }

    @Test
    fun `empareja por ruta, nombre de archivo y etiqueta`() {
        val text = """
            #EXTM3U
            #EXTINF:180,A - Uno
            /sdcard/Music/uno.mp3
            #EXTINF:200,B - Dos
            C:\Users\pc\Musica\dos.mp3
            #EXTINF:100,C - Tres
            otra/ruta/renombrado.mp3
            #EXTINF:100,Nadie - Nada
            no/existe.mp3
        """.trimIndent()
        val entries = M3u.parse(text)
        assertEquals(4, entries.size)
        assertEquals(listOf(1L, 2L, 3L), M3u.match(entries, lib).map { it.id })
    }
}
