package com.kizakiworks.kizstall.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.zip.ZipFile

/**
 * Everything worth showing about one installed app beyond the list row. Read only when
 * someone asks for it, because it opens the APKs to see which processors they ship for.
 */
data class AppDetails(
    val minSdk: Int?,
    val targetSdk: Int,
    val firstInstalled: Long,
    val lastUpdated: Long,
    /** Name of the app that installed it, or its package name; null when Android records none. */
    val installer: String?,
    val permissionCount: Int,
    val abis: List<String>,
    val splitNames: List<String>,
    val apkPath: String,
) {
    companion object {

        fun load(context: Context, app: InstalledApp): AppDetails? {
            val pm = context.packageManager
            val info = runCatching {
                pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            }.getOrNull() ?: return null
            val application = info.applicationInfo ?: return null

            val installerPackage = runCatching {
                if (Build.VERSION.SDK_INT >= 30) {
                    pm.getInstallSourceInfo(app.packageName).installingPackageName
                } else {
                    @Suppress("DEPRECATION") pm.getInstallerPackageName(app.packageName)
                }
            }.getOrNull()
            val installer = installerPackage?.let { pkg ->
                // A readable name when Android lets us see that app, otherwise its package name.
                runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
                    .getOrDefault(pkg)
            }

            return AppDetails(
                minSdk = application.minSdkVersion,
                targetSdk = application.targetSdkVersion,
                firstInstalled = info.firstInstallTime,
                lastUpdated = info.lastUpdateTime,
                installer = installer,
                permissionCount = info.requestedPermissions?.size ?: 0,
                abis = nativeAbis(listOf(app.sourceDir) + app.splitSourceDirs),
                splitNames = app.splitSourceDirs.map { it.substringAfterLast('/') },
                apkPath = app.sourceDir,
            )
        }

        private fun nativeAbis(paths: List<String>): List<String> {
            val found = sortedSetOf<String>()
            paths.forEach { path ->
                runCatching {
                    ZipFile(path).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            abiOf(entries.nextElement().name)?.let(found::add)
                        }
                    }
                }
            }
            return found.toList()
        }

        /** `lib/arm64-v8a/libfoo.so` -> `arm64-v8a`; anything else -> null. */
        internal fun abiOf(entry: String): String? {
            if (!entry.startsWith("lib/") || !entry.endsWith(".so")) return null
            return entry.removePrefix("lib/").substringBefore('/', "").ifEmpty { null }
        }
    }
}
