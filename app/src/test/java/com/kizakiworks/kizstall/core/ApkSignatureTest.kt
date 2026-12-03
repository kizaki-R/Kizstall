package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel

class ApkSignatureTest {

    private val cert = ByteArray(64) { (it * 7).toByte() }

    @Test
    fun `reads the certificate from a v2 signing block`() {
        val apk = FakeApk.build(schemeId = 0x7109871a, cert = cert)
        assertEquals(
            ApkSignature.sha256Hex(cert),
            ApkSignature.certSha256(MemoryChannel(apk), 0, apk.size.toLong()),
        )
    }

    @Test
    fun `reads the certificate from a v3 signing block`() {
        val apk = FakeApk.build(schemeId = 0xf05368c0.toInt(), cert = cert)
        assertEquals(
            ApkSignature.sha256Hex(cert),
            ApkSignature.certSha256(MemoryChannel(apk), 0, apk.size.toLong()),
        )
    }

    /** A container hands over the APK at an offset, not at zero. */
    @Test
    fun `reads an apk embedded at an offset`() {
        val apk = FakeApk.build(schemeId = 0x7109871a, cert = cert)
        val padded = ByteArray(500) { 0x5A } + apk + ByteArray(300) { 0x5A }
        assertEquals(
            ApkSignature.sha256Hex(cert),
            ApkSignature.certSha256(MemoryChannel(padded), 500, apk.size.toLong()),
        )
    }

    @Test
    fun `prefers v3 when both schemes are present`() {
        val v3Cert = ByteArray(48) { (it * 3).toByte() }
        val apk = FakeApk.build(
            schemeId = 0x7109871a, cert = cert,
            extraId = 0xf05368c0.toInt(), extraCert = v3Cert,
        )
        assertEquals(
            ApkSignature.sha256Hex(v3Cert),
            ApkSignature.certSha256(MemoryChannel(apk), 0, apk.size.toLong()),
        )
    }

    @Test
    fun `returns null when there is no signing block`() {
        val unsigned = FakeApk.buildWithoutSigningBlock()
        assertNull(ApkSignature.certSha256(MemoryChannel(unsigned), 0, unsigned.size.toLong()))
    }

    @Test
    fun `returns null for input that is not a zip`() {
        val junk = ByteArray(200) { 0x11 }
        assertNull(ApkSignature.certSha256(MemoryChannel(junk), 0, junk.size.toLong()))
    }

    /** Minimal APK tail: payload, signing block, central directory, EOCD. */
    private object FakeApk {

        fun build(schemeId: Int, cert: ByteArray, extraId: Int? = null, extraCert: ByteArray? = null): ByteArray {
            val payload = ByteArray(1000) { 0x41 }
            val pairs = ByteArrayOutputStream()
            pair(pairs, schemeId, schemeValue(cert))
            if (extraId != null && extraCert != null) pair(pairs, extraId, schemeValue(extraCert))
            val block = signingBlock(pairs.toByteArray())

            val cd = ByteArray(40) { 0x43 }
            val cdOffset = payload.size + block.size

            val out = ByteArrayOutputStream()
            out.write(payload)
            out.write(block)
            out.write(cd)
            out.write(eocd(cdOffset, cd.size))
            return out.toByteArray()
        }

        fun buildWithoutSigningBlock(): ByteArray {
            val payload = ByteArray(500) { 0x41 }
            val cd = ByteArray(40) { 0x43 }
            val out = ByteArrayOutputStream()
            out.write(payload)
            out.write(cd)
            out.write(eocd(payload.size, cd.size))
            return out.toByteArray()
        }

        private fun pair(out: ByteArrayOutputStream, id: Int, value: ByteArray) {
            out.write(le64((value.size + 4).toLong()))
            out.write(le32(id))
            out.write(value)
        }

        /** signers -> signer -> signedData -> (digests, certificates -> cert) */
        private fun schemeValue(cert: ByteArray): ByteArray {
            val certificates = prefixed(prefixed(cert))
            val signedData = prefixed(prefixed(ByteArray(8)) + certificates)
            val signer = prefixed(signedData)
            return prefixed(signer)
        }

        private fun prefixed(b: ByteArray) = le32(b.size) + b

        private fun signingBlock(pairs: ByteArray): ByteArray {
            // size field counts the pairs, the trailing size, and the magic
            val size = (pairs.size + 8 + 16).toLong()
            val out = ByteArrayOutputStream()
            out.write(le64(size))
            out.write(pairs)
            out.write(le64(size))
            out.write("APK Sig Block 42".toByteArray(Charsets.US_ASCII))
            return out.toByteArray()
        }

        private fun eocd(cdOffset: Int, cdSize: Int): ByteArray {
            val b = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(0x06054B50)
            b.putShort(0); b.putShort(0); b.putShort(1); b.putShort(1)
            b.putInt(cdSize)
            b.putInt(cdOffset)
            b.putShort(0)
            return b.array()
        }

        private fun le32(v: Int) =
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        private fun le64(v: Long) =
            ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()
    }

    private class MemoryChannel(private val data: ByteArray) : SeekableByteChannel {
        private var pos = 0L
        override fun read(dst: ByteBuffer): Int {
            if (pos >= data.size) return -1
            val n = minOf(dst.remaining().toLong(), data.size - pos).toInt()
            dst.put(data, pos.toInt(), n)
            pos += n
            return n
        }

        override fun position() = pos
        override fun position(newPosition: Long) = apply { pos = newPosition }
        override fun size() = data.size.toLong()
        override fun isOpen() = true
        override fun close() {}
        override fun write(src: ByteBuffer) = throw UnsupportedOperationException()
        override fun truncate(size: Long) = throw UnsupportedOperationException()
    }
}
