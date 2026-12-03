package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AxmlParserTest {

    @Test
    fun `reads package, version and sdk from a manifest`() {
        val axml = Axml.build(
            Axml.Element(
                "manifest",
                listOf(
                    Axml.Attr("package", Axml.Value.Str("com.example.app")),
                    Axml.Attr("versionCode", Axml.Value.Int(4213)),
                    Axml.Attr("versionName", Axml.Value.Str("2.5.1")),
                ),
            ),
            Axml.Element(
                "uses-sdk",
                listOf(
                    Axml.Attr("minSdkVersion", Axml.Value.Int(26)),
                    Axml.Attr("targetSdkVersion", Axml.Value.Int(36)),
                ),
            ),
        )

        val info = AxmlParser.parse(axml)!!
        assertEquals("com.example.app", info.packageName)
        assertEquals(4213L, info.versionCode)
        assertEquals("2.5.1", info.versionName)
        assertEquals(26, info.minSdk)
        assertEquals(36, info.targetSdk)
    }

    @Test
    fun `reads the split name of a config apk`() {
        val axml = Axml.build(
            Axml.Element(
                "manifest",
                listOf(
                    Axml.Attr("package", Axml.Value.Str("com.example.app")),
                    Axml.Attr("split", Axml.Value.Str("config.arm64_v8a")),
                ),
            )
        )
        assertEquals("config.arm64_v8a", AxmlParser.parse(axml)!!.splitName)
    }

    @Test
    fun `collects permissions and features`() {
        val axml = Axml.build(
            Axml.Element("manifest", listOf(Axml.Attr("package", Axml.Value.Str("com.example.app")))),
            Axml.Element(
                "uses-permission",
                listOf(Axml.Attr("name", Axml.Value.Str("android.permission.CAMERA"))),
            ),
            Axml.Element(
                "uses-permission",
                listOf(Axml.Attr("name", Axml.Value.Str("android.permission.INTERNET"))),
            ),
            Axml.Element(
                "uses-feature",
                listOf(Axml.Attr("name", Axml.Value.Str("android.hardware.camera"))),
            ),
        )

        val info = AxmlParser.parse(axml)!!
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.INTERNET"),
            info.permissions,
        )
        assertEquals(listOf("android.hardware.camera"), info.features)
    }

    @Test
    fun `rejects input that is not binary xml`() {
        assertNull(AxmlParser.parse("<manifest package=\"x\" />".toByteArray()))
        assertNull(AxmlParser.parse(ByteArray(0)))
        assertNull(AxmlParser.parse(byteArrayOf(1, 2, 3)))
    }

    /** Minimal writer for Android binary XML, used to exercise the reader. */
    private object Axml {

        sealed interface Value {
            data class Str(val text: String) : Value
            data class Int(val number: kotlin.Int) : Value
        }

        data class Attr(val name: String, val value: Value)
        data class Element(val tag: String, val attrs: List<Attr>)

        fun build(vararg elements: Element): ByteArray {
            val pool = mutableListOf<String>()
            fun intern(s: String): Int {
                val at = pool.indexOf(s)
                if (at >= 0) return at
                pool += s
                return pool.size - 1
            }
            elements.forEach { e ->
                intern(e.tag)
                e.attrs.forEach { a ->
                    intern(a.name)
                    (a.value as? Value.Str)?.let { intern(it.text) }
                }
            }

            val body = ByteArrayOutputStream()
            elements.forEach { body.write(element(it, ::intern)) }
            val poolChunk = stringPool(pool)

            val out = ByteArrayOutputStream()
            out.write(le16(0x0003))
            out.write(le16(8))
            out.write(le32(8 + poolChunk.size + body.size()))
            out.write(poolChunk)
            out.write(body.toByteArray())
            return out.toByteArray()
        }

        private fun element(e: Element, intern: (String) -> Int): ByteArray {
            val size = 16 + 20 + 20 * e.attrs.size
            val out = ByteArrayOutputStream()
            out.write(le16(0x0102))
            out.write(le16(16))
            out.write(le32(size))
            out.write(le32(1))   // line number
            out.write(le32(-1))  // comment
            out.write(le32(-1))  // namespace
            out.write(le32(intern(e.tag)))
            out.write(le16(20))  // attributeStart
            out.write(le16(20))  // attributeSize
            out.write(le16(e.attrs.size))
            out.write(le16(0))   // idIndex
            out.write(le16(0))   // classIndex
            out.write(le16(0))   // styleIndex
            e.attrs.forEach { a ->
                out.write(le32(-1))
                out.write(le32(intern(a.name)))
                when (val v = a.value) {
                    is Value.Str -> {
                        out.write(le32(intern(v.text)))
                        out.write(le16(8))
                        out.write(byteArrayOf(0, 0x03))
                        out.write(le32(intern(v.text)))
                    }
                    is Value.Int -> {
                        out.write(le32(-1))
                        out.write(le16(8))
                        out.write(byteArrayOf(0, 0x10))
                        out.write(le32(v.number))
                    }
                }
            }
            return out.toByteArray()
        }

        private fun stringPool(strings: List<String>): ByteArray {
            val data = ByteArrayOutputStream()
            val offsets = mutableListOf<Int>()
            strings.forEach { s ->
                offsets += data.size()
                data.write(le16(s.length))
                data.write(s.toByteArray(Charsets.UTF_16LE))
                data.write(le16(0))
            }
            while (data.size() % 4 != 0) data.write(0)

            val headerSize = 28
            val stringsStart = headerSize + 4 * strings.size
            val out = ByteArrayOutputStream()
            out.write(le16(0x0001))
            out.write(le16(headerSize))
            out.write(le32(stringsStart + data.size()))
            out.write(le32(strings.size))
            out.write(le32(0))            // style count
            out.write(le32(0))            // flags: UTF-16
            out.write(le32(stringsStart))
            out.write(le32(0))            // styles start
            offsets.forEach { out.write(le32(it)) }
            out.write(data.toByteArray())
            return out.toByteArray()
        }

        private fun le16(v: Int) =
            ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

        private fun le32(v: Int) =
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    }
}
