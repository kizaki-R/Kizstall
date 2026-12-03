package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LabelTest {

    @Test
    fun `html entities in store metadata are decoded`() {
        assertEquals(
            "iHerb: Vitamins & Supplements",
            ArchiveInspector.cleanLabel("iHerb: Vitamins &amp; Supplements"),
        )
        assertEquals("Tom's \"App\" <beta>", ArchiveInspector.cleanLabel("Tom&#39;s &quot;App&quot; &lt;beta&gt;"))
    }

    @Test
    fun `plain names pass through untouched`() {
        assertEquals("Google 地圖", ArchiveInspector.cleanLabel("Google 地圖"))
    }
}
