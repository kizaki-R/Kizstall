package com.kizakiworks.kizstall.core

/** What a zip listing turned out to be. */
sealed interface Detection {
    /** The picked file is itself an APK. */
    data object BareApk : Detection

    /** A publishing bundle: valid, but nothing can install it directly. */
    data object AppBundle : Detection

    data class Container(val format: ArchiveFormat) : Detection

    /** A readable zip with no APK anywhere in it. */
    data object NoApk : Detection
}

/**
 * Decides what an archive is purely from its entry names.
 *
 * Kept separate from [ArchiveInspector] so the rule that matters most —
 * content decides the format, never the extension — can be exercised
 * without a device, a Context, or a real file.
 */
object ArchiveFormatDetector {

    private const val ANDROID_MANIFEST = "AndroidManifest.xml"
    private const val BUNDLE_CONFIG = "BundleConfig.pb"

    fun detect(entryNames: Collection<String>): Detection {
        val names = entryNames.toSet()

        // Checked first: an .aab also contains APK-shaped material, and
        // saying "this is a publishing format" is far more useful than
        // failing further down.
        if (BUNDLE_CONFIG in names) return Detection.AppBundle
        if (ANDROID_MANIFEST in names) return Detection.BareApk

        if (names.none { isApk(it) }) return Detection.NoApk

        val format = when {
            "manifest.json" in names -> ArchiveFormat.XAPK
            "info.json" in names -> ArchiveFormat.APKM
            "meta.sai_v2.json" in names || "meta.sai_v1.json" in names -> ArchiveFormat.APKS
            "toc.pb" in names -> ArchiveFormat.APKS
            else -> ArchiveFormat.ZIP
        }
        return Detection.Container(format)
    }

    fun isApk(entryName: String): Boolean =
        entryName.replace('\\', '/').substringAfterLast('/').lowercase().endsWith(".apk")
}
