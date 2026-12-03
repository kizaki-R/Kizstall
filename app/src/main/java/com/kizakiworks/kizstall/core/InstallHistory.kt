package com.kizakiworks.kizstall.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class InstallRecord(
    val timestamp: Long,
    val label: String,
    val packageName: String?,
    val versionName: String?,
    val format: String?,
    val splitCount: Int,
    val success: Boolean,
    val message: String?,
)

/**
 * Append-only log of what was installed, kept as a single JSON file.
 *
 * A database would be more machinery than this earns: the log is capped,
 * read whole, and never queried by anything but the history screen.
 */
class InstallHistory(context: Context) {

    private val file = File(context.filesDir, "history.json")

    fun record(entry: InstallRecord) {
        val entries = (all() + entry).takeLast(MAX_ENTRIES)
        val array = JSONArray()
        entries.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("t", r.timestamp)
                    put("label", r.label)
                    put("pkg", r.packageName ?: JSONObject.NULL)
                    put("version", r.versionName ?: JSONObject.NULL)
                    put("format", r.format ?: JSONObject.NULL)
                    put("splits", r.splitCount)
                    put("ok", r.success)
                    put("msg", r.message ?: JSONObject.NULL)
                }
            )
        }
        runCatching { file.writeText(array.toString()) }
    }

    /** Newest first. */
    fun all(): List<InstallRecord> = runCatching {
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            InstallRecord(
                timestamp = o.optLong("t"),
                label = o.optString("label"),
                packageName = o.optStringOrNull("pkg"),
                versionName = o.optStringOrNull("version"),
                format = o.optStringOrNull("format"),
                splitCount = o.optInt("splits"),
                success = o.optBoolean("ok"),
                message = o.optStringOrNull("msg"),
            )
        }
    }.getOrDefault(emptyList())

    fun sortedNewestFirst(): List<InstallRecord> = all().sortedByDescending { it.timestamp }

    fun clear() {
        runCatching { file.delete() }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).ifEmpty { null }

    private companion object {
        const val MAX_ENTRIES = 200
    }
}
