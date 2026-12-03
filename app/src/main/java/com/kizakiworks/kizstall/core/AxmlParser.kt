package com.kizakiworks.kizstall.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ApkManifestInfo(
    val packageName: String? = null,
    val versionCode: Long? = null,
    val versionName: String? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val splitName: String? = null,
    val permissions: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    /** The app's name, when the manifest spells it out. */
    val label: String? = null,
    /** Or the string resource that holds it; see [ResourceTable]. */
    val labelRes: Int? = null,
)

/**
 * Minimal reader for Android's binary XML format, enough to pull identity
 * and SDK levels out of an APK's AndroidManifest.xml.
 *
 * PackageManager.getPackageArchiveInfo() would do the same job but needs a
 * real file path, which would mean extracting the base APK first — exactly
 * what this app exists to avoid.
 */
object AxmlParser {

    private const val RES_XML_TYPE = 0x0003
    private const val CHUNK_STRING_POOL = 0x0001
    private const val CHUNK_START_ELEMENT = 0x0102
    private const val UTF8_FLAG = 1 shl 8

    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11

    private val INTERESTING_TAGS = setOf("manifest", "application", "uses-sdk", "uses-permission", "uses-feature")

    fun parse(bytes: ByteArray): ApkManifestInfo? {
        if (bytes.size < 8) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (u16(buf, 0) != RES_XML_TYPE) return null

        var strings: List<String> = emptyList()
        var info = ApkManifestInfo()
        var pos = u16(buf, 2)

        while (pos + 8 <= bytes.size) {
            val type = u16(buf, pos)
            val headerSize = u16(buf, pos + 2)
            val size = buf.getInt(pos + 4)
            if (size <= 0 || pos + size > bytes.size) break

            when (type) {
                CHUNK_STRING_POOL -> strings = readStringPool(buf, bytes, pos, headerSize)
                CHUNK_START_ELEMENT -> info = readElement(buf, pos, headerSize, strings, info)
            }
            pos += size
        }
        return info.takeIf { it.packageName != null || it.splitName != null }
    }

    private fun readElement(
        buf: ByteBuffer,
        pos: Int,
        headerSize: Int,
        strings: List<String>,
        acc: ApkManifestInfo,
    ): ApkManifestInfo {
        val ext = pos + headerSize
        val tag = strings.getOrNull(buf.getInt(ext + 4)) ?: return acc
        if (tag !in INTERESTING_TAGS) return acc

        val attrStart = u16(buf, ext + 8)
        val attrSize = u16(buf, ext + 10)
        val attrCount = u16(buf, ext + 12)
        var out = acc

        for (i in 0 until attrCount) {
            val a = ext + attrStart + i * attrSize
            if (a + 20 > buf.capacity()) break
            val name = strings.getOrNull(buf.getInt(a + 4)) ?: continue
            val rawValue = buf.getInt(a + 8)
            val dataType = buf.get(a + 15).toInt() and 0xFF
            val data = buf.getInt(a + 16)

            val asInt: Int? = if (dataType == TYPE_INT_DEC || dataType == TYPE_INT_HEX) data else null
            val asString: String? = when {
                dataType == TYPE_STRING -> strings.getOrNull(data)
                rawValue >= 0 -> strings.getOrNull(rawValue)
                else -> null
            }

            out = when {
                tag == "manifest" && name == "package" -> out.copy(packageName = asString)
                tag == "manifest" && name == "versionCode" ->
                    out.copy(versionCode = (asInt?.toLong() ?: asString?.toLongOrNull()))
                tag == "manifest" && name == "versionName" -> out.copy(versionName = asString)
                tag == "manifest" && name == "split" -> out.copy(splitName = asString)
                tag == "application" && name == "label" ->
                    if (dataType == TYPE_REFERENCE) out.copy(labelRes = data) else out.copy(label = asString)
                tag == "uses-sdk" && name == "minSdkVersion" ->
                    out.copy(minSdk = asInt ?: asString?.toIntOrNull())
                tag == "uses-sdk" && name == "targetSdkVersion" ->
                    out.copy(targetSdk = asInt ?: asString?.toIntOrNull())
                tag == "uses-permission" && name == "name" && asString != null ->
                    out.copy(permissions = out.permissions + asString)
                tag == "uses-feature" && name == "name" && asString != null ->
                    out.copy(features = out.features + asString)
                else -> out
            }
        }
        return out
    }

    private fun readStringPool(
        buf: ByteBuffer,
        bytes: ByteArray,
        pos: Int,
        headerSize: Int,
    ): List<String> {
        val count = buf.getInt(pos + 8)
        if (count <= 0 || count > 100_000) return emptyList()
        val flags = buf.getInt(pos + 16)
        val stringsStart = buf.getInt(pos + 20)
        val utf8 = (flags and UTF8_FLAG) != 0
        val offsets = pos + headerSize

        return (0 until count).map { i ->
            val at = offsets + i * 4
            if (at + 4 > bytes.size) return@map ""
            val off = pos + stringsStart + buf.getInt(at)
            if (off < 0 || off >= bytes.size) "" else readString(buf, bytes, off, utf8)
        }
    }

    private fun readString(buf: ByteBuffer, bytes: ByteArray, off: Int, utf8: Boolean): String =
        runCatching {
            if (utf8) {
                var p = off
                var n = bytes[p].toInt() and 0xFF; p++
                if (n and 0x80 != 0) p++ // character count, possibly two bytes — unused
                var len = bytes[p].toInt() and 0xFF; p++
                if (len and 0x80 != 0) {
                    len = ((len and 0x7F) shl 8) or (bytes[p].toInt() and 0xFF); p++
                }
                String(bytes, p, len.coerceAtMost(bytes.size - p), Charsets.UTF_8)
            } else {
                var len = u16(buf, off)
                var p = off + 2
                if (len and 0x8000 != 0) {
                    len = ((len and 0x7FFF) shl 16) or u16(buf, p); p += 2
                }
                String(bytes, p, (len * 2).coerceAtMost(bytes.size - p), Charsets.UTF_16LE)
            }
        }.getOrDefault("")

    private fun u16(buf: ByteBuffer, at: Int): Int = buf.getShort(at).toInt() and 0xFFFF
}
