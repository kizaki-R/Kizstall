package com.kizakiworks.kizstall.install

/**
 * A shell running as a UID that may install packages.
 *
 * Both privileged engines drive the platform through exactly the same
 * commands — `pm install-create`, `pm install-write`, `cat > .../file.obb`.
 * Only the UID behind them differs, so the command strings live in the
 * callers and the engines only supply the process.
 */
interface PrivilegedShell {

    /** Runs [command] through `sh`, with stdin left free for payload data. */
    fun exec(command: String): Process
}

/** Shell UID borrowed from Shizuku. newProcess() is @RestrictTo, hence reflection. */
object ShizukuShell : PrivilegedShell {

    override fun exec(command: String): Process {
        val method = rikka.shizuku.Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        )
        method.isAccessible = true
        return method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
    }
}

/**
 * Root UID from whichever manager is installed.
 *
 * `su -c` rather than feeding commands to an interactive `su` on stdin:
 * install-write streams an APK through stdin, so that channel has to stay
 * free for payload bytes.
 */
/**
 * Root, stepped down to the system UID, for the install session only. Android marks
 * sessions opened by root or shell as coming from a computer, and some vendors answer
 * that with their own scan-and-confirm screen; a system-UID session is not marked.
 */
object SystemShell : PrivilegedShell {

    override fun exec(command: String): Process = RootShell.exec(wrap(command))

    /** The command travels as one single-quoted argument to the inner `su`. */
    internal fun wrap(command: String): String = "su 1000 -c '" + command.replace("'", "'\\''") + "'"
}

object RootShell : PrivilegedShell {

    override fun exec(command: String): Process = ProcessBuilder(argv(command)).start()

    /** Split out so the shape of the invocation is checkable without a device. */
    internal fun argv(command: String): List<String> = listOf("su", "-c", command)

    /**
     * True when `id` reports UID 0.
     *
     * Exit codes lie here: a denied `su` on some managers still exits 0
     * after printing a refusal, so the identity it actually handed us is
     * the only trustworthy signal.
     */
    internal fun isRootUid(output: String): Boolean =
        Regex("(^|\\s)uid=0(\\D|$)").containsMatchIn(output.trim())
}
