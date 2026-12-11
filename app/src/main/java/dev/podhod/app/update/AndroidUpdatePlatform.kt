package dev.podhod.app.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * Downloads release APKs into the app cache (`cache/updates/`), checks them against the running app and installs
 * them through a [PackageInstaller] session. The system's confirmation window is started by the UI from
 * [confirmations] (see `UpdateConfirmations`), so it opens even if the user switched away while it downloaded.
 */
class AndroidUpdatePlatform(context: Context) : UpdatePlatform {

    private val context = context.applicationContext
    private val directory = File(this.context.cacheDir, "updates")

    /** The installer's "confirm the install" intent, waiting for the app to be in front to start it. */
    val confirmations = MutableStateFlow<Intent?>(null)

    override suspend fun download(update: AvailableUpdate, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val target = File(directory, Releases.fileName(update))
        if (target.isFile && target.length() == update.size) {
            onProgress(100)
            return@withContext target
        }
        if (!directory.isDirectory && !directory.mkdirs()) throw UpdateException(UpdateError.Storage, "Cannot create $directory")
        val partial = File(directory, target.name + ".part")
        val connection = URL(update.downloadUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            // GitHub answers with a redirect to its file storage; both are https, which HttpURLConnection follows.
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/octet-stream")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("Download answered $code")
            var written = 0L
            var lastPercent = -1
            try {
                connection.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > update.size) throw UpdateException(UpdateError.Incomplete, "More bytes than the release lists")
                            output.write(buffer, 0, read)
                            val percent = (written * 100 / update.size).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                        output.fd.sync()
                    }
                }
            } catch (e: IOException) {
                // A full disk is a storage problem, not a network one.
                if (directory.usableSpace < update.size - written) throw UpdateException(UpdateError.Storage, "No space", e)
                throw e
            }
            if (written != update.size) {
                throw UpdateException(UpdateError.Incomplete, "Got $written of ${update.size} bytes")
            }
            if (!partial.renameTo(target)) throw UpdateException(UpdateError.Storage, "Cannot rename $partial")
            target
        } finally {
            connection.disconnect()
            partial.delete()
        }
    }

    override suspend fun verify(file: File, update: AvailableUpdate) = withContext(Dispatchers.IO) {
        // A rejected file is deleted, so the next attempt downloads it again instead of reusing it.
        fun reject(error: UpdateError, message: String): Nothing {
            file.delete()
            throw UpdateException(error, message)
        }
        val pm = context.packageManager
        val apk = archiveInfo(pm, file.path) ?: reject(UpdateError.WrongPackage, "Not an APK")
        if (apk.packageName != context.packageName) reject(UpdateError.WrongPackage, "Package ${apk.packageName}")
        val code = PackageInfoCompat.getLongVersionCode(apk)
        if (code != update.versionCode.toLong()) reject(UpdateError.WrongPackage, "Version code $code")
        if (!Releases.sameSigners(signers(installedInfo(pm)), signers(apk))) {
            reject(UpdateError.Signature, "Signing certificate differs from the installed app")
        }
    }

    override suspend fun install(file: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output, 64 * 1024) }
                    session.fsync(output)
                }
                val intent = Intent(context, InstallStatusReceiver::class.java).setPackage(context.packageName)
                // The installer fills in the status extras, so the intent must stay mutable (explicit, so allowed).
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val status = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw e
        }
    }

    override suspend fun cleanUp(keep: AvailableUpdate?) = withContext(Dispatchers.IO) {
        val keepName = keep?.let(Releases::fileName)
        directory.listFiles()?.forEach { if (it.name != keepName) it.delete() }
        Unit
    }

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, path: String): PackageInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
            // Some releases leave signingInfo empty for archives; the old flag still reads them there.
            if (info?.signingInfo != null) return info
        }
        return pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
    }

    @Suppress("DEPRECATION")
    private fun installedInfo(pm: PackageManager): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }

    /** The certificates that sign the APK's contents now (no rotation history), as raw bytes. */
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): List<ByteArray> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.let { signers -> return signers.map { it.toByteArray() } }
        }
        return info.signatures.orEmpty().map { it.toByteArray() }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000
    }
}
