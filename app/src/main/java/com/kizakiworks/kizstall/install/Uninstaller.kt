package com.kizakiworks.kizstall.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Removes a package.
 *
 * Rootless goes through PackageInstaller, which shows the system's own
 * confirmation dialog — there is no way to skip it, and no reason to want to.
 * A privileged engine runs `pm uninstall` directly.
 */
object Uninstaller {

    suspend fun uninstall(context: Context, packageName: String, engine: InstallEngine): Boolean =
        withContext(Dispatchers.IO) {
            val shell = engine.shell
            if (shell != null) {
                shellUninstall(shell, packageName)
            } else {
                // The outcome arrives through the system dialog, so there is
                // nothing meaningful to report back synchronously; a thrown
                // SecurityException must not take the app down.
                runCatching { rootlessUninstall(context, packageName) }.isSuccess
            }
        }

    private fun rootlessUninstall(context: Context, packageName: String) {
        val intent = Intent(context, InstallResultReceiver::class.java)
            .setAction(InstallResultReceiver.ACTION)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getBroadcast(context, packageName.hashCode(), intent, flags)
        context.packageManager.packageInstaller.uninstall(packageName, pending.intentSender)
    }

    private fun shellUninstall(shell: PrivilegedShell, packageName: String): Boolean = runCatching {
        val process = shell.exec("pm uninstall $packageName")
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor() == 0 && output.contains("Success")
    }.getOrDefault(false)
}
