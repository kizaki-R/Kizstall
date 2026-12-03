package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveFormatDetectorTest {

    @Test
    fun `a root AndroidManifest means the file is itself an apk`() {
        val detection = ArchiveFormatDetector.detect(
            listOf("AndroidManifest.xml", "classes.dex", "resources.arsc", "lib/arm64-v8a/libfoo.so")
        )
        assertEquals(Detection.BareApk, detection)
    }

    @Test
    fun `a bundle config means an aab, even though it looks installable`() {
        val detection = ArchiveFormatDetector.detect(
            listOf("BundleConfig.pb", "base/manifest/AndroidManifest.xml", "base/dex/classes.dex")
        )
        assertEquals(Detection.AppBundle, detection)
    }

    @Test
    fun `container metadata picks the format`() {
        assertEquals(
            Detection.Container(ArchiveFormat.XAPK),
            ArchiveFormatDetector.detect(listOf("manifest.json", "base.apk")),
        )
        assertEquals(
            Detection.Container(ArchiveFormat.APKM),
            ArchiveFormatDetector.detect(listOf("info.json", "base.apk")),
        )
        assertEquals(
            Detection.Container(ArchiveFormat.APKS),
            ArchiveFormatDetector.detect(listOf("meta.sai_v2.json", "base.apk")),
        )
        assertEquals(
            Detection.Container(ArchiveFormat.APKS),
            ArchiveFormatDetector.detect(listOf("toc.pb", "base.apk")),
        )
    }

    @Test
    fun `a plain zip of splits is still installable`() {
        assertEquals(
            Detection.Container(ArchiveFormat.ZIP),
            ArchiveFormatDetector.detect(
                listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.zh.apk")
            ),
        )
    }

    @Test
    fun `a readable zip with nothing installable is reported as such`() {
        assertEquals(
            Detection.NoApk,
            ArchiveFormatDetector.detect(listOf("readme.txt", "notes/todo.md", "cover.png")),
        )
    }

    /** The whole premise: the extension is never consulted. */
    @Test
    fun `format comes from content even when the extension lies`() {
        val xapkContents = listOf("manifest.json", "base.apk")
        assertEquals(
            Detection.Container(ArchiveFormat.XAPK),
            ArchiveFormatDetector.detect(xapkContents),
        )
        // Same listing; the caller's file could have been named anything.
        assertEquals(
            ArchiveFormatDetector.detect(xapkContents),
            ArchiveFormatDetector.detect(xapkContents.reversed()),
        )
    }

    @Test
    fun `apk detection ignores directories and casing`() {
        assertTrue(ArchiveFormatDetector.isApk("base.apk"))
        assertTrue(ArchiveFormatDetector.isApk("apks/split_config.ar.APK"))
        assertTrue(ArchiveFormatDetector.isApk("dir\\windows\\style.apk"))
        assertFalse(ArchiveFormatDetector.isApk("readme.txt"))
        assertFalse(ArchiveFormatDetector.isApk("apk"))
        assertFalse(ArchiveFormatDetector.isApk("notes.apk.txt"))
    }

    @Test
    fun `metadata without any apk is still nothing to install`() {
        assertEquals(
            Detection.NoApk,
            ArchiveFormatDetector.detect(listOf("manifest.json", "icon.png")),
        )
    }
}
