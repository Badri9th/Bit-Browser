package com.auratv.browser.extensions

import android.content.Context
import com.auratv.browser.model.BrowserExtension
import com.auratv.browser.model.StoreScriptEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

class ExtensionManager(context: Context) {
    private val storeFile = File(context.filesDir, "extensions.json")

    private val _installed = MutableStateFlow<List<BrowserExtension>>(emptyList())
    val installed: StateFlow<List<BrowserExtension>> = _installed.asStateFlow()

    init {
        load()
    }

    val builtInStore: List<StoreScriptEntry> = listOf(
        StoreScriptEntry(
            id = "builtin-yt-ad-skip",
            name = "YouTube TV Ad Skipper",
            version = "1.2",
            description = "Automatically clicks 'Skip Ad' and mutes/fast-forwards video ads on YouTube.",
            author = "AuraTV",
            matchPattern = "*://*.youtube.com/*",
            codeUrl = "",
            scriptCode = """
                (function() {
                    if (window.__auraYtSkipLoaded) return;
                    window.__auraYtSkipLoaded = true;
                    setInterval(function() {
                        var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                        if (skipBtn) skipBtn.click();
                        var overlayClose = document.querySelector('.ytp-ad-overlay-close-button');
                        if (overlayClose) overlayClose.click();
                        var video = document.querySelector('video');
                        var adShowing = document.querySelector('.ad-showing');
                        if (video && adShowing && isFinite(video.duration) && video.duration > 0) {
                            video.muted = true;
                            video.currentTime = video.duration;
                        }
                    }, 700);
                })();
            """.trimIndent(),
            installsCount = 98400
        ),
        StoreScriptEntry(
            id = "builtin-dark-reader",
            name = "Dark Mode Everywhere",
            version = "1.0",
            description = "Applies a comfortable dark theme to bright websites for late-night TV viewing.",
            author = "AuraTV",
            matchPattern = "*://*/*",
            codeUrl = "",
            cssCode = """
                html { filter: invert(0.9) hue-rotate(180deg) !important; background: #111 !important; }
                img, video, picture, canvas, svg { filter: invert(1) hue-rotate(180deg) !important; }
            """.trimIndent(),
            installsCount = 64200
        ),
        StoreScriptEntry(
            id = "builtin-tv-focus",
            name = "TV Remote Focus Ring",
            version = "1.1",
            description = "Highlights focused links and buttons with a bright cyan outline for easy D-Pad navigation.",
            author = "AuraTV",
            matchPattern = "*://*/*",
            codeUrl = "",
            cssCode = """
                *:focus {
                    outline: 3px solid #38BDF8 !important;
                    outline-offset: 2px !important;
                    box-shadow: 0 0 10px rgba(56, 189, 248, 0.65) !important;
                }
            """.trimIndent(),
            installsCount = 51900
        ),
        StoreScriptEntry(
            id = "builtin-cookie-hider",
            name = "Cookie & Popup Banner Hider",
            version = "1.0",
            description = "Hides common GDPR cookie consent banners and floating newsletter popups.",
            author = "AuraTV",
            matchPattern = "*://*/*",
            codeUrl = "",
            cssCode = """
                [id*="cookie" i], [class*="cookie" i], [id*="consent" i], [class*="consent" i],
                [id*="gdpr" i], [class*="gdpr" i], .cc-window, #onetrust-banner-sdk {
                    display: none !important;
                }
            """.trimIndent(),
            installsCount = 43500
        ),
        StoreScriptEntry(
            id = "builtin-video-boost",
            name = "HTML5 Video Controls Helper",
            version = "1.0",
            description = "Ensures HTML5 videos show native controls and allows double-click fullscreen.",
            author = "AuraTV",
            matchPattern = "*://*/*",
            codeUrl = "",
            scriptCode = """
                (function() {
                    document.querySelectorAll('video').forEach(function(v) {
                        v.setAttribute('controls', 'true');
                    });
                })();
            """.trimIndent(),
            installsCount = 29100
        )
    )

