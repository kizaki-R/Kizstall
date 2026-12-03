package com.kizakiworks.kizstall.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RootTest {

    /**
     * The identity `su` hands back is the only trustworthy signal. A manager
     * that refuses can still exit 0, and one that grants can print banners
     * around the answer.
     */
    @Test
    fun `reads root from the identity su reports`() {
        assertTrue(RootShell.isRootUid("uid=0(root) gid=0(root) groups=0(root) context=u:r:magisk:s0"))
        assertTrue(RootShell.isRootUid("uid=0"))
        assertTrue(RootShell.isRootUid("  uid=0(root) gid=0(root)\n"))
    }

    @Test
    fun `does not mistake another uid for root`() {
        assertFalse(RootShell.isRootUid("uid=2000(shell) gid=2000(shell)"))
        assertFalse(RootShell.isRootUid("uid=10245(u0_a245) gid=10245(u0_a245)"))
        // The one that would bite: a uid starting with the digit 0.
        assertFalse(RootShell.isRootUid("uid=01234(odd) gid=0(root)"))
        assertFalse(RootShell.isRootUid(""))
        assertFalse(RootShell.isRootUid("su: permission denied"))
    }

    /**
     * install-write streams an APK through stdin, so the command has to be an
     * argument to su rather than something fed to an interactive shell.
     */
    @Test
    fun `passes the command as an argument so stdin stays free`() {
        assertEquals(listOf("su", "-c", "pm install-commit 42"), RootShell.argv("pm install-commit 42"))
    }

    @Test
    fun `reports the manager as the difference between unrooted and ungranted`() {
        assertEquals(RootState.READY, Root.resolve(granted = true, managerInstalled = true))
        assertEquals(RootState.READY, Root.resolve(granted = true, managerInstalled = false))
        assertEquals(RootState.NOT_AUTHORIZED, Root.resolve(granted = false, managerInstalled = true))
        assertEquals(RootState.NOT_AVAILABLE, Root.resolve(granted = false, managerInstalled = false))
    }

    @Test
    fun `recognises a manager that is not on the list`() {
        // Made-up names in the shapes the family uses, plus a label that gives it away.
        assertTrue(Root.looksLikeRootManager("com.example.newksu.manager", "Manager"))
        assertTrue(Root.looksLikeRootManager("org.kernelsu.next2", null))
        assertTrue(Root.looksLikeRootManager("io.github.sukisu.future", "SukiSU Future"))
        assertTrue(Root.looksLikeRootManager("com.random.abcdef", "APatch 2"))
        assertTrue(Root.looksLikeRootManager("com.topjohnwu.magisk", "Magisk"))
    }

    @Test
    fun `does not take ordinary apps for a manager`() {
        assertFalse(Root.looksLikeRootManager("com.android.chrome", "Chrome"))
        assertFalse(Root.looksLikeRootManager("com.discord", "Discord"))
        assertFalse(Root.looksLikeRootManager("com.kizakiworks.kizstall", "Kizstall"))
        assertFalse(Root.looksLikeRootManager("com.oplus.appdetail", null))
    }

    @Test
    fun `only the privileged engines carry a shell`() {
        assertNull(InstallEngine.ROOTLESS.shell)
        assertSame(ShizukuShell, InstallEngine.SHIZUKU.shell)
        assertSame(RootShell, InstallEngine.ROOT.shell)

        assertFalse(InstallEngine.ROOTLESS.isSilent)
        assertTrue(InstallEngine.SHIZUKU.isSilent)
        assertTrue(InstallEngine.ROOT.isSilent)
    }
}
