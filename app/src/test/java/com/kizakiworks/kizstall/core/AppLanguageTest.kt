package com.kizakiworks.kizstall.core

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {

    private fun match(tag: String) = AppLanguage.matching(Locale.forLanguageTag(tag))

    @Test
    fun `traditional chinese is recognised by script or region`() {
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, match("zh-TW"))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, match("zh-Hant-TW"))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, match("zh-HK"))
    }

    @Test
    fun `simplified chinese selects neither choice`() {
        assertNull(match("zh-CN"))
        assertNull(match("zh-Hans-HK"))
    }

    @Test
    fun `other languages show the english fallback`() {
        assertEquals(AppLanguage.ENGLISH, match("en-US"))
        assertEquals(AppLanguage.ENGLISH, match("ja-JP"))
    }
}
