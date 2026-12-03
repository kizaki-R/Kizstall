package com.kizakiworks.kizstall.install

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import com.kizakiworks.kizstall.root.DefaultInstallerTool
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Makes Kizstall the fixed handler for package files, in place of the system installer.
 * Needs root; Shizuku's shell identity is not allowed to change this.
 *
 * It covers apps that hand a file to Android (file managers, "open with", the install
 * intent). An app that drives the system's install session itself still gets the
 * system confirmation screen, which no app can replace.
 */
object DefaultInstaller {

    private const val ACTIVITY = "com.kizakiworks.kizstall.MainActivity"
    private const val TIMEOUT_SECONDS = 20L
    private val ACTIONS = listOf(Intent.ACTION_VIEW, "android.intent.action.INSTALL_PACKAGE")

    /** Asks Android who would receive an APK right now, for both kinds of request. */
    fun isActive(context: Context): Boolean = ACTIONS.all { action ->
        val probe = Intent(action)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setDataAndType(
                Uri.parse("content://${context.packageName}.probe/probe.apk"),
                "application/vnd.android.package-archive",
            )
        context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == context.packageName
    }

    /** What the root tool reported: [error] when it failed, [resolvedTo] for who opens packages now. */
    data class Outcome(val error: String?, val resolvedTo: String? = null)

    suspend fun set(context: Context, enabled: Boolean): Outcome = withContext(Dispatchers.IO) {
        val command = command(
            apk = context.applicationInfo.sourceDir,
            enabled = enabled,
            pkg = context.packageName,
            userId = Process.myUid() / 100_000,
        )
        runCatching {
            val process = RootShell.exec("$command 2>&1")
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroy()
                return@runCatching Outcome("timed out")
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val resolved = output.lineSequence().firstOrNull { it.startsWith("RESOLVED ") }
                ?.removePrefix("RESOLVED ")?.takeIf { it != "?" }
            if (output.lineSequence().any { it == "OK" }) Outcome(null, resolved)
            else Outcome(output.ifEmpty { "exit ${process.exitValue()}" })
        }.getOrElse { Outcome(it.message ?: it.javaClass.simpleName) }
    }

    /**
     * The package manager only accepts this from the system UID, hence `su 1000`.
     * The APK path goes on the class path so `app_process` can load the tool from it.
     */
    internal fun command(apk: String, enabled: Boolean, pkg: String, userId: Int): String {
        val mode = if (enabled) "on" else "off"
        return "su 1000 -c \"CLASSPATH='$apk' app_process /system/bin " +
            "${DefaultInstallerTool::class.java.name} $mode $pkg $ACTIVITY $userId\""
    }
}
