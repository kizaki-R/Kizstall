package com.kizakiworks.kizstall.core

import android.content.Context
import android.os.Build
import java.util.Locale

object SplitClassifier {

    private val ABIS = setOf("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64", "mips", "mips64")
    private val DENSITIES = setOf("ldpi", "mdpi", "tvdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "nodpi")
    private val DENSITY_ORDER = listOf("ldpi", "mdpi", "tvdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
    private val LANG = Regex("^[a-z]{2,3}(_[A-Za-z]{2,4})?$")

    /**
     * Derive a split id from a zip entry name.
     * Handles the common conventions:
     *   base.apk / split_config.arm64_v8a.apk / config.zh.apk   (Play / SAI / XAPK)
     *   base-master.apk / base-arm64_v8a.apk / feature-zh.apk   (bundletool)
     */
    fun splitIdOf(entryName: String, packageName: String?): String {
        var id = entryName.substringAfterLast('/')
            .removeSuffix(".apk").removeSuffix(".APK")
        if (id.startsWith("split_")) id = id.removePrefix("split_")

        if ('-' in id && '.' !in id) {
            val head = id.substringBefore('-')
            val tail = id.substringAfterLast('-').removeSuffix("_2")
            return when {
                tail == "master" -> if (head == "base") "base" else head
                head == "base" -> "config.$tail"
                else -> "$head.config.$tail"
            }
        }
        if (packageName != null && id == packageName) return "base"
        return id
    }

    fun classify(splitId: String): Pair<SplitCategory, String?> {
        if (splitId == "base") return SplitCategory.BASE to null
        val cfg = splitId.substringAfterLast("config.", "")
        if (cfg.isNotEmpty() && (splitId.startsWith("config.") || ".config." in splitId)) {
            return when {
                cfg in ABIS -> SplitCategory.ABI to cfg
                cfg in DENSITIES -> SplitCategory.DENSITY to cfg
                LANG.matches(cfg) -> SplitCategory.LANGUAGE to cfg
                else -> SplitCategory.UNKNOWN to cfg
            }
        }
        return SplitCategory.FEATURE to null
    }

    /**
     * Mark the splits this device actually needs: matching ABI, closest
     * density bucket, configured languages; base and feature modules always.
     */
    fun recommend(
        context: Context,
        items: List<SplitItem>,
        extraLanguages: Set<String> = emptySet(),
    ): Pair<List<SplitItem>, List<ArchiveWarning>> {
        val warnings = mutableListOf<ArchiveWarning>()

        val deviceAbis = Build.SUPPORTED_ABIS.map { it.replace('-', '_').lowercase(Locale.ROOT) }
        val abiSplits = items.filter { it.category == SplitCategory.ABI }
        val chosenAbi = deviceAbis.firstNotNullOfOrNull { abi -> abiSplits.firstOrNull { it.config == abi } }
        if (abiSplits.isNotEmpty() && chosenAbi == null) warnings += ArchiveWarning.NO_ABI_MATCH

        val dpi = context.resources.displayMetrics.densityDpi
        val deviceBucket = when {
            dpi <= 120 -> "ldpi"
            dpi <= 160 -> "mdpi"
            dpi <= 213 -> "tvdpi"
            dpi <= 240 -> "hdpi"
            dpi <= 320 -> "xhdpi"
            dpi <= 480 -> "xxhdpi"
            else -> "xxxhdpi"
        }
        val deviceRank = DENSITY_ORDER.indexOf(deviceBucket)
        val denSplits = items.filter { it.category == SplitCategory.DENSITY && it.config != "nodpi" }
        // Prefer exact bucket, then the next one up; only fall to lower buckets last.
        val chosenDen = denSplits.minByOrNull {
            val r = DENSITY_ORDER.indexOf(it.config)
            if (r < 0) 99 else if (r >= deviceRank) r - deviceRank else (deviceRank - r) * 2 + 1
        }

        val locales = context.resources.configuration.locales
        val deviceLangs = (0 until locales.size()).map { locales[it].language }.toSet()
        val langSplits = items.filter { it.category == SplitCategory.LANGUAGE }
        val wanted = deviceLangs + extraLanguages
        val matchedLangs = langSplits.filter { (it.config ?: "").substringBefore('_') in wanted }.toSet()
        val langFallback =
            if (matchedLangs.isEmpty()) langSplits.filter { (it.config ?: "").substringBefore('_') == "en" }.toSet()
            else emptySet()

        val result = items.map { item ->
            val rec = when (item.category) {
                SplitCategory.BASE, SplitCategory.FEATURE, SplitCategory.UNKNOWN -> true
                SplitCategory.ABI -> chosenAbi == null || item == chosenAbi
                SplitCategory.DENSITY -> item.config == "nodpi" || chosenDen == null || item == chosenDen
                SplitCategory.LANGUAGE -> item in matchedLangs || item in langFallback
            }
            item.copy(recommended = rec || item.required)
        }
        return result to warnings
    }
}
