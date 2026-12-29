package com.kimia.appstore.github

import org.json.JSONObject
import java.io.File

data class CacheEntry(
    val body: String,
    val etag: String?,
    val timestamp: Long,
)

/** A small, file-backed cache. It deliberately contains no credentials. */
class GitHubCache(private val directory: File) {
    @Synchronized
    fun get(key: String): CacheEntry? {
        val file = file(key)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText())
            CacheEntry(
                body = json.getString("body"),
                etag = json.optString("etag", null),
                timestamp = json.optLong("timestamp"),
            )
        }.getOrNull()
    }

    @Synchronized
    fun put(key: String, body: String, etag: String?) {
        directory.mkdirs()
        val json = JSONObject()
            .put("body", body)
            .put("etag", etag ?: JSONObject.NULL)
            .put("timestamp", System.currentTimeMillis())
        val target = file(key)
        val temporary = File(target.path + ".tmp")
        temporary.writeText(json.toString())
        if (target.exists() && !target.delete()) {
            temporary.delete()
            return
        }
        if (!temporary.renameTo(target)) temporary.copyTo(target, overwrite = true)
    }

    @Synchronized
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    fun size(): Long = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun file(key: String): File {
        val safe = key.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        return File(directory, "$safe.json")
    }
}
