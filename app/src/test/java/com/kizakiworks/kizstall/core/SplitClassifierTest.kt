package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitClassifierTest {

    @Test
    fun `recognises play and SAI naming`() {
        assertEquals("base", SplitClassifier.splitIdOf("base.apk", null))
        assertEquals("config.arm64_v8a", SplitClassifier.splitIdOf("split_config.arm64_v8a.apk", null))
        assertEquals("config.xxhdpi", SplitClassifier.splitIdOf("config.xxhdpi.apk", null))
        assertEquals("config.zh", SplitClassifier.splitIdOf("split_config.zh.apk", null))
    }

    @Test
    fun `recognises bundletool naming`() {
        assertEquals("base", SplitClassifier.splitIdOf("base-master.apk", null))
        assertEquals("config.arm64_v8a", SplitClassifier.splitIdOf("base-arm64_v8a.apk", null))
        assertEquals("config.xxhdpi", SplitClassifier.splitIdOf("base-xxhdpi.apk", null))
        assertEquals("dynamic.config.zh", SplitClassifier.splitIdOf("dynamic-zh.apk", null))
    }

    @Test
    fun `treats an apk named after the package as the base`() {
        assertEquals("base", SplitClassifier.splitIdOf("com.example.app.apk", "com.example.app"))
    }

    @Test
    fun `ignores directory prefixes`() {
        assertEquals("config.arm64_v8a", SplitClassifier.splitIdOf("apks/split_config.arm64_v8a.apk", null))
    }

    @Test
    fun `classifies split ids into groups`() {
        assertEquals(SplitCategory.BASE, SplitClassifier.classify("base").first)
        assertEquals(SplitCategory.ABI, SplitClassifier.classify("config.arm64_v8a").first)
        assertEquals(SplitCategory.DENSITY, SplitClassifier.classify("config.xxhdpi").first)
        assertEquals(SplitCategory.LANGUAGE, SplitClassifier.classify("config.zh").first)
        assertEquals(SplitCategory.FEATURE, SplitClassifier.classify("dynamic_feature").first)
    }

    @Test
    fun `carries the config value through classification`() {
        assertEquals("arm64_v8a", SplitClassifier.classify("config.arm64_v8a").second)
        assertEquals("zh", SplitClassifier.classify("config.zh").second)
    }
}
