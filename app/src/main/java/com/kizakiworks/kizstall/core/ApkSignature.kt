package com.kizakiworks.kizstall.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.security.MessageDigest

/**
 * Reads the signing certificate out of an APK's v2/v3 signing block.
 *
 * A signature mismatch is the most common sideload failure, and Android only
 * reports it after the whole package has been written. The signing block sits
 * immediately before the central directory, so with random access the
 * certificate costs a few kilobytes of reads instead of a full pass over the
 * APK — cheap enough to check before the install starts.
 *
 * Only v2/v3 are handled. A v1-only (JAR-signed) APK needs the PKCS#7 blob in
 * META-INF parsed instead; those are rare enough now that returning null and
 * skipping the check is the better trade.
 */
object ApkSignature {

    private const val EOCD_MAGIC = 0x06054B50
    private const val EOCD_MIN_SIZE = 22
    private const val MAX_COMMENT = 0xFFFF

    private val BLOCK_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

    // Ordered newest first: a v3.1/v3 block describes the current signer,
    // while v2 may still carry a rotated-away certificate.
    private val SCHEME_IDS = intArrayOf(0x1b93ad61, 0xf05368c0.toInt(), 0x7109871a)

    /**
     * SHA-256 of the first signing certificate, uppercase hex, or null when the
     * APK is not v2/v3 signed or the structure does not parse.
     *
     * [start] and [length] bound the APK inside [channel], which lets this run
     * against a bare APK (offset 0) or against a stored entry inside a
     * container without copying it out.
     */
    fun certSha256(channel: SeekableByteChannel, start: Long, length: Long): String? = runCatching {
        val cdOffset = centralDirectoryOffset(channel, start, length) ?: return null
        val pairs = signingBlockPairs(channel, start, cdOffset) ?: return null

        for (id in SCHEME_IDS) {
            val value = pairs[id] ?: continue
            firstCertificate(value)?.let { return sha256Hex(it) }
        }
        null
    }.getOrNull()

    /** Offset of the central directory, relative to the start of the APK. */
    private fun centralDirectoryOffset(channel: SeekableByteChannel, start: Long, length: Long): Long? {
        val tailSize = minOf(length, (EOCD_MIN_SIZE + MAX_COMMENT).toLong()).toInt()
        if (tailSize < EOCD_MIN_SIZE) return null
        val tailStart = start + length - tailSize
        val tail = read(channel, tailStart, tailSize) ?: return null
        val buf = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)

        // Scan back for the EOCD signature; a zip comment can push it away
        // from the very end of the file.
        for (i in tailSize - EOCD_MIN_SIZE downTo 0) {
            if (buf.getInt(i) != EOCD_MAGIC) continue
            val commentLength = buf.getShort(i + 20).toInt() and 0xFFFF
            if (i + EOCD_MIN_SIZE + commentLength != tailSize) continue
            return buf.getInt(i + 16).toLong() and 0xFFFFFFFFL
        }
        return null
    }

    /** id -> value for every pair in the signing block, or null if absent. */
    private fun signingBlockPairs(
        channel: SeekableByteChannel,
        start: Long,
        cdOffset: Long,
    ): Map<Int, ByteArray>? {
        if (cdOffset < 32) return null
        val footer = read(channel, start + cdOffset - 24, 24) ?: return null
        if (!footer.regionMatches(8, BLOCK_MAGIC)) return null

        val blockSize = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN).getLong(0)
        // blockSize counts everything after the leading size field, so the
        // pairs begin exactly blockSize back from the central directory.
        if (blockSize < 24 || blockSize > cdOffset) return null
        val pairsStart = cdOffset - blockSize
        val pairsSize = (cdOffset - 24 - pairsStart).toInt()
        if (pairsSize <= 0 || pairsSize > 32 * 1024 * 1024) return null

        val pairs = read(channel, start + pairsStart, pairsSize) ?: return null
        val buf = ByteBuffer.wrap(pairs).order(ByteOrder.LITTLE_ENDIAN)
        val result = mutableMapOf<Int, ByteArray>()
        while (buf.remaining() >= 12) {
            val size = buf.getLong()
            if (size < 4 || size > buf.remaining()) break
            val id = buf.getInt()
            val value = ByteArray((size - 4).toInt())
            buf.get(value)
            result[id] = value
        }
        return result.takeIf { it.isNotEmpty() }
    }

    /**
     * signers -> signer -> signed data -> certificates -> first certificate,
     * every level a uint32 length prefix.
     */
    private fun firstCertificate(schemeValue: ByteArray): ByteArray? {
        val signers = lengthPrefixed(ByteBuffer.wrap(schemeValue).order(ByteOrder.LITTLE_ENDIAN))
            ?: return null
        val signer = lengthPrefixed(signers) ?: return null
        val signedData = lengthPrefixed(signer) ?: return null
        lengthPrefixed(signedData) ?: return null // digests, unused
        val certificates = lengthPrefixed(signedData) ?: return null
        val cert = lengthPrefixed(certificates) ?: return null
        return ByteArray(cert.remaining()).also { cert.get(it) }
    }

    /** Slices off a uint32-length-prefixed chunk and advances past it. */
    private fun lengthPrefixed(buf: ByteBuffer): ByteBuffer? {
        if (buf.remaining() < 4) return null
        val len = buf.getInt()
        if (len < 0 || len > buf.remaining()) return null
        val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN).limit(len) as ByteBuffer
        buf.position(buf.position() + len)
        return slice
    }

    private fun read(channel: SeekableByteChannel, at: Long, size: Int): ByteArray? = runCatching {
        val buf = ByteBuffer.allocate(size)
        channel.position(at)
        while (buf.hasRemaining()) {
            if (channel.read(buf) < 0) return null
        }
        buf.array()
    }.getOrNull()

    private fun ByteArray.regionMatches(at: Int, other: ByteArray): Boolean {
        if (at + other.size > size) return false
        return other.indices.all { this[at + it] == other[it] }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02X".format(it) }
}
