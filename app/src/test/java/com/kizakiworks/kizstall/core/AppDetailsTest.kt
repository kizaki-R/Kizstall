package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppDetailsTest {

    @Test
    fun `native libraries name their processor`() {
        assertEquals("arm64-v8a", AppDetails.abiOf("lib/arm64-v8a/libfoo.so"))
        assertEquals("x86_64", AppDetails.abiOf("lib/x86_64/libfoo.so"))
    }

    @Test
    fun `other entries name nothing`() {
        assertNull(AppDetails.abiOf("assets/lib/arm64-v8a/libfoo.so"))
        assertNull(AppDetails.abiOf("lib/readme.txt"))
        assertNull(AppDetails.abiOf("lib/libfoo.so"))
        assertNull(AppDetails.abiOf("classes.dex"))
    }
}
