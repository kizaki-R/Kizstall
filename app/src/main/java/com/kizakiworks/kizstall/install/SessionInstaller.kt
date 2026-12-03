package com.kizakiworks.kizstall.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/** One file to write into the install session. */
class Payload(val name: String, val size: Long, val open: () -> InputStream)

/**
 * Rootless engine: streams payloads into a PackageInstaller session and
 * commits it. The result (including the user-confirmation hop) comes back
 * asynchronously through [InstallResultReceiver] -> [InstallEvents].
 */
object SessionInstaller {

    private val NAME_SANITIZER = Regex("[^A-Za-z0-9._-]")

    /** Gives up a session that is waiting on the user; false if it was already over. */
    fun abandon(context: Context, sessionId: Int): Boolean =
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }.isSuccess

    /** Writes and commits a session for [request], returning its id. */
    suspend fun install(
        context: Context,
        payloads: List<Payload>,
        request: Long,
        onProgress: (Float) -> Unit,
    ): Int {
        return withContext(Dispatchers.IO) {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                val total = payloads.sumOf { it.size.coerceAtLeast(0L) }
                if (total > 0) setSize(total)
                if (Build.VERSION.SDK_INT >= 31) {
                    // Lets Android skip the confirmation when this is an update of an app
                    // Kizstall itself installed. A first install always asks; only the
                    // Shizuku and Root engines can avoid that.
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    // Softens the "unknown source" warning wording on 13+.
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
                }
            }
            val sessionId = installer.createSession(params)
            try {
                installer.openSession(sessionId).use { session ->
                    val total = payloads.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
                    var written = 0L
                    payloads.forEachIndexed { index, payload ->
                        val name = "${index}_" + NAME_SANITIZER.replace(payload.name, "_")
                        val declared = payload.size.takeIf { it > 0 } ?: -1L
                        session.openWrite(name, 0, declared).use { out ->
                            payload.open().use { input ->
                                val buf = ByteArray(1 shl 18)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    written += n
                                    onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                            session.fsync(out)
                        }
                    }
                    // The system adds its own extras to these; ours say which install it was.
                    val intent = Intent(context, InstallResultReceiver::class.java)
                        .setAction(InstallResultReceiver.ACTION)
                        .putExtra(InstallResultReceiver.EXTRA_REQUEST, request)
                        .putExtra(InstallResultReceiver.EXTRA_SESSION, sessionId)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                    session.commit(pending.intentSender)
                }
                sessionId
            } catch (t: Throwable) {
                runCatching { installer.abandonSession(sessionId) }
                throw t
            }
        }
    }
}
