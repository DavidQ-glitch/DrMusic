package com.drmusic.player.ui.lockscreen

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockscreenGateTest {

    @After
    fun reset() {
        LockscreenGate.onUnlocked()
        LockscreenGate.isShowing = false
    }

    @Test
    fun `se abre con la opcion activa, musica sonando y permiso`() {
        assertTrue(LockscreenGate.shouldLaunch(enabled = true, isPlaying = true, canDrawOverlays = true))
        assertFalse(LockscreenGate.shouldLaunch(enabled = false, isPlaying = true, canDrawOverlays = true))
        assertFalse(LockscreenGate.shouldLaunch(enabled = true, isPlaying = false, canDrawOverlays = true))
        assertFalse(LockscreenGate.shouldLaunch(enabled = true, isPlaying = true, canDrawOverlays = false))
    }

    @Test
    fun `cerrado con la X no vuelve a abrirse hasta desbloquear`() {
        LockscreenGate.onClosedByUser()
        assertFalse(LockscreenGate.shouldLaunch(true, true, true))
        assertFalse(LockscreenGate.shouldLaunch(true, true, true)) // siguiente apagado: sigue cerrado
        LockscreenGate.onUnlocked()
        assertTrue(LockscreenGate.shouldLaunch(true, true, true))
    }

    @Test
    fun `si ya esta en pantalla no se relanza en cada apagado`() {
        LockscreenGate.isShowing = true
        assertFalse(LockscreenGate.shouldLaunch(true, true, true))
    }
}
