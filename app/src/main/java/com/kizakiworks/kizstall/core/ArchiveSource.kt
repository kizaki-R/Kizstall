package com.kizakiworks.kizstall.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.StandardOpenOption

/**
 * Random-access view of the archive behind a content/file Uri.
 *
 * Prefers reading through a seekable file descriptor so entries can be
 * streamed straight into the install session with no extraction and no
 * temp copy. Falls back to a one-time copy into cache when the provider
 * only hands us a pipe.
 */
class ArchiveSource private constructor(
    val zip: ZipFile,
    val totalSize: Long,
    /** Random access over the same bytes, for readers that need to seek. */
    val channel: SeekableByteChannel?,
    private val closeables: List<Closeable>,
    private val cacheFile: File?,
) : Closeable {

    override fun close() {
        closeables.forEach { runCatching { it.close() } }
        cacheFile?.delete()
    }

    companion object {

        fun open(context: Context, uri: Uri): ArchiveSource {
            // 1st choice: seekable fd straight from the provider.
            val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            if (pfd != null && pfd.statSize >= 0) {
                val fis = FileInputStream(pfd.fileDescriptor)
                val zip = runCatching { ZipFile.builder().setSeekableByteChannel(fis.channel).get() }.getOrNull()
                if (zip != null) {
                    return ArchiveSource(
                        zip, pfd.statSize, fis.channel, listOf(zip, fis, pfd), null
                    )
                }
                runCatching { fis.close() }
                runCatching { pfd.close() }
            } else {
                runCatching { pfd?.close() }
            }

            // Fallback: pipe-backed provider (or a channel the zip reader rejected):
            // copy once into cache, then read random-access from there.
            val dir = File(context.cacheDir, "imports").apply { mkdirs() }
            val file = File(dir, "import_${System.currentTimeMillis()}.zip")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw InspectException(InspectException.Kind.CANT_OPEN)
                input.use { ins -> file.outputStream().use { ins.copyTo(it) } }
                val zip = ZipFile.builder().setFile(file).get()
                val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
                return ArchiveSource(zip, file.length(), channel, listOf(zip, channel), file)
            } catch (e: InspectException) {
                file.delete()
                throw e
            } catch (e: Exception) {
                file.delete()
                throw InspectException(InspectException.Kind.NOT_A_ZIP, e)
            }
        }

        fun displayName(context: Context, uri: Uri): String {
            var name: String? = null
            if (uri.scheme == "content") {
                runCatching {
                    context.contentResolver.query(
                        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (c.moveToFirst() && idx >= 0) name = c.getString(idx)
                    }
                }
            }
            return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "package"
        }
    }
}
