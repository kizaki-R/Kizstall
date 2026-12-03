package com.kizakiworks.kizstall.install

import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Silent-install engine driven by a [PrivilegedShell].
 *
 * Runs the same three-step `pm install-create / install-write / install-commit`
 * flow the platform uses, so no system confirmation dialog appears. Shizuku and
 * root differ only in the UID behind the shell, so both engines share this
 * flow rather than keeping two copies of it in step.
 */
object ShellInstaller {

    class Result(val status: Int, val packageName: String?, val message: String?)

    private val SESSION_ID = Regex("\\[(\\d+)]")
    private val NAME_SANITIZER = Regex("[^A-Za-z0-9._-]")

    suspend fun install(
        shell: PrivilegedShell,
        payloads: List<Payload>,
        options: InstallOptions,
        onProgress: (Float) -> Unit,
    ): Result {
        return withContext(Dispatchers.IO) {
            val created = exec(shell, "pm install-create ${options.toPmArguments(Build.VERSION.SDK_INT)}")
            val sessionId = SESSION_ID.find(created.output)?.groupValues?.get(1)?.toIntOrNull()
                ?: throw IllegalStateException(
                    "install-create failed: ${(created.output + created.error).trim()}"
                )

            try {
                val total = payloads.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
                var written = 0L
                payloads.forEachIndexed { index, payload ->
                    val name = "${index}_" + NAME_SANITIZER.replace(payload.name, "_")
                    val process = shell.exec("pm install-write -S ${payload.size} $sessionId $name -")
                    payload.open().use { input ->
                        process.outputStream.use { out ->
                            val buf = ByteArray(1 shl 18)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                    val err = process.errorStream.bufferedReader().use { it.readText() }
                    if (process.waitFor() != 0) {
                        throw IllegalStateException("install-write failed: ${err.trim()}")
                    }
                }

                val committed = exec(shell, "pm install-commit $sessionId")
                val text = (committed.output + committed.error).trim()
                if (committed.exitCode == 0 && text.contains("Success")) {
                    Result(PackageInstaller.STATUS_SUCCESS, null, null)
                } else {
                    Result(PackageInstaller.STATUS_FAILURE, null, text)
                }
            } catch (t: Throwable) {
                runCatching { exec(shell, "pm install-abandon $sessionId") }
                throw t
            }
        }
    }

    private class Shell(val exitCode: Int, val output: String, val error: String)

    private fun exec(shell: PrivilegedShell, command: String): Shell {
        val process = shell.exec(command)
        val out = process.inputStream.bufferedReader().use { it.readText() }
        val err = process.errorStream.bufferedReader().use { it.readText() }
        return Shell(process.waitFor(), out, err)
    }
}
