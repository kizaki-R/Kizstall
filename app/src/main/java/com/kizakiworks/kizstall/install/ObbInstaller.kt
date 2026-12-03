package com.kizakiworks.kizstall.install

import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** One expansion file to place, taken from inside the container. */
class ObbFile(val entryName: String, val targetPackage: String, val fileName: String, val size: Long)

sealed interface ObbResult {
    data class Placed(val count: Int, val via: String) : ObbResult
    /** Nothing this app can do on its own; the message says what would help. */
    data class Unavailable(val reason: Reason) : ObbResult

    enum class Reason { NEEDS_PRIVILEGE, NO_ACCESS }
}

/**
 * Places `.obb` expansion files next to a freshly installed game.
 *
 * Android 11 walled off other apps' `Android/obb`, and Android 13 closed the
 * SAF picker loophole as well, so on a modern device shell access is the only
 * route left. Direct I/O is still tried first because it is free and works on
 * Android 10 and below.
 */
object ObbInstaller {

    private const val OBB_ROOT = "Android/obb"

    // Both values end up inside a shell command, so they are validated
    // rather than escaped. Requiring a leading letter/digit is what rules
    // out "." and "..", which are otherwise all-legal characters and would
    // let a crafted archive walk out of the OBB directory.
    private val SAFE_PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*$")
    private val SAFE_FILE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*\\.obb$", RegexOption.IGNORE_CASE)

    /** Reads `Android/obb/<pkg>/<file>.obb` paths out of the container listing. */
    fun collect(entryNames: List<String>, sizeOf: (String) -> Long, fallbackPackage: String?): List<ObbFile> =
        entryNames.mapNotNull { entry ->
            // Zips written on Windows sometimes carry backslash separators;
            // parse a normalised copy but keep the original for entry lookup.
            val path = entry.replace('\\', '/')
            val name = path.substringAfterLast('/')
            if (!name.lowercase().endsWith(".obb")) return@mapNotNull null

            // The path the archive author chose is more trustworthy than the
            // installed package name: a bundle can carry OBBs for a companion.
            val fromPath = path.substringAfter("$OBB_ROOT/", "").substringBefore('/')
            val pkg = fromPath.ifEmpty { fallbackPackage ?: return@mapNotNull null }
            if (!SAFE_PACKAGE.matches(pkg) || !SAFE_FILE.matches(name)) return@mapNotNull null

            ObbFile(entry, pkg, name, sizeOf(entry))
        }

    suspend fun place(
        files: List<ObbFile>,
        engine: InstallEngine,
        open: (ObbFile) -> InputStream,
        onProgress: (Float) -> Unit,
    ): ObbResult = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext ObbResult.Placed(0, "none")

        val total = files.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
        var written = 0L
        val track: (Int) -> Unit = { n ->
            written += n
            onProgress((written.toFloat() / total).coerceIn(0f, 1f))
        }

        if (canWriteDirectly(files)) {
            val ok = files.all { file -> writeDirect(file, open(file), track) }
            return@withContext if (ok) ObbResult.Placed(files.size, "direct")
            else ObbResult.Unavailable(ObbResult.Reason.NO_ACCESS)
        }

        val shell = engine.shell
        if (shell != null) {
            val ok = files.all { file -> writeViaShell(shell, file, open(file), track) }
            return@withContext if (ok) ObbResult.Placed(files.size, engine.name.lowercase())
            else ObbResult.Unavailable(ObbResult.Reason.NO_ACCESS)
        }

        ObbResult.Unavailable(ObbResult.Reason.NEEDS_PRIVILEGE)
    }

    private fun targetDir(pkg: String): File =
        File(Environment.getExternalStorageDirectory(), "$OBB_ROOT/$pkg")

    /**
     * Probe rather than assume: the API level rule has exceptions in both
     * directions across OEM builds, and a real write test costs nothing.
     */
    private fun canWriteDirectly(files: List<ObbFile>): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 30) return false
        files.map { it.targetPackage }.distinct().all { pkg ->
            val dir = targetDir(pkg)
            if (!dir.exists() && !dir.mkdirs()) return@all false
            val probe = File(dir, ".kizstall_probe")
            probe.writeText("")
            probe.delete()
            true
        }
    }.getOrDefault(false)

    /** A short file is a broken game, so the size on disk has the last word. */
    internal fun complete(expected: Long, actual: Long?): Boolean = expected <= 0 || actual == expected

    private fun writeDirect(file: ObbFile, input: InputStream, track: (Int) -> Unit): Boolean {
        val dir = targetDir(file.targetPackage).apply { mkdirs() }
        val target = File(dir, file.fileName)
        target.outputStream().use { out ->
            input.use { it.copyInto(out, track) }
        }
        return complete(file.size, target.length())
    }

    /**
     * Both privileged engines write through the same `/storage/emulated/0`
     * path. Root could reach the same bytes faster at `/data/media/0`, but
     * that is the raw volume underneath the FUSE layer: files landing there
     * keep root's ownership and SELinux label, and the game that has to read
     * them back afterwards does not. Going through FUSE lets the platform
     * stamp both correctly, for either UID.
     */
    private fun writeViaShell(
        shell: PrivilegedShell,
        file: ObbFile,
        input: InputStream,
        track: (Int) -> Unit,
    ): Boolean =
        runCatching {
            val dir = targetDir(file.targetPackage).absolutePath
            val path = "$dir/${file.fileName}"
            shell.exec("mkdir -p '$dir'").waitFor()

            // The directory needs loosening too, not just the file. A
            // directory created by a privileged shell belongs to that shell
            // and to ext_obb_rw, and the app the OBB is for holds neither —
            // measured on a device, an app's supplementary groups are its own
            // ext-data gid and nothing more. "Other" is the only bit it has,
            // and the default 751 grants execute without read: the file then
            // opens by full path while getObbDir().listFiles() comes back
            // empty, which is exactly how a game that enumerates its
            // expansion files fails.
            shell.exec("chmod 755 '$dir'").waitFor()

            val process = shell.exec("cat > '$path'")
            process.outputStream.use { out -> input.use { it.copyInto(out, track) } }
            if (process.waitFor() != 0) return false

            // Written as shell; loosen the mode so the game can read it back.
            shell.exec("chmod 644 '$path'").waitFor()

            val stat = shell.exec("stat -c %s '$path'")
            val written = stat.inputStream.bufferedReader().use { it.readText() }.trim().toLongOrNull()
            stat.waitFor()
            complete(file.size, written)
        }.getOrDefault(false)

    private fun InputStream.copyInto(out: java.io.OutputStream, track: (Int) -> Unit) {
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            track(n)
        }
        out.flush()
    }
}
