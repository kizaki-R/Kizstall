package com.kizakiworks.kizstall.core

/**
 * What to call a package when it does not say itself. Downloaded file names are mostly
 * version numbers, processor tags, hashes and site names around one useful word.
 */
object PackageTitle {

    private val EXTENSION = Regex("\\.(apk|apks|xapk|apkm|zip)$", RegexOption.IGNORE_CASE)
    private val BRACKETED = Regex("\\([^)]*\\)|\\[[^]]*]|【[^】]*】")
    private val SEPARATORS = Regex("[\\s_\\-+~]+")
    private val PACKAGE_NAME = Regex("[a-z][a-z0-9]*(\\.[a-zA-Z][a-zA-Z0-9]*){2,}")
    private val NOISE = listOf(
        Regex("v?\\d+([.,]\\d+)*[a-z]?", RegexOption.IGNORE_CASE),
        Regex("(?=[0-9a-f]*\\d)[0-9a-f]{6,}", RegexOption.IGNORE_CASE),
        Regex("arm|arm64|armeabi|v7a|v8a|x86|x64|64|abi|universal|noarch|(x*h|[lmt]v?)dpi|\\d+dpi", RegexOption.IGNORE_CASE),
        Regex("apk(pure|mirror|combo|monk)?|uptodown|release|signed|unsigned|debug|build|com|www", RegexOption.IGNORE_CASE),
        // Site names signing their downloads.
        Regex("(www\\.)?[a-z0-9]+\\.(com|net|org)", RegexOption.IGNORE_CASE),
    )

    fun fromFile(fileName: String, packageName: String? = null): String {
        val base = fileName.replace(EXTENSION, "").trim()
        val words = base.replace(BRACKETED, " ")
            .split(SEPARATORS)
            // A package name used as a file name is worth its last part.
            .map { word -> if (PACKAGE_NAME.matches(word)) word.substringAfterLast('.') else word }
            .map { it.trim('.') }
            .filter { word -> word.isNotEmpty() && NOISE.none { it.matches(word) } }
        val name = words.joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
            .ifEmpty { packageName?.substringAfterLast('.').orEmpty() }
            .ifEmpty { base.ifEmpty { fileName } }
        return name.replaceFirstChar { it.uppercase() }
    }

    /** Keeps both ends of a long file name, which is where the telling parts are. */
    fun shorten(fileName: String, max: Int = 34): String {
        if (fileName.length <= max) return fileName
        val tail = max / 3
        return fileName.take(max - tail - 1) + "…" + fileName.takeLast(tail)
    }
}
