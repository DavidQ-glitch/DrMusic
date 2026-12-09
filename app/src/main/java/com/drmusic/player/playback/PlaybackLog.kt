package com.drmusic.player.playback

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro chico de eventos de reproducción (errores, pausas del sistema, reintentos),
 * guardado en un archivo de la app para poder diagnosticar cortes que pasaron horas antes.
 * Sin datos personales: solo códigos de error e ids internos de canciones.
 */
object PlaybackLog {
    private const val TAG = "DrPlayback"
    private const val FILE = "playback-log.txt"
    private const val MAX_BYTES = 128 * 1024L
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun write(context: Context, message: String, error: Throwable? = null) {
        if (error != null) Log.w(TAG, message, error) else Log.i(TAG, message)
        runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = File(dir, FILE)
            if (file.length() > MAX_BYTES) {
                // Conserva la segunda mitad para no crecer sin límite
                val keep = file.readText().takeLast((MAX_BYTES / 2).toInt())
                file.writeText(keep)
            }
            val cause = error?.let { " | ${it.javaClass.simpleName}: ${it.message} | ${it.cause?.javaClass?.simpleName}: ${it.cause?.message}" }.orEmpty()
            file.appendText("${time.format(Date())} $message$cause\n")
        }
    }
}
