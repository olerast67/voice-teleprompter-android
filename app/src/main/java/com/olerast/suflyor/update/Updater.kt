package com.olerast.suflyor.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.olerast.suflyor.BuildConfig
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.net.Http
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Where "Check for updates" is; the About page draws it. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val read: Long) : UpdateState
    data object Installing : UpdateState
    data class Failed(val detail: String) : UpdateState
}

/**
 * The online build's self-update, only on a tap: [check] reads GitHub's release list, [install] downloads the online APK,
 * checks its SHA-256 against the release's SHA256SUMS.txt and hands it to Android's package installer, which asks the
 * user to confirm and refuses an APK signed with another key.
 */
object Updater {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    private val main = Handler(Looper.getMainLooper())

    private fun post(s: UpdateState) = main.post { state = s }

    fun check() {
        if (!BuildConfig.NETWORK || state == UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        Thread {
            val current = AppUpdate.currentVersion(BuildConfig.VERSION_NAME)
            // 30 releases with their assets are about 150 KB; a far larger answer is not GitHub's release list.
            val next = runCatching { AppUpdate.newer(Http.readText(AppUpdate.RELEASES_API, 4L shl 20, "application/vnd.github+json"), current) }
            next.onSuccess {
                DiagLog.i("Update check: ${it?.version ?: "up to date"} (running $current)")
                post(if (it == null) UpdateState.UpToDate else UpdateState.Available(it))
            }.onFailure {
                DiagLog.e("Update check failed", it)
                post(UpdateState.Failed(it.message ?: it.javaClass.simpleName))
            }
        }.start()
    }

    fun install(context: Context, release: AppRelease) {
        if (!BuildConfig.NETWORK || state is UpdateState.Downloading || state == UpdateState.Installing) return
        val app = context.applicationContext
        state = UpdateState.Downloading(release, 0)
        Thread {
            val apk = File(app.cacheDir, "update.apk")
            try {
                if (app.cacheDir.usableSpace < release.apkBytes + (32L shl 20)) throw IOException("not enough space")
                val expected = AppUpdate.sha256For(Http.readText(release.sumsUrl, 64L shl 10), release.apkName)
                    ?: throw IOException("no checksum for ${release.apkName}")
                val digest = MessageDigest.getInstance("SHA-256")
                Http.open(release.apkUrl, release.apkBytes).stream.use { input ->
                    apk.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            total += n
                            if (total and 0xFFFFF < n) post(UpdateState.Downloading(release, total))
                        }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (hash != expected || apk.length() != release.apkBytes) throw IOException("the download doesn't match its checksum")
                verifyApk(app, apk)
                post(UpdateState.Installing)
                commit(app, apk)
                DiagLog.i("Update ${release.version} handed to the installer")
            } catch (t: Throwable) {
                DiagLog.e("Update ${release.version} failed", t)
                post(UpdateState.Failed(t.message ?: t.javaClass.simpleName))
            } finally {
                apk.delete()
            }
        }.start()
    }

    /**
     * The last check before the installer, on the very file it gets: Suflyor itself, newer than the running version,
     * signed with the same certificate. Android would refuse another signature too, but here it never gets that far,
     * and the checksum file can't vouch for an APK on its own: it comes from the same release.
     */
    private fun verifyApk(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val incoming = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(apk.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION") pm.getPackageArchiveInfo(apk.path, flags)
        } ?: throw IOException("the download is not an APK")
        val self = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, flags)
        }
        if (incoming.packageName != context.packageName) throw IOException("the download is another app")
        if (incoming.longVersionCode <= self.longVersionCode) throw IOException("the download is not newer")
        if (signers(incoming) != signers(self)) throw IOException("the download is signed with another key")
    }

    /** SHA-256 of the current signing certificates; empty when Android couldn't read them, which never matches. */
    private fun signers(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val certs: List<Signature> = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners?.toList().orEmpty()
        } else {
            signing.signingCertificateHistory?.takeLast(1).orEmpty()
        }
        return certs.map { cert ->
            MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Writes the APK into an installer session; the result arrives in [UpdateInstallReceiver]. */
    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("suflyor.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
            // Mutable: the installer adds the status and the confirmation intent to it.
            val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pending.intentSender)
        }
    }

    internal fun onInstallStatus(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                // Android's own screen: "Do you want to update this app?", after allowing installs from Suflyor once.
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
            }
            // On success Android replaces the app and restarts its process; nothing is left to show.
            PackageInstaller.STATUS_SUCCESS -> state = UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                DiagLog.i("Update cancelled")
                state = UpdateState.Idle
            }
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                DiagLog.e("Update install failed: $message")
                state = UpdateState.Failed(message)
            }
        }
    }
}

/** Declared only in the online build's manifest (src/online/AndroidManifest.xml), which is the only one that updates itself. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onInstallStatus(context, intent)
}
