package com.drmusic.player.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    @Test
    fun `parsea tags con y sin prefijo y sufijos`() {
        assertEquals(Version(1, 2, 3), Version.parse("v1.2.3"))
        assertEquals(Version(1, 2, 3), Version.parse("1.2.3-debug"))
        assertEquals(Version(2, 0, 0), Version.parse("V2"))
        assertEquals(Version(1, 4, 0), Version.parse(" v1.4 "))
        assertNull(Version.parse("latest"))
    }

    @Test
    fun `compara numericamente y no alfabeticamente`() {
        assertTrue(Version.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Version.isNewer("v2.0.0", "1.99.99"))
        assertTrue(Version.isNewer("v1.0.1", "1.0.0"))
    }

    @Test
    fun `misma version o anterior no es actualizacion`() {
        assertFalse(Version.isNewer("v1.0.0", "1.0.0"))
        assertFalse(Version.isNewer("v0.9.0", "1.0.0"))
        assertFalse(Version.isNewer("nightly", "1.0.0"))
    }
}
