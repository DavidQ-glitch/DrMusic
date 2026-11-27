package com.drmusic.player.ui.lockscreen

/**
 * Decide si el visualizador debe abrirse sobre la pantalla bloqueada.
 *
 * Regla: cada vez que se apaga la pantalla con música sonando, el visualizador se deja
 * preparado, así que al prenderla se ve. Si el usuario toca la X, queda solo el reproductor
 * minimizado del sistema mientras la pantalla siga prendida; al apagarse, vuelve a prepararse.
 * Nunca enciende la pantalla por su cuenta.
 */
object LockscreenGate {
    @Volatile var dismissedThisScreenOn = false
        private set

    @Volatile var isShowing = false

    /** X tocada: minimizado hasta que se apague la pantalla. */
    fun onClosedByUser() { dismissedThisScreenOn = true }

    /** Pantalla apagada: se olvida la X para el próximo encendido. */
    fun onScreenOff() { dismissedThisScreenOn = false }

    fun shouldLaunch(enabled: Boolean, isPlaying: Boolean, canDrawOverlays: Boolean): Boolean =
        enabled && isPlaying && canDrawOverlays && !dismissedThisScreenOn && !isShowing
}
