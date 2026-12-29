package com.kimia.appstore.download

import android.content.Context
import android.content.Intent
import android.os.Environment
import com.kimia.appstore.data.DownloadItem
import com.kimia.appstore.data.DownloadLocation
import com.kimia.appstore.data.DownloadStatus
import com.kimia.appstore.data.ReleaseAsset
import com.kimia.appstore.data.RegistryApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

private enum class DownloadCommand { RUNNING, PAUSED, CANCELLED }

class DownloadRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("kimia_downloads", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val commands = ConcurrentHashMap<Long, DownloadCommand>()
    private val nextId = AtomicLong(System.currentTimeMillis())
    private val stateLock = Mutex()
    private val _items = MutableStateFlow(loadItems())
    val items = _items.asStateFlow()

    init {
        DownloadNotifications.createChannel(appContext)
        // A process restart resumes interrupted active downloads; paused items stay paused.
        _items.value.filter { it.isActive }.forEach { item ->
            commands[item.id] = DownloadCommand.RUNNING
            launchDownload(item)
        }
        if (_items.value.any { it.isActive }) startService()
    }

    @Synchronized
    fun enqueue(app: RegistryApp, version: String, asset: ReleaseAsset, location: DownloadLocation): DownloadItem {
        require(asset.downloadUrl.startsWith("https://")) { "APK download URL must use HTTPS" }
        require(asset.name.endsWith(".apk", ignoreCase = true)) { "Not a standalone APK" }
        val duplicate = _items.value.firstOrNull {
            it.appId == app.id && it.version == version && it.isActive
        }
        check(duplicate == null) { "A download for this version is already active" }
        val directory = downloadDirectory(location)
        check(directory.exists() || directory.mkdirs()) { "Cannot create download directory" }
        if (asset.size > 0 && directory.usableSpace < asset.size) throw IOException("Insufficient storage space")
        val safeName = sanitize("${app.id}-${asset.name}")
        val finalFile = File(directory, safeName)
        val existing = _items.value.firstOrNull { it.filePath == finalFile.absolutePath && it.status == DownloadStatus.SUCCESSFUL }
        if (existing != null && finalFile.isFile) return existing
        check(!finalFile.exists()) { "An APK with this file name already exists" }
        val partialFile = File(directory, ".$safeName.part")
        val id = nextId.incrementAndGet()
        val now = System.currentTimeMillis()
        val item = DownloadItem(
            id = id,
            appId = app.id,
            appName = app.name,
            packageName = app.packageName,
            version = version,
            url = asset.downloadUrl,
            fileName = safeName,
            filePath = finalFile.absolutePath,
            partialPath = partialFile.absolutePath,
            totalBytes = asset.size,
            createdAt = now,
            updatedAt = now,
        )
        updateItems { current -> current + item }
        commands[id] = DownloadCommand.RUNNING
        launchDownload(item)
        startService()
        return item
    }

    fun onServiceStarted() {
        _items.value.filter { it.isActive }.forEach { item ->
            if (jobs[item.id] == null || !jobs[item.id]!!.isActive) {
                commands[item.id] = DownloadCommand.RUNNING
                launchDownload(item)
            }
        }
    }

    fun pause(id: Long) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (!item.isActive) return
        commands[id] = DownloadCommand.PAUSED
        jobs[id]?.cancel()
        updateItem(item.copy(
            status = DownloadStatus.PAUSED,
            bytesSoFar = File(item.partialPath).length(),
            speedBytesPerSecond = 0.0,
            updatedAt = System.currentTimeMillis(),
        ))
        maybeStopService()
    }

    fun resume(id: Long) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (item.status != DownloadStatus.PAUSED && item.status != DownloadStatus.FAILED && item.status != DownloadStatus.CANCELLED) return
        commands[id] = DownloadCommand.RUNNING
        val resumed = item.copy(status = DownloadStatus.PENDING, error = null, speedBytesPerSecond = 0.0, updatedAt = System.currentTimeMillis())
        updateItem(resumed)
        launchDownload(resumed)
        startService()
    }

    fun retry(id: Long) = resume(id)

    fun cancel(id: Long, deletePartial: Boolean = true) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        commands[id] = DownloadCommand.CANCELLED
        jobs[id]?.cancel()
        if (deletePartial) File(item.partialPath).delete()
        updateItem(item.copy(
            status = DownloadStatus.CANCELLED,
            speedBytesPerSecond = 0.0,
            bytesSoFar = if (deletePartial) 0L else File(item.partialPath).length(),
            updatedAt = System.currentTimeMillis(),
        ))
        maybeStopService()
    }

    fun delete(id: Long) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        commands[id] = DownloadCommand.CANCELLED
        jobs[id]?.cancel()
        File(item.partialPath).delete()
        File(item.filePath).delete()
        updateItems { current -> current.filterNot { it.id == id } }
        maybeStopService()
    }

    fun downloadedApk(appId: String, version: String): File? = _items.value
        .filter { it.appId == appId && it.version == version && it.status == DownloadStatus.SUCCESSFUL }
        .maxByOrNull { it.updatedAt }
        ?.filePath?.let(::File)
        ?.takeIf { it.isFile && it.length() > 0L }

    private fun launchDownload(item: DownloadItem) {
        val id = item.id
        jobs[id]?.cancel()
        val job = scope.launch {
            try {
                performDownload(item)
            } catch (cancelled: CancellationException) {
                // pause/cancel methods have already persisted the requested state.
            } catch (error: Exception) {
                val command = commands[id]
                if (command == DownloadCommand.RUNNING) {
                    updateItem((_items.value.firstOrNull { it.id == id } ?: item).copy(
                        status = DownloadStatus.FAILED,
                        error = error.message ?: "Download failed",
                        speedBytesPerSecond = 0.0,
                        retryCount = (_items.value.firstOrNull { it.id == id }?.retryCount ?: 0) + 1,
                        updatedAt = System.currentTimeMillis(),
                    ))
                }
            } finally {
                if (commands[id] == DownloadCommand.RUNNING) {
                    val current = _items.value.firstOrNull { it.id == id }
                    if (current?.status == DownloadStatus.SUCCESSFUL || current?.status == DownloadStatus.FAILED) {
                        jobs.remove(id)
                        maybeStopService()
                    }
                }
            }
        }
        jobs[id] = job
    }

    private suspend fun performDownload(item: DownloadItem) {
        val id = item.id
        val partial = File(item.partialPath)
        partial.parentFile?.mkdirs()
        var offset = if (partial.isFile) partial.length() else 0L
        if (offset > 0 && item.totalBytes > 0 && offset == item.totalBytes) {
            finalizeDownload(item)
            return
        }
        val speed = DownloadSpeedTracker()
        speed.start(offset)
        updateItem(item.copy(status = DownloadStatus.RUNNING, bytesSoFar = offset, error = null, updatedAt = System.currentTimeMillis()))
        DownloadNotifications.show(appContext, _items.value.first { it.id == id })

        var lastNotification = 0L
        var attempt = item.retryCount
        var bytes = offset
        var total = item.totalBytes
        while (currentCoroutineContext().isActive && commands[id] == DownloadCommand.RUNNING) {
            if (total > 0 && partial.parentFile.usableSpace < (total - offset).coerceAtLeast(0L)) {
                throw IOException("Insufficient storage space")
            }
            var connection: HttpURLConnection? = null
            try {
                if (!URL(item.url).protocol.equals("https", ignoreCase = true)) throw IOException("HTTPS required")
                connection = URL(item.url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Accept-Encoding", "identity")
                connection.setRequestProperty("User-Agent", "KIMIA-App-Store/1.0")
                if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
                val response = connection.responseCode
                if (!connection.url.protocol.equals("https", ignoreCase = true)) throw IOException("HTTPS redirect required")
                if (response == 416 && offset == total && total > 0) {
                    finalizeDownload(item.copy(bytesSoFar = offset, totalBytes = total))
                    return
                }
                if (response !in 200..299) throw IOException("HTTP $response")
                val append = offset > 0 && response == HttpURLConnection.HTTP_PARTIAL
                if (offset > 0 && response == HttpURLConnection.HTTP_PARTIAL) {
                    val range = connection.getHeaderField("Content-Range")
                    val start = range?.let { Regex("bytes\\s+(\\d+)-").find(it)?.groupValues?.get(1)?.toLongOrNull() }
                    if (start != null && start != offset) throw IOException("Server returned an invalid resume range")
                    total = contentRangeTotal(range, offset, connection.contentLengthLong, total)
                } else if (offset > 0 && response == HttpURLConnection.HTTP_OK) {
                    // The server ignored Range: safely restart instead of corrupting the file.
                    offset = 0
                    bytes = 0
                    speed.start(0)
                }
                if (connection.contentLengthLong >= 0) {
                    total = if (append) offset + connection.contentLengthLong else connection.contentLengthLong
                }
                RandomAccessFile(partial, "rw").use { output ->
                    output.seek(offset)
                    if (!append) output.setLength(0)
                    val input = connection.inputStream.buffered()
                    input.use {
                        val buffer = ByteArray(16 * 1024)
                        while (currentCoroutineContext().isActive && commands[id] == DownloadCommand.RUNNING) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            output.write(buffer, 0, read)
                            bytes += read
                            val currentSpeed = speed.sample(bytes)
                            val now = System.currentTimeMillis()
                            if (now - lastNotification >= 250 || bytes == total) {
                                lastNotification = now
                                val current = _items.value.firstOrNull { it.id == id } ?: item
                                updateItem(current.copy(
                                    status = DownloadStatus.RUNNING,
                                    bytesSoFar = bytes,
                                    totalBytes = total,
                                    speedBytesPerSecond = currentSpeed,
                                    updatedAt = now,
                                ))
                                DownloadNotifications.show(appContext, _items.value.first { it.id == id })
                            }
                        }
                    }
                }
                ensureRunning(id)
                if (total > 0 && bytes < total) throw IOException("Connection ended before the APK was complete")
                if (total <= 0) total = bytes
                finalizeDownload((_items.value.firstOrNull { it.id == id } ?: item).copy(bytesSoFar = bytes, totalBytes = total))
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (commands[id] != DownloadCommand.RUNNING) throw CancellationException("Download stopped")
                // One automatic retry handles transient interrupted connections. The user can retry forever.
                if (error is IOException && attempt < 1) {
                    attempt++
                    updateItem((_items.value.firstOrNull { it.id == id } ?: item).copy(retryCount = attempt))
                    offset = partial.length()
                    bytes = offset
                    speed.start(offset)
                    kotlinx.coroutines.delay(800)
                    continue
                }
                throw error
            } finally {
                connection?.disconnect()
            }
        }
        ensureRunning(id)
    }

    private fun finalizeDownload(item: DownloadItem) {
        val partial = File(item.partialPath)
        val destination = File(item.filePath)
        if (!partial.isFile || partial.length() <= 0L) throw IOException("Downloaded file is empty")
        if (destination.exists() && !destination.delete()) throw IOException("Cannot replace destination APK")
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
        val finished = item.copy(
            status = DownloadStatus.SUCCESSFUL,
            bytesSoFar = destination.length(),
            totalBytes = if (item.totalBytes > 0) item.totalBytes else destination.length(),
            speedBytesPerSecond = 0.0,
            error = null,
            updatedAt = System.currentTimeMillis(),
        )
        updateItem(finished)
        DownloadNotifications.show(appContext, finished)
        commands.remove(item.id)
        jobs.remove(item.id)
        maybeStopService()
    }

    private fun ensureRunning(id: Long) {
        if (commands[id] != DownloadCommand.RUNNING) throw CancellationException("Download stopped")
    }

    private fun contentRangeTotal(range: String?, offset: Long, contentLength: Long, fallback: Long): Long {
        val total = range?.let { Regex("/(\\d+)$").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        return total ?: if (contentLength >= 0) offset + contentLength else fallback
    }

    private fun startService() {
        val intent = Intent(appContext, com.kimia.appstore.download.DownloadService::class.java)
        runCatching { appContext.startForegroundService(intent) }
    }

    private fun maybeStopService() {
        val active = _items.value.any { it.isActive }
        val runningJobs = jobs.values.any { it.isActive }
        if (!active && !runningJobs) runCatching { appContext.stopService(Intent(appContext, DownloadService::class.java)) }
    }

    private fun downloadDirectory(location: DownloadLocation): File = when (location) {
        DownloadLocation.APP_PRIVATE -> appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads")
        DownloadLocation.PUBLIC -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    }

    private fun sanitize(value: String): String = value.replace(Regex("[^A-Za-z0-9._-]"), "_")
        .takeLast(120).ifBlank { "application.apk" }

    @Synchronized
    private fun updateItem(item: DownloadItem) = updateItems { current ->
        current.map { if (it.id == item.id) item else it }
    }

    @Synchronized
    private fun updateItems(transform: (List<DownloadItem>) -> List<DownloadItem>) {
        val next = transform(_items.value).sortedByDescending { it.updatedAt }
        _items.value = next
        val array = JSONArray()
        next.forEach { item -> array.put(item.toJson()) }
        prefs.edit().putString("items", array.toString()).apply()
    }

    private fun loadItems(): List<DownloadItem> = runCatching {
        val array = JSONArray(prefs.getString("items", "[]") ?: "[]")
        buildList {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { add(fromJson(it)) }
            }
        }.sortedByDescending { it.updatedAt }
    }.getOrDefault(emptyList())

    private fun DownloadItem.toJson() = JSONObject()
        .put("id", id).put("appId", appId).put("appName", appName)
        .put("packageName", packageName).put("version", version).put("url", url)
        .put("fileName", fileName).put("filePath", filePath).put("partialPath", partialPath)
        .put("status", status.name).put("bytesSoFar", bytesSoFar).put("totalBytes", totalBytes)
        .put("speedBytesPerSecond", speedBytesPerSecond).put("error", error ?: JSONObject.NULL)
        .put("createdAt", createdAt).put("updatedAt", updatedAt).put("retryCount", retryCount)

    private companion object {
        fun fromJson(json: JSONObject): DownloadItem = DownloadItem(
            id = json.getLong("id"), appId = json.getString("appId"), appName = json.getString("appName"),
            packageName = json.optString("packageName"), version = json.getString("version"),
            url = json.getString("url"), fileName = json.getString("fileName"),
            filePath = json.getString("filePath"), partialPath = json.getString("partialPath"),
            status = runCatching { DownloadStatus.valueOf(json.getString("status")) }.getOrDefault(DownloadStatus.FAILED),
            bytesSoFar = json.optLong("bytesSoFar"), totalBytes = json.optLong("totalBytes"),
            speedBytesPerSecond = json.optDouble("speedBytesPerSecond"), error = json.optString("error", null),
            createdAt = json.optLong("createdAt"), updatedAt = json.optLong("updatedAt"),
            retryCount = json.optInt("retryCount"),
        )
    }
}