    private fun load() {
        if (!storeFile.exists()) {
            // Pre-install TV Focus Ring & Cookie Hider by default for great TV UX
            _installed.value = listOf(
                toExtension(builtInStore[2], enabled = true, isBuiltIn = true),
                toExtension(builtInStore[3], enabled = true, isBuiltIn = true)
            )
            save()
            return
        }
        try {
            val arr = JSONArray(storeFile.readText())
            val list = ArrayList<BrowserExtension>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    BrowserExtension(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        version = obj.optString("version", "1.0"),
                        description = obj.optString("description", ""),
                        author = obj.optString("author", "Community"),
                        matchPattern = obj.optString("matchPattern", "*://*/*"),
                        scriptCode = obj.optString("scriptCode", ""),
                        cssCode = obj.optString("cssCode", ""),
                        enabled = obj.optBoolean("enabled", true),
                        sourceUrl = obj.optString("sourceUrl", ""),
                        isBuiltIn = obj.optBoolean("isBuiltIn", false)
                    )
                )
            }
            _installed.value = list
        } catch (_: Exception) {
            _installed.value = emptyList()
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            _installed.value.forEach { ext ->
                arr.put(JSONObject().apply {
                    put("id", ext.id)
                    put("name", ext.name)
                    put("version", ext.version)
                    put("description", ext.description)
                    put("author", ext.author)
                    put("matchPattern", ext.matchPattern)
                    put("scriptCode", ext.scriptCode)
                    put("cssCode", ext.cssCode)
                    put("enabled", ext.enabled)
                    put("sourceUrl", ext.sourceUrl)
                    put("isBuiltIn", ext.isBuiltIn)
                })
            }
            storeFile.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    private fun toExtension(entry: StoreScriptEntry, enabled: Boolean = true, isBuiltIn: Boolean = false): BrowserExtension {
        return BrowserExtension(
            id = entry.id,
            name = entry.name,
            version = entry.version,
            description = entry.description,
            author = entry.author,
            matchPattern = entry.matchPattern,
            scriptCode = entry.scriptCode,
            cssCode = entry.cssCode,
            enabled = enabled,
            sourceUrl = entry.codeUrl,
            isBuiltIn = isBuiltIn
        )
    }

    fun installFromStoreEntry(entry: StoreScriptEntry) {
        val current = _installed.value.toMutableList()
        if (current.any { it.id == entry.id || it.name == entry.name }) return
        current.add(toExtension(entry, enabled = true, isBuiltIn = entry.codeUrl.isBlank()))
        _installed.value = current
        save()
    }

    fun toggleExtension(id: String) {
        _installed.value = _installed.value.map {
            if (it.id == id) it.copy(enabled = !it.enabled) else it
        }
        save()
    }

    fun removeExtension(id: String) {
        _installed.value = _installed.value.filterNot { it.id == id }
        save()
    }

    fun addCustomExtension(name: String, matchPattern: String, jsCode: String, cssCode: String = "") {
        val ext = BrowserExtension(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Custom Script" },
            version = "1.0",
            description = "User custom extension",
            author = "You",
            matchPattern = matchPattern.ifBlank { "*://*/*" },
            scriptCode = jsCode,
            cssCode = cssCode,
            enabled = true
        )
        _installed.value = _installed.value + ext
        save()
    }

    suspend fun searchGreasyFork(query: String): Result<List<StoreScriptEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val endpoint = if (encoded.isEmpty()) {
                "https://greasyfork.org/en/scripts.json?sort=daily_installs"
            } else {
                "https://greasyfork.org/en/scripts.json?q=$encoded"
            }
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 12000
                setRequestProperty("User-Agent", "AuraTVBrowser/1.0")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val arr = JSONArray(body)
            val results = ArrayList<StoreScriptEntry>()
            val limit = minOf(arr.length(), 20)
            for (i in 0 until limit) {
                val obj = arr.getJSONObject(i)
                val codeUrl = obj.optString("code_url", "")
                if (codeUrl.isBlank()) continue
                val usersArr = obj.optJSONArray("users")
                val author = if (usersArr != null && usersArr.length() > 0) {
                    usersArr.getJSONObject(0).optString("name", "Community")
                } else "Community"
                results.add(
                    StoreScriptEntry(
                        id = "gf-${obj.optInt("id", i)}",
                        name = obj.optString("name", "Userscript"),
                        version = obj.optString("version", "1.0"),
                        description = obj.optString("description", ""),
                        author = author,
                        matchPattern = "*://*/*",
                        codeUrl = codeUrl,
                        installsCount = obj.optInt("total_installs", 0)
                    )
                )
            }
            results
        }
    }

    suspend fun installFromUrl(url: String, fallbackName: String = "Remote Userscript"): Result<BrowserExtension> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url.trim()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "AuraTVBrowser/1.0")
                }
                val code = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val name = extractMeta(code, "name") ?: fallbackName
                val version = extractMeta(code, "version") ?: "1.0"
                val desc = extractMeta(code, "description") ?: "Installed from $url"
                val author = extractMeta(code, "author") ?: "Community"
                val match = extractMeta(code, "match") ?: extractMeta(code, "include") ?: "*://*/*"

                val ext = BrowserExtension(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    version = version,
                    description = desc,
                    author = author,
                    matchPattern = match,
                    scriptCode = code,
                    enabled = true,
                    sourceUrl = url.trim(),
                    isBuiltIn = false
                )
                _installed.value = _installed.value.filterNot { it.sourceUrl == url.trim() && it.sourceUrl.isNotBlank() } + ext
                save()
                ext
            }
        }

    private fun extractMeta(code: String, key: String): String? {
        val regex = Regex("""//\s*@$key\s+(.+)""")
        return regex.find(code)?.groupValues?.getOrNull(1)?.trim()
    }

    fun buildInjectionPayload(url: String): String? {
        val matching = _installed.value.filter { it.enabled && matchesPattern(url, it.matchPattern) }
        if (matching.isEmpty()) return null

        val sb = StringBuilder()
        matching.forEach { ext ->
            if (ext.cssCode.isNotBlank()) {
                val escapedCss = JSONObject.quote(ext.cssCode)
                sb.append(
                    """
                    (function(){
                        var s = document.createElement('style');
                        s.textContent = $escapedCss;
                        (document.head || document.documentElement).appendChild(s);
                    })();
                    """.trimIndent()
                ).append('\n')
            }
            if (ext.scriptCode.isNotBlank()) {
                sb.append("try {\n").append(ext.scriptCode).append("\n} catch(e) { console.error('AuraExt:', e); }\n")
            }
        }
        return sb.toString()
    }

    private fun matchesPattern(url: String, pattern: String): Boolean {
        if (pattern.isBlank() || pattern == "*" || pattern == "*://*/*") return true
        val regexStr = pattern
            .replace(".", "\\.")
            .replace("?", "\\?")
            .replace("*", ".*")
        return try {
            Regex("^$regexStr$", RegexOption.IGNORE_CASE).containsMatchIn(url)
        } catch (_: Exception) {
            true
        }
    }
}
