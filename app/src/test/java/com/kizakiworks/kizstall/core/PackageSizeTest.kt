package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageSizeTest {

    private fun split(name: String, size: Long, required: Boolean = false) = SplitItem(
        entryName = name, displayName = name, size = size,
        category = SplitCategory.BASE, required = required,
    )

    @Test
    fun `required splits count whether ticked or not, the rest only when ticked`() {
        val splits = listOf(split("base", 100, required = true), split("arm64", 20), split("x86", 7))

        assertEquals(120L, PackageSize.apkBytes(splits, setOf("arm64")))
        assertEquals(100L, PackageSize.apkBytes(splits, emptySet()))
    }

    @Test
    fun `an unknown size adds nothing`() {
        assertEquals(5L, PackageSize.apkBytes(listOf(split("a", -1, true), split("b", 5, true)), emptySet()))
    }
}
