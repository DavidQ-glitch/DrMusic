package com.drmusic.player.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaylistDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: PlaylistDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = db.playlists()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun newPlaylist(name: String = "Mix") = dao.insert(PlaylistEntity(name = name, createdAt = 1, updatedAt = 1))

    @Test
    fun `agregar mantiene el orden y permite repetidos`() = runTest {
        val id = newPlaylist()
        dao.appendSongs(id, listOf("a", "b"), 2)
        dao.appendSongs(id, listOf("c", "a"), 3)
        assertEquals(listOf("a", "b", "c", "a"), dao.mediaIds(id))
    }

    @Test
    fun `mover y quitar reescriben posiciones`() = runTest {
        val id = newPlaylist()
        dao.replaceSongs(id, listOf("a", "b", "c", "d"), 2)
        dao.move(id, 0, 2, 3)
        assertEquals(listOf("b", "c", "a", "d"), dao.mediaIds(id))
        dao.removeAt(id, 1, 4)
        assertEquals(listOf("b", "a", "d"), dao.mediaIds(id))
        dao.move(id, 0, 99, 5) // índice inválido: no cambia nada
        assertEquals(listOf("b", "a", "d"), dao.mediaIds(id))
    }

    @Test
    fun `resumen cuenta canciones y portada, ordenado por actualizacion`() = runTest {
        val a = newPlaylist("A")
        val b = newPlaylist("B")
        dao.replaceSongs(a, listOf("x", "y"), 10)
        dao.replaceSongs(b, listOf("z"), 20)
        val s = dao.observeSummaries().first()
        assertEquals(listOf("B", "A"), s.map { it.name })
        assertEquals(2, s.first { it.id == a }.songCount)
        assertEquals("x", s.first { it.id == a }.firstMediaId)
    }

    @Test
    fun `renombrar y borrar en cascada`() = runTest {
        val id = newPlaylist()
        dao.replaceSongs(id, listOf("a"), 2)
        dao.rename(id, "Nuevo", 3)
        assertEquals("Nuevo", dao.observe(id).first()?.name)
        dao.delete(id)
        assertEquals(null, dao.observe(id).first())
        assertTrue(dao.mediaIds(id).isEmpty())
    }

    @Test
    fun `quitar una cancion borrada de todas las playlists`() = runTest {
        val a = newPlaylist("A")
        val b = newPlaylist("B")
        dao.replaceSongs(a, listOf("x", "borrada", "y", "borrada"), 1)
        dao.replaceSongs(b, listOf("borrada"), 1)
        dao.removeMediaEverywhere("borrada")
        assertEquals(listOf("x", "y"), dao.mediaIds(a))
        assertTrue(dao.mediaIds(b).isEmpty())
    }

    @Test
    fun `favoritos y estadisticas`() = runTest {
        val fav = db.favorites()
        assertTrue(fav.toggle("a", 1))
        assertTrue(fav.isFavorite("a"))
        assertFalse(fav.toggle("a", 2))

        val stats = db.stats()
        stats.recordPlay("a", 1)
        stats.recordPlay("b", 2)
        stats.recordPlay("a", 3)
        assertEquals(listOf("a", "b"), stats.observeMostPlayed(10).first())
        assertEquals(listOf("a", "b"), stats.observeHistory(10).first())
    }
}
