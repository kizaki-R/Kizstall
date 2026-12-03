package com.kizakiworks.kizstall.core

import android.content.Context
import android.net.Uri
import android.os.Build
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import java.util.zip.ZipEntry
import org.json.JSONObject
import java.util.Collections
import java.util.Locale

data class InspectResult(
    val info: ArchiveInfo,
    /** Kept open for the install phase when the archive is a container; null for bare APKs. */
    val source: ArchiveSource?,
)

/**
 * Content-based detection: everything is opened as a zip first, and the
 * format is decided by what is inside — never by the file extension.
 *
 *   AndroidManifest.xml at root  -> the file itself is a bare APK
 *   BundleConfig.pb              -> .aab, not installable
 *   manifest.json                -> XAPK (APKPure)
 *   info.json                    -> APKM (APKMirror)
 *   toc.pb / meta.sai_v*.json    -> APKS (bundletool / SAI)
 *   otherwise, *.apk entries     -> generic zip of splits
 */
object ArchiveInspector {

    fun inspect(
        context: Context,
        uri: Uri,
        extraLanguages: Set<String> = emptySet(),
    ): InspectResult {
        val fileName = ArchiveSource.displayName(context, uri)
        val source = ArchiveSource.open(context, uri)
        try {
            val entries = Collections.list(source.zip.entries).filterNot { it.isDirectory }
            val names = entries.map { it.name }.toSet()

            val detection = ArchiveFormatDetector.detect(names)
            if (detection is Detection.AppBundle) {
                throw InspectException(InspectException.Kind.AAB_NOT_INSTALLABLE)
            }
            if (detection is Detection.NoApk) {
                throw InspectException(InspectException.Kind.NO_APK_INSIDE)
            }

            if (detection is Detection.BareApk) {
                // The picked file itself is a single APK.
                val manifest = entries.firstOrNull { it.name == "AndroidManifest.xml" }?.let { e ->
                    runCatching { AxmlParser.parse(source.zip.getInputStream(e).use { it.readBytes() }) }
                        .getOrNull()
                }
                val abis = names.mapNotNullTo(sortedSetOf()) { n ->
                    n.substringAfter("lib/", "").substringBefore('/').takeIf {
                        it.isNotEmpty() && n.startsWith("lib/")
                    }
                }.toList()
                val certHash = source.channel?.let {
                    ApkSignature.certSha256(it, 0, source.totalSize)
                }
                val info = ArchiveInfo(
                    uri = uri,
                    fileName = fileName,
                    format = ArchiveFormat.APK,
                    appName = manifest?.let { apkLabel(it, source) },
                    certSha256 = certHash,
                    packageName = manifest?.packageName,
                    versionName = manifest?.versionName,
                    versionCode = manifest?.versionCode,
                    nativeAbis = abis,
                    warnings = if (ArchSpec(abis).unsupported(Build.SUPPORTED_ABIS.toList())) {
                        listOf(ArchiveWarning.NO_ABI_MATCH)
                    } else emptyList(),
                    splits = listOf(
                        SplitItem(
                            entryName = "",
                            displayName = fileName,
                            size = source.totalSize,
                            category = SplitCategory.BASE,
                            recommended = true,
                            required = true,
                        )
                    ),
                    baseManifest = manifest,
                )
                source.close()
                return InspectResult(info, null)
            }

            val apkEntries = entries.filter { ArchiveFormatDetector.isApk(it.name) }
            val format = (detection as Detection.Container).format
            var packageName: String? = null
            var appName: String? = null
            var versionName: String? = null
            var versionCode: Long? = null
            var splitIdByFile: Map<String, String> = emptyMap()

            fun json(name: String): JSONObject? = entries.firstOrNull { it.name == name }?.let { e ->
                runCatching {
                    JSONObject(source.zip.getInputStream(e).bufferedReader(Charsets.UTF_8).use { it.readText() })
                }.getOrNull()
            }

            when {
                "manifest.json" in names -> {
                    json("manifest.json")?.let { m ->
                        packageName = m.optString("package_name").ifEmpty { null }
                        appName = m.optString("name").ifEmpty { null }?.let(::cleanLabel)
                        versionName = m.optString("version_name").ifEmpty { null }
                        versionCode = m.optString("version_code").toLongOrNull()
                        m.optJSONArray("split_apks")?.let { sa ->
                            splitIdByFile = buildMap {
                                for (i in 0 until sa.length()) {
                                    val o = sa.optJSONObject(i) ?: continue
                                    val f = o.optString("file")
                                    val id = o.optString("id")
                                    if (f.isNotEmpty() && id.isNotEmpty()) put(f, id)
                                }
                            }
                        }
                    }
                }
                "info.json" in names -> {
                    json("info.json")?.let { m ->
                        packageName = m.optString("pname").ifEmpty { null }
                        appName = m.optString("app_name").ifEmpty { null }?.let(::cleanLabel)
                        versionName = m.optString("release_version").ifEmpty { null }
                        versionCode = m.optLong("versioncode").takeIf { it > 0 }
                    }
                }
                "meta.sai_v2.json" in names -> {
                    json("meta.sai_v2.json")?.let { m ->
                        packageName = m.optString("package").ifEmpty { null }
                        appName = m.optString("label").ifEmpty { null }?.let(::cleanLabel)
                        versionName = m.optString("version_name").ifEmpty { null }
                        versionCode = m.optLong("version_code").takeIf { it > 0 }
                    }
                }
            }

            val encrypted = apkEntries.any { !source.zip.canReadEntryData(it) }

            var items = apkEntries.map { e ->
                val splitId = splitIdByFile[e.name] ?: SplitClassifier.splitIdOf(e.name, packageName)
                val (cat, cfg) = SplitClassifier.classify(splitId)
                SplitItem(
                    entryName = e.name,
                    displayName = e.name.substringAfterLast('/'),
                    size = e.size,
                    category = cat,
                    config = cfg,
                )
            }

            // Ensure exactly one base: promote the largest non-config apk if none was detected.
            if (items.none { it.category == SplitCategory.BASE }) {
                val candidate = items.filter { it.category == SplitCategory.FEATURE }.maxByOrNull { it.size }
                    ?: items.maxByOrNull { it.size }
                items = items.map { if (it == candidate) it.copy(category = SplitCategory.BASE) else it }
            }
            items = items.map { if (it.category == SplitCategory.BASE) it.copy(required = true) else it }

            val (recommended, recWarnings) =
                SplitClassifier.recommend(context, items, extraLanguages)

            // Read identity straight from the base APK's manifest — the only
            // source that exists for plain ZIPs, and authoritative when the
            // container metadata disagrees.
            val baseEntry = items.firstOrNull { it.category == SplitCategory.BASE }
            val baseManifest = baseEntry?.let { item ->
                source.zip.getEntry(item.entryName)?.let { e ->
                    runCatching { readNestedApkManifest(source.zip.getInputStream(e)) }.getOrNull()
                }
            }

            // Only worth reading when the entry is stored: a deflated base
            // APK would have to be inflated whole just to reach its tail.
            val certHash = baseEntry?.let { item ->
                val entry = source.zip.getEntry(item.entryName)
                val channel = source.channel
                if (entry != null && channel != null &&
                    entry.method == ZipEntry.STORED && entry.dataOffset >= 0
                ) {
                    ApkSignature.certSha256(channel, entry.dataOffset, entry.size)
                } else null
            }

            val obb = entries.filter { it.name.lowercase().endsWith(".obb") }.map { it.name }
            val warnings = buildList {
                if (encrypted) add(ArchiveWarning.ENCRYPTED_ENTRIES)
                if (obb.isNotEmpty()) add(ArchiveWarning.HAS_OBB)
                addAll(recWarnings)
            }

            val info = ArchiveInfo(
                uri = uri,
                fileName = fileName,
                format = format,
                packageName = baseManifest?.packageName ?: packageName,
                appName = appName,
                versionName = versionName ?: baseManifest?.versionName,
                versionCode = versionCode ?: baseManifest?.versionCode,
                splits = recommended.sortedWith(compareBy({ it.category.ordinal }, { it.displayName })),
                obbEntries = obb,
                obbBytes = entries.filter { it.name in obb }.sumOf { it.size.coerceAtLeast(0L) },
                warnings = warnings,
                baseManifest = baseManifest,
                certSha256 = certHash,
                nativeAbis = items.filter { it.category == SplitCategory.ABI }
                    .mapNotNull { it.config?.let(ArchSpec::abiName) }
                    .sorted(),
            )
            return InspectResult(info, source)
        } catch (t: Throwable) {
            source.close()
            throw t
        }
    }

