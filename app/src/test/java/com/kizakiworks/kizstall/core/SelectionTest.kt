package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTest {

    private val visible = setOf("a", "b", "me")

    @Test
    fun `select all adds what is on screen except the app itself`() {
        assertEquals(setOf("hidden", "a", "b"), Selection.all(setOf("hidden"), visible, "me"))
    }

    @Test
    fun `select all keeps the app itself if it was picked by hand`() {
        assertEquals(setOf("a", "b", "me"), Selection.all(setOf("me"), visible, "me"))
    }

    @Test
    fun `invert flips what is on screen and leaves hidden rows alone`() {
        assertEquals(setOf("hidden", "b"), Selection.invert(setOf("hidden", "a"), visible, "me"))
    }

    @Test
    fun `invert can drop the app itself but never picks it up`() {
        assertEquals(setOf("a", "b"), Selection.invert(setOf("me"), visible, "me"))
    }
}
