package com.kizakiworks.kizstall.root

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PatternMatcher
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Command-line entry point, run with `app_process` as the system UID.
 *
 * `addPersistentPreferredActivity` is the one way to make an app the fixed handler for
 * an intent, and the package manager accepts it from UID 1000 only, so it cannot be
 * called from the app's own process. Started by
 * [com.kizakiworks.kizstall.install.DefaultInstaller] through root.
 *
 * Arguments: `on|off <package> <activity class> <user id>`. Prints `OK` or `ERR ...`.
 */
object DefaultInstallerTool {

    private val APK_TYPES = listOf(
        "application/vnd.android.package-archive",
        "application/xapk-package-archive",
        "application/vnd.apkm",
    )

    /** Generic types that file managers use for bundles; claimed only for matching file names. */
    private val GENERIC_TYPES = listOf("application/octet-stream", "application/zip")

    private val SUFFIXES = listOf(".apk", ".apks", ".xapk", ".apkm")

    private val ACTIONS = listOf(Intent.ACTION_VIEW, "android.intent.action.INSTALL_PACKAGE")

    private val SCHEMES = listOf("content", "file")

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val (mode, pkg, activity, user) = args
            val userId = user.toInt()
            val manager = packageManager()
            val api = Class.forName("android.content.pm.IPackageManager")
            val int = Int::class.javaPrimitiveType

            // Always start clean, so turning it on twice does not stack entries.
            api.getMethod("clearPackagePersistentPreferredActivities", String::class.java, int)
                .invoke(manager, pkg, userId)
            runCatching { api.getMethod("clearPackagePreferredActivities", String::class.java).invoke(manager, pkg) }

            if (mode == "on") {
                val add = api.getMethod(
                    "addPersistentPreferredActivity",
                    IntentFilter::class.java, ComponentName::class.java, int,
                )
                val target = ComponentName(pkg, activity)
                filters().forEach { add.invoke(manager, it, target, userId) }
            }
            println("OK")
            // What the system hands an APK to now. Some makers accept the call and then
            // ignore it, and this is the only way to see that from here.
            val now = resolved(manager, pkg, userId)
            if (mode == "on" && !now.startsWith("$pkg/")) {
                // Ignored, so leave nothing behind that claims otherwise.
                api.getMethod("clearPackagePersistentPreferredActivities", String::class.java, int)
                    .invoke(manager, pkg, userId)
            }
            println("RESOLVED $now")
        } catch (t: Throwable) {
            val cause = (t as? InvocationTargetException)?.targetException ?: t
            println("ERR $cause")
            exitProcess(1)
        }
    }

    /** The component that would open a package file, as `package/class`, or `?`. */
    private fun resolved(manager: Any, pkg: String, userId: Int): String = try {
        val probe = Intent(Intent.ACTION_VIEW)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setDataAndType(Uri.parse("content://$pkg.probe/probe.apk"), APK_TYPES.first())
        val method = Class.forName("android.content.pm.IPackageManager").methods
            .first { it.name == "resolveIntent" && it.parameterTypes.size == 4 }
        val flags: Any = if (method.parameterTypes[2] == java.lang.Long.TYPE) 0x10000L else 0x10000
        val info = method.invoke(manager, probe, APK_TYPES.first(), flags, userId)
        val activity = info?.javaClass?.getField("activityInfo")?.get(info)
        if (activity == null) "?" else {
            val cls = activity.javaClass
            "${cls.getField("packageName").get(activity)}/${cls.getField("name").get(activity)}"
        }
    } catch (t: Throwable) {
        "?"
    }

    private fun filters(): List<IntentFilter> = buildList {
        for (action in ACTIONS) {
            for (scheme in SCHEMES) {
                APK_TYPES.forEach { type -> add(filter(action, scheme, type)) }
                // .apks has no type of its own. Matching on the file name keeps every
                // other zip and binary file with whatever opens it today.
                if (Build.VERSION.SDK_INT >= 31) {
                    GENERIC_TYPES.forEach { type ->
                        add(filter(action, scheme, type).apply {
                            addDataAuthority("*", null)
                            SUFFIXES.forEach {
                                addDataPath(it, PatternMatcher.PATTERN_SUFFIX)
                                addDataPath(it.uppercase(), PatternMatcher.PATTERN_SUFFIX)
                            }
                        })
                    }
                }
            }
        }
        // Older callers send the install action with no MIME type at all.
        for (scheme in SCHEMES) {
            add(IntentFilter("android.intent.action.INSTALL_PACKAGE").apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme(scheme)
            })
        }
    }

    private fun filter(action: String, scheme: String, type: String) = IntentFilter(action).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataScheme(scheme)
        addDataType(type)
    }

    private fun packageManager(): Any {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, "package") as IBinder
        return Class.forName("android.content.pm.IPackageManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)!!
    }
}
