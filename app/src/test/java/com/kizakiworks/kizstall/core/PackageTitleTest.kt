package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageTitleTest {

    @Test
    fun `versions, hashes and extensions are dropped`() {
        assertEquals("Tos", PackageTitle.fromFile("tos_2026.611_27669_3f9e5a7c.apk"))
    }

    @Test
    fun `processor, density and site tags are dropped`() {
        assertEquals(
            "Vitamins Tracker",
            PackageTitle.fromFile("vitamins-tracker_v2.4.1_arm64-v8a_480dpi_apkmirror.com.apkm"),
        )
        assertEquals("Maps", PackageTitle.fromFile("Maps (1) [universal].XAPK"))
    }

    @Test
    fun `a package name file keeps its last part`() {
        assertEquals("Market", PackageTitle.fromFile("com.coolapk.market_15.2.0.apk"))
    }

    @Test
    fun `chinese names survive`() {
        assertEquals("神魔之塔", PackageTitle.fromFile("神魔之塔_27669.apk"))
    }

    @Test
    fun `nothing useful falls back to the package, then the file`() {
        assertEquals("Maps", PackageTitle.fromFile("1068892333.apk", "com.google.android.apps.maps"))
        assertEquals("1068892333", PackageTitle.fromFile("1068892333.apk"))
    }

    @Test
    fun `a long file name keeps both ends`() {
        val short = PackageTitle.shorten("a_very_long_download_name_with_version_1.2.3_universal.apk", 30)
        assertEquals(30, short.length)
        assertTrue(short.startsWith("a_very_long"))
        assertTrue(short.endsWith("ersal.apk"))
        assertEquals("short.apk", PackageTitle.shorten("short.apk"))
    }
}
