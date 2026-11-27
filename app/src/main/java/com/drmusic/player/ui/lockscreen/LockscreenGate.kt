package com.drmusic.player.ui.lockscreen

/**
 * Decide si el visualizador debe abrirse sobre la pantalla bloqueada.
 *
 * - Si el usuario lo cerró con la X, queda cerrado (solo se ve el reproductor minimizado
 *   del sistema) hasta que desbloquee el teléfono.
 * - Si ya está en pantalla, no se vuelve a lanzar en cada apagado.
 */
object LockscreenGate {
    @Volatile var dismissedUntilUnlock = false
        private set

    @Volatile var isShowing = false

    fun onClosedByUser() { dismissedUntilUnlock = true }

    fun onUnlocked() { dismissedUntilUnlock = false }

    fun shouldLaunch(enabled: Boolean, isPlaying: Boolean, canDrawOverlays: Boolean): Boolean =
        enabled && isPlaying && canDrawOverlays && !dismissedUntilUnlock && !isShowing
}
