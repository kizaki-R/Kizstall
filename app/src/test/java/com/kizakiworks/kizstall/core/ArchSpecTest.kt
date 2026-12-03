package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchSpecTest {

    private val arm64Only = listOf("arm64-v8a")

    @Test
    fun `split names become Android ABI names`() {
        assertEquals("arm64-v8a", ArchSpec.abiName("arm64_v8a"))
        assertEquals("armeabi-v7a", ArchSpec.abiName("armeabi_v7a"))
        assertEquals("x86_64", ArchSpec.abiName("x86_64"))
    }

    @Test
    fun `a universal package runs the device's preferred build`() {
        val spec = ArchSpec(listOf("armeabi-v7a", "arm64-v8a"))
        assertEquals("arm64-v8a", spec.runningAbi(listOf("arm64-v8a", "armeabi-v7a")))
        assertFalse(spec.unsupported(arm64Only))
    }

    @Test
    fun `a 32-bit only package is unsupported on a 64-bit only device`() {
        val spec = ArchSpec(listOf("armeabi-v7a"))
        assertNull(spec.runningAbi(arm64Only))
        assertTrue(spec.unsupported(arm64Only))
    }

    @Test
    fun `no native code is never unsupported`() {
        assertFalse(ArchSpec(emptyList()).unsupported(arm64Only))
    }

    @Test
    fun `bit width follows the ABI`() {
        assertTrue(ArchSpec.is64Bit("arm64-v8a"))
        assertTrue(ArchSpec.is64Bit("x86_64"))
        assertFalse(ArchSpec.is64Bit("armeabi-v7a"))
        assertFalse(ArchSpec.is64Bit("x86"))
    }
}
