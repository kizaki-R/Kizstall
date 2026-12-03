package com.kizakiworks.kizstall.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObbInstallerTest {

    private fun collect(vararg entries: String, fallback: String? = "com.fallback.app") =
        ObbInstaller.collect(entries.toList(), sizeOf = { 100L }, fallbackPackage = fallback)

    @Test
    fun `takes the package from the archive path`() {
        val files = collect("Android/obb/com.game.studio/main.7.com.game.studio.obb")
        assertEquals(1, files.size)
        assertEquals("com.game.studio", files[0].targetPackage)
        assertEquals("main.7.com.game.studio.obb", files[0].fileName)
    }

    @Test
    fun `falls back to the installed package when the path has no obb folder`() {
        val files = collect("data.obb")
        assertEquals(1, files.size)
        assertEquals("com.fallback.app", files[0].targetPackage)
    }

    @Test
    fun `ignores entries that are not expansion files`() {
        assertTrue(collect("base.apk", "meta.sai_v2.json", "icon.png").isEmpty())
    }

    @Test
    fun `drops an entry when no package can be determined`() {
        assertTrue(collect("data.obb", fallback = null).isEmpty())
    }

    /**
     * Names reach a shell command, so anything outside the safe set has to be
     * refused rather than escaped — a quote or a `..` in a crafted archive
     * would otherwise write wherever the author chose.
     */
    @Test
    fun `refuses names that could escape the shell command`() {
        assertTrue(collect("Android/obb/com.a'b/main.obb").isEmpty())
        assertTrue(collect("Android/obb/../../etc/main.obb").isEmpty())
        assertTrue(collect("Android/obb/com.ok/ma in;rm -rf.obb").isEmpty())
        assertTrue(collect("Android/obb/com.ok/\$(whoami).obb").isEmpty())
    }

    @Test
    fun `reads paths written with windows separators`() {
        val files = collect("Android\\obb\\com.game\\main.1.com.game.obb")
        assertEquals(1, files.size)
        assertEquals("com.game", files[0].targetPackage)
        assertEquals("main.1.com.game.obb", files[0].fileName)
    }

    @Test
    fun `keeps several expansion files for the same package`() {
        val files = collect(
            "Android/obb/com.game/main.1.com.game.obb",
            "Android/obb/com.game/patch.1.com.game.obb",
        )
        assertEquals(2, files.size)
        assertTrue(files.all { it.targetPackage == "com.game" })
    }

    @Test
    fun `a short copy does not count as placed`() {
        assertTrue(ObbInstaller.complete(expected = 100, actual = 100))
        assertTrue(!ObbInstaller.complete(expected = 100, actual = 67))
        assertTrue(!ObbInstaller.complete(expected = 100, actual = null))
        // A container that does not record sizes leaves nothing to compare with.
        assertTrue(ObbInstaller.complete(expected = -1, actual = 5))
    }
}
