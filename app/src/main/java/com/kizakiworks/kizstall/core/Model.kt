package com.kizakiworks.kizstall.core

import android.net.Uri

enum class ArchiveFormat(val label: String) {
    APK("APK"), APKS("APKS"), XAPK("XAPK"), APKM("APKM"), ZIP("ZIP")
}

/** Display/recommendation category of a split APK inside a container. */
enum class SplitCategory { BASE, ABI, DENSITY, LANGUAGE, FEATURE, UNKNOWN }

enum class ArchiveWarning { HAS_OBB, ENCRYPTED_ENTRIES, NO_ABI_MATCH }

data class SplitItem(
    /** Zip entry path inside the container; empty string when the Uri itself is a bare APK. */
    val entryName: String,
    val displayName: String,
    val size: Long,
    val category: SplitCategory,
    val config: String? = null,
    val recommended: Boolean = false,
    val required: Boolean = false,
)

data class ArchiveInfo(
    val uri: Uri,
    val fileName: String,
    val format: ArchiveFormat,
    val packageName: String? = null,
    val appName: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val splits: List<SplitItem> = emptyList(),
    val obbEntries: List<String> = emptyList(),
    /** What those expansion files weigh, for anywhere the package's size is shown. */
    val obbBytes: Long = 0L,
    val warnings: List<ArchiveWarning> = emptyList(),
    /** Parsed from the base APK's binary manifest; drives preflight checks. */
    val baseManifest: ApkManifestInfo? = null,
    /** ABIs found as lib/<abi>/ inside a bare APK, or derived from ABI splits. */
    val nativeAbis: List<String> = emptyList(),
    /** SHA-256 of the base APK signing certificate, when cheaply readable. */
    val certSha256: String? = null,
)

class InspectException(val kind: Kind, cause: Throwable? = null) : Exception(kind.name, cause) {
    enum class Kind { NOT_A_ZIP, NO_APK_INSIDE, AAB_NOT_INSTALLABLE, CANT_OPEN }
}
