package com.auratv.browser.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.auratv.browser.model.DownloadItem
import com.auratv.browser.model.DownloadStatus
import com.auratv.browser.model.FileCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

private data class ChunkRange(
    val start: Long,
    val end: Long,
    var current: Long
)

class DownloadManagerEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateFile = File(context.filesDir, "downloads.json")
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    init {
        load()
    }

    fun categorizeFile(fileName: String): FileCategory {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3", "flac", "wav", "aac", "ogg", "m4a", "opus", "wma" -> FileCategory.MUSIC
            "apk", "apkm", "xapk", "apks" -> FileCategory.APK
            "mp4", "mkv", "avi", "webm", "mov", "flv", "wmv", "ts", "m4v" -> FileCategory.VIDEO
            "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "ico" -> FileCategory.IMAGES
            "pdf", "doc", "docx", "txt", "epub", "csv", "xls", "xlsx", "ppt", "pptx", "md" -> FileCategory.DOCUMENTS
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> FileCategory.ARCHIVES
            else -> FileCategory.OTHER
        }
    }

    private fun resolveDestinationFile(fileName: String, category: FileCategory): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val baseDir = if (publicDownloads != null && (publicDownloads.exists() || publicDownloads.mkdirs()) && publicDownloads.canWrite()) {
            File(publicDownloads, "AuraTV/${category.folderName}")
        } else {
            val appDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            File(appDownloads, "AuraTV/${category.folderName}")
        }
        if (!baseDir.exists()) baseDir.mkdirs()

        var target = File(baseDir, fileName)
        if (target.exists()) {
            val base = fileName.substringBeforeLast('.', fileName)
            val ext = fileName.substringAfterLast('.', "")
            var index = 1
            while (target.exists()) {
                val candidate = if (ext.isNotEmpty()) "${base}_($index).$ext" else "${base}_($index)"
                target = File(baseDir, candidate)
                index++
            }
        }
        return target
    }

    fun enqueue(url: String, contentDisposition: String? = null, mimeType: String? = null, suggestedName: String? = null): DownloadItem {
        val rawName = suggestedName?.takeIf { it.isNotBlank() }
            ?: URLUtil.guessFileName(url, contentDisposition, mimeType)
        val cleanName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val category = categorizeFile(cleanName)
        val destFile = resolveDestinationFile(cleanName, category)

        val item = DownloadItem(
            url = url,
            fileName = destFile.name,
            category = category,
            destinationPath = destFile.absolutePath,
            status = DownloadStatus.QUEUED
        )
        _downloads.value = listOf(item) + _downloads.value
        save()
        startDownload(item.id)
        return item
    }

    private fun openResolvedConnection(
        initialUrl: String,
        method: String = "GET",
        rangeHeader: String? = null
    ): Pair<HttpURLConnection, String> {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            val candidate = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9; TV) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36")
                if (rangeHeader != null) setRequestProperty("Range", rangeHeader)
            }
            val code = candidate.responseCode
            if (code in 300..399) {
                val loc = candidate.getHeaderField("Location")
                candidate.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Empty redirect")
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
            } else {
                return candidate to currentUrl
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun chunkMetaFile(id: String) = File(context.filesDir, "dl_chunks_$id.json")

    private fun saveChunks(id: String, chunks: List<ChunkRange>) {
        try {
            val arr = JSONArray()
            chunks.forEach { c ->
                arr.put(JSONObject().apply {
                    put("start", c.start)
                    put("end", c.end)
                    put("current", c.current)
                })
            }
            chunkMetaFile(id).writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadChunks(id: String): List<ChunkRange>? {
        val f = chunkMetaFile(id)
        if (!f.exists()) return null
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChunkRange(o.getLong("start"), o.getLong("end"), o.getLong("current"))
            }
        } catch (_: Exception) {
            null
        }
    }

    fun startDownload(id: String) {
        if (activeJobs[id]?.isActive == true) return
        val item = _downloads.value.find { it.id == id } ?: return

        val job = scope.launch {
            val destFile = File(item.destinationPath)
            destFile.parentFile?.mkdirs()
            val partFile = File("${item.destinationPath}.part")

            updateItem(id) { it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null) }

            try {
                // Probe server for Content-Length and Accept-Ranges
                var resolvedUrl = item.url
                var totalBytes = -1L
                var supportsRanges = false
                try {
                    val (headConn, finalUrl) = openResolvedConnection(item.url, method = "HEAD")
                    resolvedUrl = finalUrl
                    val code = headConn.responseCode
                    if (code in 200..299) {
                        totalBytes = headConn.getHeaderFieldLong("Content-Length", -1L)
                        val acceptRanges = headConn.getHeaderField("Accept-Ranges") ?: ""
                        supportsRanges = acceptRanges.contains("bytes", ignoreCase = true)
                    }
                    headConn.disconnect()
                } catch (_: Exception) {
                }

                // Multi-thread segmented download for >= 1MB files when server supports byte ranges
                if (supportsRanges && totalBytes >= 1_048_576L) {
                    val existingChunks = loadChunks(id)
                    val chunks = if (existingChunks != null && partFile.exists() && partFile.length() == totalBytes) {
                        existingChunks
                    } else {
                        val threadCount = when {
                            totalBytes >= 100L * 1024 * 1024 -> 8
                            totalBytes >= 20L * 1024 * 1024 -> 6
                            else -> 4
                        }
                        val chunkSize = totalBytes / threadCount
                        val created = (0 until threadCount).map { idx ->
                            val start = idx * chunkSize
                            val end = if (idx == threadCount - 1) totalBytes - 1 else ((idx + 1) * chunkSize) - 1
                            ChunkRange(start, end, start)
                        }
                        RandomAccessFile(partFile, "rw").use { it.setLength(totalBytes) }
                        saveChunks(id, created)
                        created
                    }

                    val downloadedCounter = AtomicLong(chunks.sumOf { (it.current - it.start).coerceAtLeast(0L) })
                    updateItem(id) { it.copy(totalBytes = totalBytes, downloadedBytes = downloadedCounter.get()) }

                    val monitorJob = launch {
                        var lastBytes = downloadedCounter.get()
                        var lastTime = System.currentTimeMillis()
                        while (isActive) {
                            delay(500L)
                            val now = System.currentTimeMillis()
                            val currentBytes = downloadedCounter.get()
                            val elapsed = (now - lastTime).coerceAtLeast(1L)
                            val speed = ((currentBytes - lastBytes).coerceAtLeast(0L) * 1000L) / elapsed
                            lastBytes = currentBytes
                            lastTime = now
                            updateItem(id) {
                                it.copy(
                                    downloadedBytes = currentBytes,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speed
                                )
                            }
                            saveChunks(id, chunks)
                        }
                    }

                    try {
                        coroutineScope {
                            chunks.map { chunk ->
                                async(Dispatchers.IO) {
                                    if (chunk.current > chunk.end) return@async
                                    val (conn, _) = openResolvedConnection(
                                        resolvedUrl,
                                        method = "GET",
                                        rangeHeader = "bytes=${chunk.current}-${chunk.end}"
                                    )
                                    try {
                                        if (conn.responseCode !in 200..299) {
                                            throw IllegalStateException("HTTP ${conn.responseCode} on chunk")
                                        }
                                        val buf = ByteArray(16 * 1024)
                                        RandomAccessFile(partFile, "rw").use { raf ->
                                            raf.seek(chunk.current)
                                            conn.inputStream.use { input ->
                                                while (isActive && chunk.current <= chunk.end) {
                                                    val read = input.read(buf)
                                                    if (read == -1) break
                                                    raf.write(buf, 0, read)
                                                    chunk.current += read
                                                    downloadedCounter.addAndGet(read.toLong())
                                                }
                                            }
                                        }
                                    } finally {
                                        conn.disconnect()
                                    }
                                }
                            }.awaitAll()
                        }
                    } finally {
                        monitorJob.cancel()
                        saveChunks(id, chunks)
                    }

                    if (!isActive) {
                        updateItem(id) {
                            it.copy(
                                downloadedBytes = downloadedCounter.get(),
                                speedBytesPerSec = 0L,
                                status = DownloadStatus.PAUSED
                            )
                        }
                        save()
                        return@launch
                    }

                    chunkMetaFile(id).delete()
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    updateItem(id) {
                        it.copy(
                            downloadedBytes = destFile.length(),
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            status = DownloadStatus.COMPLETED
                        )
                    }
                    save()
                    return@launch
                }

                // Single-stream resumable fallback
                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                val (activeConn, _) = openResolvedConnection(
                    resolvedUrl,
                    method = "GET",
                    rangeHeader = if (existingBytes > 0L) "bytes=$existingBytes-" else null
                )
                try {
                    val responseCode = activeConn.responseCode
                    if (responseCode == 416) {
                        partFile.delete()
                        throw IllegalStateException("Server rejected resume range; tap Retry")
                    }
                    if (responseCode !in 200..299) {
                        throw IllegalStateException("HTTP $responseCode")
                    }

                    val isResumed = (responseCode == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L)
                    if (!isResumed && existingBytes > 0L) {
                        partFile.delete()
                        existingBytes = 0L
                    }

                    val contentLength = activeConn.getHeaderFieldLong("Content-Length", -1L)
                    val resolvedTotal = when {
                        contentLength > 0L && isResumed -> existingBytes + contentLength
                        contentLength > 0L -> contentLength
                        else -> totalBytes
                    }

                    updateItem(id) { it.copy(totalBytes = resolvedTotal, downloadedBytes = existingBytes) }

                    val buffer = ByteArray(16 * 1024)
                    var downloaded = existingBytes
                    var lastSpeedCheckTime = System.currentTimeMillis()
                    var bytesSinceLastCheck = 0L

                    activeConn.inputStream.use { input ->
                        FileOutputStream(partFile, isResumed).use { output ->
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                bytesSinceLastCheck += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastSpeedCheckTime
                                if (elapsed >= 500L) {
                                    val speed = (bytesSinceLastCheck * 1000L) / elapsed.coerceAtLeast(1L)
                                    updateItem(id) {
                                        it.copy(
                                            downloadedBytes = downloaded,
                                            totalBytes = resolvedTotal,
                                            speedBytesPerSec = speed
                                        )
                                    }
                                    lastSpeedCheckTime = now
                                    bytesSinceLastCheck = 0L
                                }
                            }
                        }
                    }

                    if (!isActive) {
                        updateItem(id) {
                            it.copy(
                                downloadedBytes = partFile.length(),
                                speedBytesPerSec = 0L,
                                status = DownloadStatus.PAUSED
                            )
                        }
                        save()
                        return@launch
                    }

                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    updateItem(id) {
                        it.copy(
                            downloadedBytes = destFile.length(),
                            totalBytes = if (resolvedTotal > 0L) resolvedTotal else destFile.length(),
                            speedBytesPerSec = 0L,
                            status = DownloadStatus.COMPLETED
                        )
                    }
                    save()
                } finally {
                    activeConn.disconnect()
                }
            } catch (e: Exception) {
                val currentStatus = _downloads.value.find { it.id == id }?.status
                if (currentStatus == DownloadStatus.PAUSED || currentStatus == DownloadStatus.CANCELLED) {
                    save()
                    return@launch
                }
                updateItem(id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "Download failed"
                    )
                }
                save()
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    fun pause(id: String) {
        updateItem(id) { it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L) }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        save()
    }

    fun resume(id: String) {
        startDownload(id)
    }

    fun cancelAndDelete(id: String) {
        val item = _downloads.value.find { it.id == id }
        updateItem(id) { it.copy(status = DownloadStatus.CANCELLED) }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        if (item != null) {
            File(item.destinationPath).delete()
            File("${item.destinationPath}.part").delete()
        }
        chunkMetaFile(id).delete()
        _downloads.value = _downloads.value.filterNot { it.id == id }
        save()
    }

    fun installApk(filePath: String): Result<Unit> = runCatching {
        val file = File(filePath)
        require(file.exists()) { "APK file not found" }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openFile(filePath: String): Result<Unit> = runCatching {
        val file = File(filePath)
        require(file.exists()) { "File not found" }
        if (file.extension.equals("apk", ignoreCase = true)) {
            return installApk(filePath)
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openFolder(filePath: String): Result<String> = runCatching {
        val file = File(filePath)
        val folder = file.parentFile ?: throw IllegalStateException("Folder not found")
        if (!folder.exists()) folder.mkdirs()

        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            folder
        )

        val candidates = listOf(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "resource/folder")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent("android.intent.action.VIEW_DOWNLOADS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

        var launched = false
        for (intent in candidates) {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                launched = true
                break
            }
        }
        if (!launched) {
            throw IllegalStateException("No file manager found. Path: ${folder.absolutePath}")
        }
        folder.absolutePath
    }

    private fun updateItem(id: String, transform: (DownloadItem) -> DownloadItem) {
        _downloads.value = _downloads.value.map { if (it.id == id) transform(it) else it }
    }

    private fun load() {
        if (!stateFile.exists()) return
        try {
            val arr = JSONArray(stateFile.readText())
            val list = ArrayList<DownloadItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val rawStatus = DownloadStatus.valueOf(obj.optString("status", "PAUSED"))
                val normalizedStatus = if (rawStatus == DownloadStatus.DOWNLOADING || rawStatus == DownloadStatus.QUEUED) {
                    DownloadStatus.PAUSED
                } else rawStatus
                list.add(
                    DownloadItem(
                        id = obj.getString("id"),
                        url = obj.getString("url"),
                        fileName = obj.getString("fileName"),
                        category = FileCategory.valueOf(obj.optString("category", "OTHER")),
                        destinationPath = obj.getString("destinationPath"),
                        totalBytes = obj.optLong("totalBytes", -1L),
                        downloadedBytes = obj.optLong("downloadedBytes", 0L),
                        status = normalizedStatus,
                        errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() },
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            _downloads.value = list
        } catch (_: Exception) {
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            _downloads.value.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("url", item.url)
                    put("fileName", item.fileName)
                    put("category", item.category.name)
                    put("destinationPath", item.destinationPath)
                    put("totalBytes", item.totalBytes)
                    put("downloadedBytes", item.downloadedBytes)
                    put("status", item.status.name)
                    put("errorMessage", item.errorMessage ?: "")
                    put("createdAt", item.createdAt)
                })
            }
            stateFile.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "?"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}
