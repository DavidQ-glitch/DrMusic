package com.drmusic.player.domain

import com.drmusic.player.testSong
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryOpsTest {

    @Test
    fun `filtra por duracion minima y carpetas excluidas`() {
        val songs = listOf(
            testSong(1, durationMs = 10_000),
            testSong(2, folder = "/storage/emulated/0/WhatsApp/Media/Audio"),
            testSong(3, folder = "/storage/emulated/0/WhatsApp/Media/Audio/Sub"),
            testSong(4),
        )
        val out = LibraryOps.filter(songs, setOf("/storage/emulated/0/WhatsApp/Media/Audio"), 30)
        assertEquals(listOf(4L), out.map { it.id })
    }

    @Test
    fun `excluir carpeta no excluye carpetas con prefijo parecido`() {
        val songs = listOf(testSong(1, folder = "/m/Music2"), testSong(2, folder = "/m/Music"))
        assertEquals(listOf(1L), LibraryOps.filter(songs, setOf("/m/Music"), 0).map { it.id })
    }

    @Test
    fun `busqueda ignora tildes y mayusculas y exige todos los terminos`() {
        val songs = listOf(
            testSong(1, title = "Canción Única", artist = "Ñandú"),
            testSong(2, title = "Otra", artist = "Nadie"),
        )
        assertEquals(listOf(1L), LibraryOps.search(songs, "cancion nandu").map { it.id })
        assertEquals(2, LibraryOps.search(songs, "  ").size)
    }

    @Test
    fun `ordena por titulo, fecha y duracion`() {
        val songs = listOf(
            testSong(1, title = "b", dateAdded = 30, durationMs = 200),
            testSong(2, title = "Á", dateAdded = 10, durationMs = 300),
            testSong(3, title = "c", dateAdded = 20, durationMs = 100),
        )
        assertEquals(listOf(2L, 1L, 3L), LibraryOps.sort(songs, SongSort.TITLE, false).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryOps.sort(songs, SongSort.DATE_ADDED, true).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), LibraryOps.sort(songs, SongSort.DURATION, false).map { it.id })
    }

    @Test
    fun `agrupa albumes ordenados por pista`() {
        val songs = listOf(testSong(1, albumId = 7, track = 2), testSong(2, albumId = 7, track = 1), testSong(3, albumId = 8))
        val albums = LibraryOps.albums(songs)
        assertEquals(2, albums.size)
        assertEquals(listOf(2L, 1L), albums.first { it.id == 7L }.songs.map { it.id })
    }
}
