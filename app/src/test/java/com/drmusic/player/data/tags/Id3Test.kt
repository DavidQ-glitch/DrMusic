package com.drmusic.player.data.tags

import com.drmusic.player.data.lyrics.Lrc
import com.drmusic.player.data.lyrics.Lyrics
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Id3Test {

    private val audio = ByteArray(5000) { (it * 7).toByte() }

    private fun uslt(text: String): Id3.Frame {
        val data = byteArrayOf(3) + "spa".toByteArray() + byteArrayOf(0) + text.toByteArray(Charsets.UTF_8)
        return Id3.Frame("USLT", byteArrayOf(0, 0), data)
    }

    @Test
    fun `editar conserva el audio, las letras y cambia los textos`() {
        for (version in listOf(3, 4)) {
            val original = Id3.build(version, listOf(Id3.textFrame("TIT2", "Viejo"), uslt("[00:01.00]Hola"))) + audio
            val updated = Id3.rewrite(original, Id3.Edit(title = "Nuevo título", artist = "Ñandú"))
            val tag = Id3.parse(updated)!!
            assertEquals(version, tag.version)
            assertEquals("Nuevo título", Id3.text(tag.frames.first { it.id == "TIT2" }))
            assertEquals("Ñandú", Id3.text(tag.frames.first { it.id == "TPE1" }))
            assertEquals("[00:01.00]Hola", Id3.lyrics(tag))
            assertArrayEquals(audio, updated.copyOfRange(tag.size, updated.size))
        }
    }

    @Test
    fun `un mp3 sin etiqueta recibe una nueva y el audio queda igual`() {
        val updated = Id3.rewrite(audio, Id3.Edit(album = "Álbum", picture = byteArrayOf(1, 2, 3) to "image/jpeg"))
        val tag = Id3.parse(updated)!!
        assertEquals("Álbum", Id3.text(tag.frames.first { it.id == "TALB" }))
        assertTrue(tag.frames.any { it.id == "APIC" })
        assertArrayEquals(audio, updated.copyOfRange(tag.size, updated.size))
    }

    @Test
    fun `sin etiqueta ID3 parse devuelve null`() {
        assertNull(Id3.parse(audio))
    }

    @Test
    fun `lrc sincronizado con varias marcas y offset`() {
        val lrc = Lrc.parse("[ti:Algo]\n[offset:+500]\n[00:10.00][00:30.50]Estribillo\n[00:05.2]Inicio", Lyrics.Source.IMPORTED)
        assertNotNull(lrc)
        assertTrue(lrc!!.synced)
        assertEquals(listOf(4700L, 9500L, 30000L), lrc.lines.map { it.timeMs })
        assertEquals(0, lrc.indexAt(5000))
        assertEquals(1, lrc.indexAt(12000))
        assertEquals(-1, lrc.indexAt(100))
    }

    @Test
    fun `letra sin marcas queda como texto plano`() {
        val lrc = Lrc.parse("Primera línea\nSegunda", Lyrics.Source.EMBEDDED)!!
        assertEquals(false, lrc.synced)
        assertEquals(2, lrc.lines.size)
    }
}
