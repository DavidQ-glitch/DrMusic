package com.drmusic.player.ui.profile

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class AvatarArtTest {

    @Test
    fun `hay 11 avatares con nombre`() {
        assertEquals(11, AVATAR_ART.size)
        assertEquals(AVATAR_ART.size, AVATAR_NAMES.size)
    }

    @Test
    fun `todos los avatares se dibujan sin errores`() {
        AVATAR_ART.indices.forEach { i ->
            val bmp = ImageBitmap(128, 128)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(128f, 128f)) { drawAvatar(i) }
        }
    }

    @Test
    fun `indice de avatar guardado`() {
        assertEquals(3, avatarIndex("a:3"))
        assertNull(avatarIndex("photo:123"))
        assertNull(avatarIndex(""))
    }
}
