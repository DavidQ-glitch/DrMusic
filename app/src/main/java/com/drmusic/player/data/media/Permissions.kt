package com.drmusic.player.data.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object Permissions {
    val audio: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    /** Permisos que se piden en el onboarding. */
    val onboarding: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(audio, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(audio)

    fun hasAudio(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, audio) == PackageManager.PERMISSION_GRANTED
}
