package com.kizakiworks.kizstall.core

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.text.Collator
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val isSystem: Boolean,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val totalSize: Long,
) {
    val splitCount: Int get() = splitSourceDirs.size
}

object InstalledApps {

    /**
     * Launchable packages only, resolved through the LAUNCHER query already
     * declared in the manifest. Enumerating everything would mean asking for
     * QUERY_ALL_PACKAGES, a sensitive permission Play scrutinises heavily —
     * and apps without a launcher entry are not ones anyone exports anyway.
     */
    fun list(context: Context, includeSystem: Boolean = false): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved =
            if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
            }

        val apps = resolved
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { includeSystem || (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .mapNotNull { info -> describe(context, info) }

        val collator = Collator.getInstance(Locale.getDefault())
        return apps.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    private fun describe(context: Context, info: ApplicationInfo): InstalledApp? {
        val pm = context.packageManager
        val pkg = runCatching { pm.getPackageInfo(info.packageName, 0) }.getOrNull() ?: return null
        val splits = info.splitSourceDirs?.toList().orEmpty()
        val size = (listOf(info.sourceDir) + splits).sumOf { path ->
            runCatching { File(path).length() }.getOrDefault(0L)
        }
        return InstalledApp(
            packageName = info.packageName,
            label = pm.getApplicationLabel(info).toString(),
            versionName = pkg.versionName,
            versionCode = if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode
            else @Suppress("DEPRECATION") pkg.versionCode.toLong(),
            isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            sourceDir = info.sourceDir,
            splitSourceDirs = splits,
            totalSize = size,
        )
    }
}
