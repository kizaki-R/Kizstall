package com.kizakiworks.kizstall.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultInstallerTest {

    private val apk = "/data/app/~~abc==/com.kizakiworks.kizstall-xyz==/base.apk"

    @Test
    fun `the tool runs as the system uid from this apk`() {
        assertEquals(
            "su 1000 -c \"CLASSPATH='$apk' app_process /system/bin " +
                "com.kizakiworks.kizstall.root.DefaultInstallerTool on com.kizakiworks.kizstall " +
                "com.kizakiworks.kizstall.MainActivity 0\"",
            DefaultInstaller.command(apk, true, "com.kizakiworks.kizstall", 0),
        )
    }

    @Test
    fun `turning it off keeps the same user`() {
        val command = DefaultInstaller.command(apk, false, "com.kizakiworks.kizstall", 10)
        assertTrue(command.endsWith(" off com.kizakiworks.kizstall com.kizakiworks.kizstall.MainActivity 10\""))
    }
}
