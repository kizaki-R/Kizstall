package com.kizakiworks.kizstall.core

/** Phone makers whose own settings can make a Shizuku or Root install ask for confirmation. */
enum class Vendor {
    HONOR_HUAWEI, XIAOMI, OPPO, OTHER;

    companion object {
        fun of(manufacturer: String): Vendor = when (manufacturer.trim().lowercase()) {
            "honor", "huawei" -> HONOR_HUAWEI
            "xiaomi", "redmi", "poco" -> XIAOMI
            "oppo", "oneplus", "realme" -> OPPO
            else -> OTHER
        }
    }
}

object SilentInstall {

    /** A silent commit is over in well under this; longer behind another screen means a prompt. */
    private const val PROMPT_MS = 2_000L

    /**
     * Whether an install that should have needed nobody looks as if a system screen got in
     * the way: it was turned down, or the app sat covered while the system finished.
     */
    fun wasInterrupted(rawMessage: String?, coveredForMs: Long?): Boolean {
        val raw = rawMessage.orEmpty()
        return "User rejected permissions" in raw ||
            "INSTALL_FAILED_VERIFICATION_FAILURE" in raw ||
            (coveredForMs ?: 0L) >= PROMPT_MS
    }
}
