package com.kizakiworks.kizstall.core

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class FailureKindTest {

    private fun kind(raw: String?, status: Int = PackageInstaller.STATUS_FAILURE) =
        FailureKind.of(status, raw)

    @Test
    fun `a test-only package is named as such by either engine`() {
        assertEquals(
            FailureKind.TEST_ONLY,
            kind("Failure [INSTALL_FAILED_TEST_ONLY: Failed to install test-only apk. Did you forget to add -t?]"),
        )
        assertEquals(
            FailureKind.TEST_ONLY,
            kind("INSTALL_FAILED_TEST_ONLY: installPackageLI", PackageInstaller.STATUS_FAILURE_INVALID),
        )
    }

    @Test
    fun `other codes have their own explanation`() {
        mapOf(
            "INSTALL_FAILED_DEPRECATED_SDK_VERSION" to FailureKind.DEPRECATED_SDK,
            "INSTALL_FAILED_USER_RESTRICTED" to FailureKind.USER_RESTRICTED,
            "INSTALL_FAILED_DUPLICATE_PERMISSION" to FailureKind.CLASHES_WITH_APP,
            "INSTALL_FAILED_CONFLICTING_PROVIDER" to FailureKind.CLASHES_WITH_APP,
            "INSTALL_FAILED_MISSING_SHARED_LIBRARY" to FailureKind.MISSING_LIBRARY,
            "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES" to FailureKind.SPLIT_SIGNATURE,
            "INSTALL_PARSE_FAILED_NO_CERTIFICATES" to FailureKind.UNSIGNED,
            "INSTALL_FAILED_INVALID_APK" to FailureKind.INVALID,
            "INSTALL_PARSE_FAILED_NOT_APK" to FailureKind.INVALID,
        ).forEach { (code, expected) -> assertEquals(code, expected, kind("Failure [$code: detail]")) }
    }

    @Test
    fun `splits signed with different keys are not just invalid`() {
        // Word for word what Android 17 answered through the shell engine.
        val raw = "Failure [INSTALL_FAILED_INVALID_APK: " +
            "android.content.pm.parsing.ApkLite@d4f2a4f signatures are inconsistent]"
        assertEquals(FailureKind.SPLIT_SIGNATURE, kind(raw))
        assertEquals(FailureKind.SPLIT_SIGNATURE, kind(raw, PackageInstaller.STATUS_FAILURE_INVALID))
    }

    @Test
    fun `the status decides when the text says nothing`() {
        assertEquals(FailureKind.ABORTED, kind(null, PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(FailureKind.BLOCKED, kind("", PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals(FailureKind.UNKNOWN, kind("something new"))
    }

    @Test
    fun `earlier translations are unchanged`() {
        assertEquals(FailureKind.SIGNATURE, kind("INSTALL_FAILED_UPDATE_INCOMPATIBLE: x"))
        assertEquals(FailureKind.DOWNGRADE, kind("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]"))
        assertEquals(FailureKind.ABORTED, kind("Failure [INSTALL_FAILED_ABORTED: User rejected permissions]"))
    }
}
