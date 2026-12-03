package com.kizakiworks.kizstall.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.kizakiworks.kizstall.R

enum class IssueLevel { INFO, WARNING, BLOCKER }

data class PreflightIssue(
    val level: IssueLevel,
    val messageRes: Int,
    val args: List<Any> = emptyList(),
)

/**
 * Checks run *before* the install session is created, so problems surface
 * as readable advice instead of an INSTALL_FAILED_* code after a long write.
 *
 * Signature mismatch is included: [ApkSignature] reads the signing block
 * from the tail of the APK, so the certificate costs a few kilobytes rather
 * than a pass over the whole package. When it cannot be read (v1-only
 * signing, or a deflated entry that would need inflating) the check is
 * skipped and the failure is still translated afterwards.
 */
object Preflight {

    fun check(
        context: Context,
        manifest: ApkManifestInfo?,
        selectedBytes: Long,
        certSha256: String? = null,
        obbBytes: Long = 0L,
    ): List<PreflightIssue> {
        val issues = mutableListOf<PreflightIssue>()

        manifest?.minSdk?.let { min ->
            if (min > Build.VERSION.SDK_INT) {
                issues += PreflightIssue(
                    IssueLevel.BLOCKER, R.string.pf_min_sdk, listOf(min, Build.VERSION.SDK_INT)
                )
            }
        }

        val pkg = manifest?.packageName
        if (pkg != null) {
            val installed = runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
            }.getOrNull()

            if (installed != null) {
                val installedCode =
                    if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode
                    else @Suppress("DEPRECATION") installed.versionCode.toLong()
                val newCode = manifest.versionCode

                if (newCode != null) {
                    when {
                        newCode < installedCode -> issues += PreflightIssue(
                            IssueLevel.WARNING, R.string.pf_downgrade,
                            listOf(installed.versionName ?: installedCode, manifest.versionName ?: newCode),
                        )
                        newCode == installedCode -> issues += PreflightIssue(
                            IssueLevel.INFO, R.string.pf_reinstall, listOf(installed.versionName ?: installedCode)
                        )
                        else -> issues += PreflightIssue(
                            IssueLevel.INFO, R.string.pf_update,
                            listOf(installed.versionName ?: installedCode, manifest.versionName ?: newCode),
                        )
                    }
                }

                // Android rejects a signature change outright, and only says
                // so after the whole package is written. Catching it here
                // saves the write; the fix is always the same.
                if (certSha256 != null && installedCertificates(context, pkg).let {
                        it.isNotEmpty() && certSha256 !in it
                    }
                ) {
                    issues += PreflightIssue(IssueLevel.BLOCKER, R.string.pf_signature)
                }

                val isSystem = installed.applicationInfo?.let {
                    it.flags and ApplicationInfo.FLAG_SYSTEM != 0
                } ?: false
                if (isSystem) issues += PreflightIssue(IssueLevel.WARNING, R.string.pf_system_app)
            }
        }

        // Sessions are staged before commit, so the APKs need room twice over. Expansion
        // files are copied once, after that.
        val free = runCatching { context.filesDir.freeSpace }.getOrDefault(Long.MAX_VALUE)
        if (selectedBytes > 0 && free < selectedBytes * 2 + obbBytes) {
            issues += PreflightIssue(IssueLevel.BLOCKER, R.string.pf_storage)
        }

        return issues
    }

    /**
     * Every certificate that may sign an update: the rotation history, so a
     * legitimately re-keyed app is not flagged.
     */
    private fun installedCertificates(context: Context, pkg: String): Set<String> = runCatching {
        val info = context.packageManager.getPackageInfo(
            pkg, PackageManager.GET_SIGNING_CERTIFICATES
        )
        val signing = info.signingInfo ?: return emptySet()
        val signatures =
            if (signing.hasMultipleSigners()) signing.apkContentsSigners
            else signing.signingCertificateHistory
        signatures.orEmpty().map { ApkSignature.sha256Hex(it.toByteArray()) }.toSet()
    }.getOrDefault(emptySet())

    fun hasBlocker(issues: List<PreflightIssue>): Boolean =
        issues.any { it.level == IssueLevel.BLOCKER }
}
