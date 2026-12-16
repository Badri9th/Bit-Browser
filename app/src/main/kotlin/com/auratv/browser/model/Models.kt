package com.auratv.browser.model

import java.util.UUID

const val HOME_URL = "about:home"

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = HOME_URL,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = true,
    val isSuspended: Boolean = false
)

enum class FileCategory(val folderName: String, val label: String) {
    MUSIC("Music", "Music"),
    APK("APK", "Apps (APK)"),
    VIDEO("Video", "Videos"),
    IMAGES("Images", "Images"),
    DOCUMENTS("Documents", "Documents"),
    ARCHIVES("Archives", "Archives"),
    OTHER("Other", "Other")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val category: FileCategory,
    val destinationPath: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class BrowserExtension(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val version: String = "1.0",
    val description: String = "",
    val author: String = "Community",
    val matchPattern: String = "*://*/*",
    val scriptCode: String = "",
    val cssCode: String = "",
    val enabled: Boolean = true,
    val sourceUrl: String = "",
    val isBuiltIn: Boolean = false
)

data class StoreScriptEntry(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val author: String,
    val matchPattern: String,
    val codeUrl: String,
    val scriptCode: String = "",
    val cssCode: String = "",
    val installsCount: Int = 0
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    val isUpdateAvailable: Boolean,
    val isBeta: Boolean = false
)

data class AppSettings(
    val homeUrl: String = HOME_URL,
    val searchEngineUrl: String = "https://www.google.com/search?q=",
    val adBlockEnabled: Boolean = true,
    val desktopModeDefault: Boolean = true,
    val githubVersionJsonUrl: String = "",
    val mouseSpeed: Float = 18f,
    val autoCheckUpdates: Boolean = false,
    val hasCompletedSetup: Boolean = false,
    val betaUpdatesEnabled: Boolean = false
)

enum class ActivePanel {
    NONE,
    TABS,
    DOWNLOADS,
    EXTENSIONS,
    SETTINGS
}