    /** The name a bare APK gives itself, in the phone's language where it has one. */
    private fun apkLabel(manifest: ApkManifestInfo, source: ArchiveSource): String? {
        manifest.label?.let { return cleanLabel(it).ifEmpty { null } }
        val resource = manifest.labelRes ?: return null
        val entry = source.zip.getEntry("resources.arsc") ?: return null
        if (entry.size !in 1..MAX_TABLE_BYTES) return null
        return runCatching {
            val table = source.zip.getInputStream(entry).use { it.readBytes() }
            ResourceTable.string(table, resource, Locale.getDefault())
        }.getOrNull()
    }

    /** Far above any real resource table, low enough not to exhaust memory on a bad one. */
    private const val MAX_TABLE_BYTES = 48L * 1024 * 1024

    /**
     * Pull AndroidManifest.xml out of an APK that is itself a zip entry.
     * aapt writes the manifest near the front, so a short sequential scan
     * finds it without decompressing the whole APK.
     */
    private fun readNestedApkManifest(input: java.io.InputStream): ApkManifestInfo? {
        ZipArchiveInputStream(input).use { zis ->
            var scanned = 0
            while (scanned++ < 400) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "AndroidManifest.xml") {
                    return AxmlParser.parse(zis.readBytes())
                }
            }
        }
        return null
    }

    /**
     * Store-export metadata (APKMirror's info.json among them) carries names as HTML, so
     * "Vitamins &amp; Supplements" arrives with the entity still in it.
     */
    internal fun cleanLabel(raw: String): String = raw
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .trim()
}
