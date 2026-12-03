package com.kizakiworks.kizstall.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentTest {

    @Test
    fun `unknown or missing name falls back to the default colour`() {
        assertEquals(Accent.TEAL, Accent.fromName(null))
        assertEquals(Accent.TEAL, Accent.fromName("MAGENTA"))
        assertEquals(Accent.CORAL, Accent.fromName("CORAL"))
    }

    @Test
    fun `switching enables the target before disabling anything`() {
        val plan = LauncherIcon.changes(setOf(Accent.TEAL), Accent.VIOLET)
        assertEquals(listOf(Accent.VIOLET to true, Accent.TEAL to false), plan)
    }

    @Test
    fun `re-applying the current colour changes nothing`() {
        assertTrue(LauncherIcon.changes(setOf(Accent.COBALT), Accent.COBALT).isEmpty())
    }

    @Test
    fun `a stray second alias is cleaned up`() {
        val plan = LauncherIcon.changes(setOf(Accent.TEAL, Accent.CORAL), Accent.TEAL)
        assertEquals(listOf(Accent.CORAL to false), plan)
    }

    @Test
    fun `every accent has a launcher alias in the manifest and only the default ships enabled`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        Accent.values().forEach { accent ->
            val name = accent.launcherAlias.substringAfterLast('.')
            val block = Regex("""<activity-alias[^>]*android:name="\.$name"[^>]*>""")
                .find(manifest)?.value
            assertTrue("missing alias $name", block != null)
            val shipsEnabled = !block!!.contains("""android:enabled="false"""")
            assertEquals("$name enabled-by-default", accent == Accent.DEFAULT, shipsEnabled)
        }
    }
}
