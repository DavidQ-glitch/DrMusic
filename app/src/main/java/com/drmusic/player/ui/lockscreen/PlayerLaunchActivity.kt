package com.drmusic.player.ui.lockscreen

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import com.drmusic.player.MainActivity

/**
 * Destino al tocar el reproductor del sistema (notificación, pantalla bloqueada, carátula
 * del control expandido). Sin interfaz propia:
 * - con el teléfono bloqueado → abre el visualizador sobre el bloqueo (sin pedir desbloquear);
 * - desbloqueado → abre la app normalmente.
 */
class PlayerLaunchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val target = if (locked) {
            Intent(this, LockscreenActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        } else {
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(target)
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}
