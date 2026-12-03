package com.kizakiworks.kizstall.install

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemShellTest {

    @Test
    fun `the command is handed to a system uid shell as one argument`() {
        assertEquals("su 1000 -c 'pm install-commit 7'", SystemShell.wrap("pm install-commit 7"))
    }

    @Test
    fun `quotes inside the command stay inside the argument`() {
        assertEquals("""su 1000 -c 'echo '\''a b'\'''""", SystemShell.wrap("echo 'a b'"))
    }
}
