package com.drmusic.player.update

import android.app.DownloadManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.getSystemService
import com.drmusic.player.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GithubAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0,
)

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubAsset> = emptyList(),
) {
    val apk: GithubAsset? get() = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
}

sealed interface CheckResult {
    data class Available(val release: GithubRelease, val apk: GithubAsset) : CheckResult
    data object UpToDate : CheckResult
    data class Failed(val reason: String) : CheckResult
}

/**
 * ÚNICO punto de la app que usa la red: consulta la última release de GitHub,
 * descarga el APK, verifica la firma y lo instala con PackageInstaller.
 */
@Singleton
class UpdateRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val apiUrl = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
    private val installedVersion = BuildConfig.VERSION_NAME.substringBefore('-')

    suspend fun check(): CheckResult = withContext(Dispatchers.IO) {
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DrMusic-Updater")
        }
        try {
            when (val code = conn.responseCode) {
                200 -> {
                    val release = json.decodeFromString<GithubRelease>(conn.inputStream.bufferedReader().readText())
                    val apk = release.apk
                    when {
                        release.draft || release.prerelease -> CheckResult.UpToDate
                        apk == null -> CheckResult.Failed("La release ${release.tag} no tiene un .apk adjunto")
                        Version.isNewer(release.tag, installedVersion) -> CheckResult.Available(release, apk)
                        else -> CheckResult.UpToDate
                    }
                }
                404 -> CheckResult.Failed("Todavía no hay releases publicadas")
                else -> CheckResult.Failed("GitHub respondió $code")
            }
        } catch (e: Exception) {
            CheckResult.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            conn.disconnect()
        }
    }

    private val target: File
        get() = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "drmusic-update.apk")

    /** Descarga con DownloadManager informando el progreso (0..1). Devuelve el archivo. */
    suspend fun download(apk: GithubAsset, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dm = context.getSystemService<DownloadManager>()!!
        target.delete()
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(apk.downloadUrl))
                .setTitle("DrMusic")
                .setDescription(apk.name)
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(target)),
        )
        var finished = false
        while (!finished) {
            dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (!c.moveToFirst()) error("Descarga cancelada")
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: apk.size
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> { onProgress(1f); finished = true }
                    DownloadManager.STATUS_FAILED -> error("La descarga falló")
                    else -> if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            } ?: error("DownloadManager no disponible")
            if (!finished) delay(300)
        }
        target
    }

    /**
     * Comprueba que el APK sea de esta app, más nuevo, y firmado con el MISMO certificado
     * que la app instalada. Devuelve null si es válido, o el motivo del rechazo.
     */
    fun verify(apk: File): String? {
        val pm = context.packageManager
        val archive = archiveInfo(pm, apk.absolutePath) ?: return "El archivo descargado no es un APK válido"
        if (archive.packageName != context.packageName) return "El APK es de otra app (${archive.packageName})"
        val installed = installedInfo(pm)
        if (archive.longVersionCodeCompat() <= installed.longVersionCodeCompat()) return "El APK no es más nuevo que la versión instalada"
        val a = signatureDigests(archive)
        val b = signatureDigests(installed)
        if (a.isEmpty() || a != b) return "La firma del APK no coincide con la de la app instalada"
        return null
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Instala con PackageInstaller; el sistema muestra su diálogo de confirmación. */
    suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("drmusic.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getBroadcast(
                context, sessionId, Intent(context, UpdateInstallReceiver::class.java), flags,
            )
            session.commit(pi.intentSender)
        }
    }

    // ---------------------------------------------------------------- firmas

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, path: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        else pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)

    @Suppress("DEPRECATION")
    private fun installedInfo(pm: PackageManager): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        else pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)

    @Suppress("DEPRECATION")
    private fun signatureDigests(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else info.signatures
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { sig -> md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.longVersionCodeCompat(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()
}
