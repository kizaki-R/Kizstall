package com.kizakiworks.kizstall.install

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class InstallEngine {
    ROOTLESS,
    SHIZUKU,
    ROOT;

    /** Null for the rootless engine, which has no shell to speak of. */
    val shell: PrivilegedShell?
        get() = when (this) {
            ROOTLESS -> null
            SHIZUKU -> ShizukuShell
            ROOT -> RootShell
        }

    /** Installs without a system confirmation dialog. */
    val isSilent: Boolean get() = shell != null
}

enum class ShizukuState {
    /** The Shizuku app is not installed at all. */
    NOT_INSTALLED,

    /** Installed, but the service is not running (user has not started it). */
    NOT_RUNNING,

    /** Running, but this app has not been granted API access yet. */
    NOT_AUTHORIZED,

    READY,
}

object Shizuku {

    private const val PACKAGE = "moe.shizuku.privileged.api"

    fun state(context: Context): ShizukuState {
        val installed = runCatching {
            context.packageManager.getPackageInfo(PACKAGE, 0); true
        }.getOrDefault(false)
        if (!installed) return ShizukuState.NOT_INSTALLED

        return runCatching {
            when {
                !rikka.shizuku.Shizuku.pingBinder() -> ShizukuState.NOT_RUNNING
                rikka.shizuku.Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
                rikka.shizuku.Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ->
                    ShizukuState.READY
                else -> ShizukuState.NOT_AUTHORIZED
            }
        }.getOrDefault(ShizukuState.NOT_RUNNING)
    }

    fun requestPermission(requestCode: Int) {
        runCatching { rikka.shizuku.Shizuku.requestPermission(requestCode) }
    }
}

enum class RootState {
    /** Not asked yet. Asking can show a grant dialog, so only Root users are asked. */
    UNKNOWN,

    /** No su at all: an unrooted device, or a manager we cannot see. */
    NOT_AVAILABLE,

    /** A root manager is installed but has not granted this app. */
    NOT_AUTHORIZED,

    READY,
}

/**
 * Root availability.
 *
 * Never probed speculatively. The two manager families fail in opposite ways and
 * both punish it: Magisk pops a grant dialog and blocks until the user answers,
 * while the KernelSU family hides `su` from unauthorised callers so the check
 * silently costs a process spawn. So the probe runs only for someone who uses
 * the Root engine (or asks for something that needs root), and the answer is
 * cached for the life of the process.
 */
object Root {

    /**
     * Managers known by name. New ones keep appearing, so a package that is not here is
     * still found by [looksLikeRootManager]; this list only makes the common ones certain.
     * A manager that hides under a random package name falls through to NOT_AVAILABLE, which
     * is why that string has to stay honest about covering both cases.
     */
    private val MANAGERS = listOf(
        "com.topjohnwu.magisk",
        "me.weishu.kernelsu",
        "com.rifsxd.ksunext",
        "com.sukisu.ultra",
        "com.sukisu.nova",
        "me.bmax.apatch",
        "eu.chainfire.supersu",
    )

    /** Long enough for a user to answer a Magisk prompt, short enough to end. */
    private const val PROBE_TIMEOUT_MS = 20_000L

    @Volatile
    private var cached: RootState = RootState.UNKNOWN

    /** The last known answer, without asking. */
    fun cachedState(): RootState = cached

    suspend fun state(context: Context, refresh: Boolean = false): RootState {
        if (!refresh && cached != RootState.UNKNOWN) return cached
        val granted = probe()
        cached = resolve(granted, hasManager(context))
        return cached
    }

    internal fun resolve(granted: Boolean, managerInstalled: Boolean): RootState = when {
        granted -> RootState.READY
        managerInstalled -> RootState.NOT_AUTHORIZED
        else -> RootState.NOT_AVAILABLE
    }

    private fun hasManager(context: Context): Boolean = managerPackage(context) != null

    /**
     * Names and labels that give a root manager away. Substrings, because the family is
     * large and keeps growing (KernelSU, SukiSU, KernelSU Next, APatch, Magisk and the
     * forks named after them); a false hit only changes a message and offers a button.
     */
    private val MANAGER_HINT = Regex("magisk|kernelsu|ksu|sukisu|apatch|supersu|superuser", RegexOption.IGNORE_CASE)

    internal fun looksLikeRootManager(packageName: String, label: String?): Boolean =
        MANAGER_HINT.containsMatchIn(packageName) || (label != null && MANAGER_HINT.containsMatchIn(label))

    /**
     * A root manager that is installed, so the UI can offer to open it: a known one first,
     * then any app with a launcher entry that looks like one. Launcher entries are already
     * visible to us through the manifest's LAUNCHER query.
     */
    fun managerPackage(context: Context): String? {
        val pm = context.packageManager
        MANAGERS.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }?.let { return it }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION") pm.queryIntentActivities(launcher, 0)
            }
        }.getOrDefault(emptyList())
        return apps.firstOrNull { app ->
            val pkg = app.activityInfo?.packageName ?: return@firstOrNull false
            pkg != context.packageName && looksLikeRootManager(pkg, runCatching { app.loadLabel(pm).toString() }.getOrNull())
        }?.activityInfo?.packageName
    }

    /**
     * The timeout has to kill the process, not just stop waiting for it: a
     * Magisk prompt left unanswered would otherwise hold both the pipe and
     * the reader coroutine open behind us.
     */
    private suspend fun probe(): Boolean = withContext(Dispatchers.IO) {
        var process: Process? = null
        try {
            withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                val started = runCatching { RootShell.exec("id") }.getOrNull() ?: return@withTimeoutOrNull false
                process = started
                val output = started.inputStream.bufferedReader().use { it.readText() }
                started.waitFor()
                RootShell.isRootUid(output)
            } ?: false
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { process?.destroy() }
        }
    }
}
