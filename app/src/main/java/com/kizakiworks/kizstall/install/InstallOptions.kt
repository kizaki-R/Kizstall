package com.kizakiworks.kizstall.install

/**
 * Advanced flags for the install session.
 *
 * All of these map to `pm install-create` arguments, which means they need
 * shell privileges: the rootless PackageInstaller API exposes no public
 * equivalent. The settings UI marks them accordingly rather than pretending
 * they apply to both engines.
 */
data class InstallOptions(
    val allowDowngrade: Boolean = false,
    val grantAllPermissions: Boolean = false,
    val allowTestOnly: Boolean = false,
    val bypassLowTargetSdk: Boolean = false,
    /** Package name reported as the installer, e.g. com.android.vending. */
    val installerPackage: String? = null,
    /** Root engine only: open the session as the system UID. Not a `pm` flag. */
    val asSystem: Boolean = false,
) {
    fun toPmArguments(sdkInt: Int): String = buildString {
        append("-r --install-reason 4")
        if (allowDowngrade) append(" -d")
        if (grantAllPermissions) append(" -g")
        if (allowTestOnly) append(" -t")
        // The flag only exists from Android 14; older shells reject it.
        if (bypassLowTargetSdk && sdkInt >= 34) append(" --bypass-low-target-sdk-block")
        installerPackage?.takeIf { it.isNotBlank() }?.let { append(" -i ").append(it) }
    }

    val isDefault: Boolean
        get() = this == DEFAULT

    companion object {
        val DEFAULT = InstallOptions()

        /** The one source worth offering: what apps that check for a store look for. */
        const val PLAY_STORE = "com.android.vending"
    }
}
