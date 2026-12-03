package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentInstallTest {

    @Test
    fun `makers are recognised whatever the capitals`() {
        assertEquals(Vendor.HONOR_HUAWEI, Vendor.of("HONOR"))
        assertEquals(Vendor.HONOR_HUAWEI, Vendor.of("HUAWEI"))
        assertEquals(Vendor.XIAOMI, Vendor.of("Xiaomi"))
        assertEquals(Vendor.OPPO, Vendor.of("OnePlus"))
        assertEquals(Vendor.OTHER, Vendor.of("samsung"))
        assertEquals(Vendor.OTHER, Vendor.of(""))
    }

    @Test
    fun `a rejected or unverified install was interrupted`() {
        assertTrue(SilentInstall.wasInterrupted("Failure [INSTALL_FAILED_ABORTED: User rejected permissions]", null))
        assertTrue(SilentInstall.wasInterrupted("Failure [INSTALL_FAILED_VERIFICATION_FAILURE: no]", null))
    }

    @Test
    fun `a long spell behind another screen counts, a blink does not`() {
        assertTrue(SilentInstall.wasInterrupted(null, 36_000))
        assertFalse(SilentInstall.wasInterrupted(null, 300))
        assertFalse(SilentInstall.wasInterrupted(null, null))
    }

    @Test
    fun `an ordinary failure is not blamed on a prompt`() {
        assertFalse(SilentInstall.wasInterrupted("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]", null))
    }
}
