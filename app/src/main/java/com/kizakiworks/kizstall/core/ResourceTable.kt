package com.kizakiworks.kizstall.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Reads one string out of an APK's `resources.arsc`.
 *
 * A manifest usually names the app by resource reference, and resolving it through
 * PackageManager needs a real file path. This looks the single entry up directly, so an
 * uninstalled APK can be shown by its name instead of by whatever the file is called.
 */
object ResourceTable {

    private const val CHUNK_STRING_POOL = 0x0001
    private const val CHUNK_TABLE = 0x0002
    private const val CHUNK_PACKAGE = 0x0200
    private const val CHUNK_TYPE = 0x0201

    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03

    private const val TYPE_FLAG_SPARSE = 0x01
    private const val TYPE_FLAG_OFFSET16 = 0x02
    private const val ENTRY_FLAG_COMPLEX = 0x0001
    private const val ENTRY_FLAG_COMPACT = 0x0008
    private const val UTF8_FLAG = 1 shl 8

    private const val MAX_REFERENCES = 5

    private class Value(val type: Int, val data: Int, val language: String, val country: String)

    /** The string behind [resourceId] in the best match for [locale], or null if unreadable. */
    fun string(table: ByteArray, resourceId: Int, locale: Locale): String? = runCatching {
        val buf = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.u16(0) != CHUNK_TABLE) return null

        var id = resourceId
        repeat(MAX_REFERENCES) {
            val value = best(buf, id, locale) ?: return null
            when (value.type) {
                TYPE_STRING -> return globalString(buf, value.data)?.trim()?.ifEmpty { null }
                TYPE_REFERENCE -> id = value.data
                else -> return null
            }
        }
        null
    }.getOrNull()

    /** The user's own language and region first, then the language, then the app's default. */
    private fun best(buf: ByteBuffer, id: Int, locale: Locale): Value? {
        val candidates = values(buf, id)
        return candidates.firstOrNull { it.language == locale.language && it.country == locale.country }
            ?: candidates.firstOrNull { it.language == locale.language && it.country.isEmpty() }
            ?: candidates.firstOrNull { it.language.isEmpty() }
            ?: candidates.firstOrNull()
    }

    private fun values(buf: ByteBuffer, id: Int): List<Value> {
        val packageId = id ushr 24
        val typeId = (id ushr 16) and 0xFF
        val entry = id and 0xFFFF
        val found = mutableListOf<Value>()
        forEachChunk(buf, buf.u16(2), buf.capacity()) { type, pos ->
            if (type == CHUNK_PACKAGE && buf.getInt(pos + 8) == packageId) {
                forEachChunk(buf, pos + buf.u16(pos + 2), pos + buf.getInt(pos + 4)) { inner, at ->
                    if (inner == CHUNK_TYPE && buf.u8(at + 8) == typeId) {
                        value(buf, at, entry)?.let { found += it }
                    }
                }
            }
        }
        return found
    }

    /** The plain value [index] has in the type chunk at [pos], if that configuration defines it. */
    private fun value(buf: ByteBuffer, pos: Int, index: Int): Value? {
        val headerSize = buf.u16(pos + 2)
        val flags = buf.u8(pos + 9)
        val count = buf.getInt(pos + 12)
        val entriesStart = pos + buf.getInt(pos + 16)
        val offsets = pos + headerSize

        val offset: Int = when {
            flags and TYPE_FLAG_SPARSE != 0 -> (0 until count)
                .firstOrNull { buf.u16(offsets + it * 4) == index }
                ?.let { buf.u16(offsets + it * 4 + 2) * 4 } ?: return null
            index >= count -> return null
            flags and TYPE_FLAG_OFFSET16 != 0 -> buf.u16(offsets + index * 2)
                .takeIf { it != 0xFFFF }?.let { it * 4 } ?: return null
            else -> buf.getInt(offsets + index * 4).takeIf { it != -1 } ?: return null
        }

        val at = entriesStart + offset
        val entryFlags = buf.u16(at + 2)
        val type: Int
        val data: Int
        if (entryFlags and ENTRY_FLAG_COMPACT != 0) {
            type = entryFlags ushr 8
            data = buf.getInt(at + 4)
        } else {
            if (entryFlags and ENTRY_FLAG_COMPLEX != 0) return null
            val valueAt = at + buf.u16(at)
            type = buf.u8(valueAt + 3)
            data = buf.getInt(valueAt + 4)
        }
        // ResTable_config sits at offset 20: size, mcc, mnc, then language and country.
        return Value(type, data, code(buf, pos + 28), code(buf, pos + 30))
    }

    /** Two ASCII letters, or empty. Three-letter codes are packed differently and never match. */
    private fun code(buf: ByteBuffer, at: Int): String {
        val first = buf.u8(at)
        if (first == 0 || first and 0x80 != 0) return ""
        return String(charArrayOf(first.toChar(), buf.u8(at + 1).toChar()))
    }

    private fun globalString(buf: ByteBuffer, index: Int): String? {
        var result: String? = null
        forEachChunk(buf, buf.u16(2), buf.capacity()) { type, pos ->
            if (type == CHUNK_STRING_POOL && result == null) result = poolString(buf, pos, index)
        }
        return result
    }

    private fun poolString(buf: ByteBuffer, pos: Int, index: Int): String? {
        val count = buf.getInt(pos + 8)
        if (index < 0 || index >= count) return null
        val utf8 = buf.getInt(pos + 16) and UTF8_FLAG != 0
        var at = pos + buf.getInt(pos + 20) + buf.getInt(pos + buf.u16(pos + 2) + index * 4)
        return if (utf8) {
            // Character count, then byte count; each takes a second byte when the high bit is set.
            at += if (buf.u8(at) and 0x80 != 0) 2 else 1
            var length = buf.u8(at++)
            if (length and 0x80 != 0) length = ((length and 0x7F) shl 8) or buf.u8(at++)
            String(buf.array(), at, length, Charsets.UTF_8)
        } else {
            var length = buf.u16(at)
            at += 2
            if (length and 0x8000 != 0) {
                length = ((length and 0x7FFF) shl 16) or buf.u16(at)
                at += 2
            }
            String(buf.array(), at, length * 2, Charsets.UTF_16LE)
        }
    }

    private inline fun forEachChunk(buf: ByteBuffer, from: Int, until: Int, visit: (type: Int, pos: Int) -> Unit) {
        var pos = from
        while (pos + 8 <= until) {
            val size = buf.getInt(pos + 4)
            if (size < 8 || size > until - pos) return
            visit(buf.u16(pos), pos)
            pos += size
        }
    }

    private fun ByteBuffer.u8(at: Int): Int = get(at).toInt() and 0xFF

    private fun ByteBuffer.u16(at: Int): Int = getShort(at).toInt() and 0xFFFF
}
