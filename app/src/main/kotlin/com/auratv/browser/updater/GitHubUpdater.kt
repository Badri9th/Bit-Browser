package com.auratv.browser.updater

import com.auratv.browser.BuildConfig
import com.auratv.browser.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GitHubUpdater {
    suspend fun checkForUpdate(versionJsonUrl: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = versionJsonUrl.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Invalid version.json URL"
            }
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "AuraTVBrowser/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("HTTP $code fetching version.json")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(text)
            val remoteCode = json.getInt("versionCode")
            val remoteName = json.optString("versionName", remoteCode.toString())
            val apkUrl = json.getString("apkUrl")
            val changelog = json.optString("changelog", "Bug fixes and performance improvements.")

            AppUpdateInfo(
                versionCode = remoteCode,
                versionName = remoteName,
                apkUrl = apkUrl,
                changelog = changelog,
                isUpdateAvailable = remoteCode > BuildConfig.VERSION_CODE
            )
        }
    }
}
