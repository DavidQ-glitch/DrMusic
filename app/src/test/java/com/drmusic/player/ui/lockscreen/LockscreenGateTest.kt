package com.drmusic.player.ui.lockscreen

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockscreenGateTest {

    @After
    fun reset() {
        LockscreenGate.onScreenOff()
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
    fun `la X lo cierra mientras la pantalla siga prendida`() {
        LockscreenGate.onClosedByUser()
        assertFalse(LockscreenGate.shouldLaunch(true, true, true))
    }

    @Test
    fun `al apagarse la pantalla se olvida la X y vuelve en el proximo encendido`() {
        LockscreenGate.onClosedByUser()
        LockscreenGate.onScreenOff()
        assertTrue(LockscreenGate.shouldLaunch(true, true, true))
    }

    @Test
    fun `si ya esta en pantalla no se relanza`() {
        LockscreenGate.isShowing = true
        assertFalse(LockscreenGate.shouldLaunch(true, true, true))
    }
}
