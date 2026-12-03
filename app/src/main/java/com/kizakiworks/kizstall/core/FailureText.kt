package com.kizakiworks.kizstall.core

import android.content.Context
import android.content.pm.PackageInstaller
import com.kizakiworks.kizstall.R

/** Why an install failed, as far as the installer lets us tell. */
enum class FailureKind {
    SIGNATURE, ABORTED, VERIFICATION, TEST_ONLY, DEPRECATED_SDK, USER_RESTRICTED, CLASHES_WITH_APP,
    MISSING_LIBRARY, SPLIT_SIGNATURE, UNSIGNED, DOWNGRADE, MISSING_SPLIT, ABI, OLDER_SDK, STORAGE,
    BLOCKED, CONFLICT, INCOMPATIBLE, INVALID, UNKNOWN;

    companion object {
        /**
         * The text is read first: the shell engines report only a generic failure status, and
         * the standard engine files several distinct causes under "invalid".
         */
        fun of(status: Int, rawMessage: String?): FailureKind {
            val raw = rawMessage.orEmpty()
            fun says(vararg codes: String) = codes.any { it in raw }
            return when {
                says("INSTALL_FAILED_UPDATE_INCOMPATIBLE", "signatures do not match") -> SIGNATURE
                says("INSTALL_FAILED_ABORTED") -> ABORTED
                // Play Protect or a vendor check said no, or the user declined its prompt.
                says("INSTALL_FAILED_VERIFICATION_FAILURE") -> VERIFICATION
                says("INSTALL_FAILED_TEST_ONLY") -> TEST_ONLY
                says("INSTALL_FAILED_DEPRECATED_SDK_VERSION") -> DEPRECATED_SDK
                says("INSTALL_FAILED_USER_RESTRICTED") -> USER_RESTRICTED
                says("INSTALL_FAILED_DUPLICATE_PERMISSION", "INSTALL_FAILED_CONFLICTING_PROVIDER") ->
                    CLASHES_WITH_APP
                says("INSTALL_FAILED_MISSING_SHARED_LIBRARY") -> MISSING_LIBRARY
                // The shell engines file this one under "invalid APK" and only the wording tells.
                says("INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES", "signatures are inconsistent") ->
                    SPLIT_SIGNATURE
                says("INSTALL_PARSE_FAILED_NO_CERTIFICATES") -> UNSIGNED
                says("INSTALL_FAILED_VERSION_DOWNGRADE") -> DOWNGRADE
                says("INSTALL_FAILED_MISSING_SPLIT") -> MISSING_SPLIT
                says("INSTALL_FAILED_NO_MATCHING_ABIS") -> ABI
                says("INSTALL_FAILED_OLDER_SDK") -> OLDER_SDK
                says("INSTALL_FAILED_INSUFFICIENT_STORAGE") -> STORAGE
                says("INSTALL_FAILED_INVALID_APK", "INSTALL_PARSE_FAILED_NOT_APK") -> INVALID
                else -> when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> ABORTED
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> BLOCKED
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> CONFLICT
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> INCOMPATIBLE
                    PackageInstaller.STATUS_FAILURE_STORAGE -> STORAGE
                    PackageInstaller.STATUS_FAILURE_INVALID -> INVALID
                    else -> UNKNOWN
                }
            }
        }
    }
}

/**
 * Turns installer output into something a person can act on.
 *
 * Shared rather than owned by the UI because the install service writes the
 * same text into the history log — storing the raw `INSTALL_FAILED_*` string
 * there would undo the whole point of translating it in the first place.
 */
object FailureText {

    fun of(context: Context, status: Int, rawMessage: String?): String = context.getString(
        when (FailureKind.of(status, rawMessage)) {
            FailureKind.SIGNATURE -> R.string.err_signature
            FailureKind.ABORTED -> R.string.err_aborted
            FailureKind.VERIFICATION -> R.string.err_verification
            FailureKind.TEST_ONLY -> R.string.err_test_only
            FailureKind.DEPRECATED_SDK -> R.string.err_deprecated_sdk
            FailureKind.USER_RESTRICTED -> R.string.err_user_restricted
            FailureKind.CLASHES_WITH_APP -> R.string.err_clashes_with_app
            FailureKind.MISSING_LIBRARY -> R.string.err_missing_library
            FailureKind.SPLIT_SIGNATURE -> R.string.err_split_signature
            FailureKind.UNSIGNED -> R.string.err_unsigned
            FailureKind.DOWNGRADE -> R.string.err_downgrade
            FailureKind.MISSING_SPLIT -> R.string.err_missing_split
            FailureKind.ABI -> R.string.err_abi
            FailureKind.OLDER_SDK -> R.string.err_older_sdk
            FailureKind.STORAGE -> R.string.err_storage
            FailureKind.BLOCKED -> R.string.err_blocked
            FailureKind.CONFLICT -> R.string.err_conflict
            FailureKind.INCOMPATIBLE -> R.string.err_incompatible
            FailureKind.INVALID -> R.string.err_invalid
            FailureKind.UNKNOWN -> R.string.err_unknown
        }
    )
}
