package com.auratv.browser.storage

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class BookmarkEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

class HistoryBookmarkStore(private val context: Context) {
    private val bookmarksFile = File(context.filesDir, "bookmarks.json")
    private val historyFile = File(context.filesDir, "history.json")

    private val _bookmarks = MutableStateFlow<List<BookmarkEntry>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkEntry>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    init {
        loadBookmarks()
        loadHistory()
    }

    fun addBookmark(title: String, url: String) {
        if (url.isBlank() || url == "about:home") return
        if (_bookmarks.value.any { it.url.equals(url, ignoreCase = true) }) return
        val entry = BookmarkEntry(title = title.ifBlank { url }, url = url)
        _bookmarks.value = listOf(entry) + _bookmarks.value
        saveBookmarks()
    }

    fun removeBookmark(id: String) {
        _bookmarks.value = _bookmarks.value.filterNot { it.id == id }
        saveBookmarks()
    }

    fun recordVisit(title: String, url: String) {
        if (url.isBlank() || url == "about:home") return
        val cleanTitle = title.ifBlank { url }
        val filtered = _history.value.filterNot { it.url.equals(url, ignoreCase = true) }
        val entry = HistoryEntry(title = cleanTitle, url = url)
        _history.value = (listOf(entry) + filtered).take(200)
        saveHistory()
    }

    fun clearHistory() {
        _history.value = emptyList()
        saveHistory()
    }

    fun clearCacheAndCookies(activeWebView: WebView?) {
        try {
            activeWebView?.clearCache(true)
            activeWebView?.clearFormData()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            context.cacheDir?.deleteRecursively()
        } catch (_: Exception) {
        }
    }

    private fun loadBookmarks() {
        if (!bookmarksFile.exists()) return
        try {
            val arr = JSONArray(bookmarksFile.readText())
            val list = ArrayList<BookmarkEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    BookmarkEntry(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        url = obj.getString("url"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            _bookmarks.value = list
        } catch (_: Exception) {
        }
    }

    private fun saveBookmarks() {
        try {
            val arr = JSONArray()
            _bookmarks.value.forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("url", b.url)
                    put("createdAt", b.createdAt)
                })
            }
            bookmarksFile.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadHistory() {
        if (!historyFile.exists()) return
        try {
            val arr = JSONArray(historyFile.readText())
            val list = ArrayList<HistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    HistoryEntry(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        url = obj.getString("url"),
                        visitedAt = obj.optLong("visitedAt", System.currentTimeMillis())
                    )
                )
            }
            _history.value = list
        } catch (_: Exception) {
        }
    }

    private fun saveHistory() {
        try {
            val arr = JSONArray()
            _history.value.forEach { h ->
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("url", h.url)
                    put("visitedAt", h.visitedAt)
                })
            }
            historyFile.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }
}
