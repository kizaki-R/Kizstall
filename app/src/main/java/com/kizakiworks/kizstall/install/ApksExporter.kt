package com.kizakiworks.kizstall.install

import com.kizakiworks.kizstall.core.InstalledApp
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes an installed app back out as a `.apks` container.
 *
 * The layout matches what SAI produced, so the result opens in this app and
 * in anything else that reads the format: every APK at the archive root,
 * plus a `meta.sai_v2.json` describing the package.
 */
object ApksExporter {

    fun export(app: InstalledApp, out: OutputStream, onProgress: (Float) -> Unit) {
        val files = (listOf(app.sourceDir) + app.splitSourceDirs).map(::File).filter { it.exists() }
        val total = files.sumOf { it.length() }.coerceAtLeast(1L)
        var written = 0L

        ZipOutputStream(out.buffered()).use { zip ->
            // APKs are already compressed internally; deflating again costs
            // real time on a 100 MB package and saves almost nothing.
            zip.setLevel(Deflater.NO_COMPRESSION)

            zip.putNextEntry(ZipEntry("meta.sai_v2.json"))
            zip.write(metadata(app).toString(2).toByteArray())
            zip.closeEntry()

            files.forEachIndexed { index, file ->
                zip.putNextEntry(ZipEntry(entryName(file, index)))
                file.inputStream().use { input ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        zip.write(buf, 0, n)
                        written += n
                        onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                zip.closeEntry()
            }
        }
    }

    /** Keep base.apk recognisable; split file names already carry their config. */
    private fun entryName(file: File, index: Int): String =
        if (index == 0) "base.apk" else file.name

    private fun metadata(app: InstalledApp) = JSONObject().apply {
        put("package", app.packageName)
        put("label", app.label)
        put("version_name", app.versionName ?: "")
        put("version_code", app.versionCode)
        put("split_apk", app.splitCount > 0)
        put("export_timestamp", System.currentTimeMillis())
    }

    fun suggestedFileName(app: InstalledApp): String {
        val safe = app.label.replace(Regex("[^\\p{L}\\p{N}._-]+"), "_").trim('_').ifEmpty { app.packageName }
        val version = app.versionName?.replace(Regex("[^\\p{N}._-]+"), "") ?: app.versionCode.toString()
        return "${safe}_$version.apks"
    }
}
