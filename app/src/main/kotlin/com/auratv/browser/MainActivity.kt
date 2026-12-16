package com.auratv.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.auratv.browser.adblock.AdBlocker
import com.auratv.browser.download.DownloadManagerEngine
import com.auratv.browser.extensions.ExtensionManager
import com.auratv.browser.model.BrowserTab
import com.auratv.browser.model.DownloadStatus
import com.auratv.browser.model.HOME_URL
import com.auratv.browser.storage.HistoryBookmarkStore
import com.auratv.browser.storage.SettingsStore
import com.auratv.browser.storage.ShortcutManagerHelper
import com.auratv.browser.ui.BrowserPanels
import com.auratv.browser.ui.VirtualMouseView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {

    private lateinit var settingsStore: SettingsStore
    private lateinit var shortcutHelper: ShortcutManagerHelper
    private lateinit var historyBookmarkStore: HistoryBookmarkStore
    private lateinit var extensionManager: ExtensionManager
    private lateinit var downloadEngine: DownloadManagerEngine

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabId: String = ""
    private val webViews = mutableMapOf<String, WebView>()
    private val detectedVideoUrls = mutableMapOf<String, String>()

    private lateinit var etAddressBar: EditText
    private lateinit var etHomeSearch: EditText
    private lateinit var btnMouse: ImageButton
    private lateinit var btnTabs: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var homePageContainer: ScrollView
    private lateinit var virtualMouseView: VirtualMouseView
    private var activeDownloadCount: Int = 0

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                etAddressBar.setText(spoken)
                loadUrlOrSearch(spoken)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        settingsStore = SettingsStore(this)
        shortcutHelper = ShortcutManagerHelper(this)
        historyBookmarkStore = HistoryBookmarkStore(this)
        extensionManager = ExtensionManager(this)
        downloadEngine = DownloadManagerEngine(this)

        bindViews()
        setupQuickBookmarks()
        initFirstTab()
        observeDownloads()
        handleIncomingIntent(intent)
        if (!settingsStore.settings.value.hasCompletedSetup) {
            homePageContainer.post { openSetupGuide() }
        } else {
            requestStoragePermissionsIfNeeded()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.dataString
        if (!data.isNullOrBlank() && (data.startsWith("http://") || data.startsWith("https://"))) {
            loadUrlOrSearch(data)
        }
    }

    private fun bindViews() {
        etAddressBar = findViewById(R.id.etAddressBar)
        etHomeSearch = findViewById(R.id.etHomeSearch)
        btnMouse = findViewById(R.id.btnMouse)
        btnTabs = findViewById(R.id.btnTabs)
        progressBar = findViewById(R.id.progressBar)
        webViewContainer = findViewById(R.id.webViewContainer)
        homePageContainer = findViewById(R.id.homePageContainer)
        virtualMouseView = findViewById(R.id.virtualMouseView)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { goBack() }
        findViewById<ImageButton>(R.id.btnReload).setOnClickListener { reloadOrStop() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { loadUrlOrSearch(HOME_URL) }

        etAddressBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                loadUrlOrSearch(etAddressBar.text.toString())
                true
            } else false
        }

        etHomeSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                loadUrlOrSearch(etHomeSearch.text.toString())
                true
            } else false
        }
        findViewById<TextView>(R.id.btnHomeGo).setOnClickListener {
            loadUrlOrSearch(etHomeSearch.text.toString())
        }

        findViewById<ImageButton>(R.id.btnVoice).setOnClickListener { launchVoiceSearch() }
        findViewById<ImageButton>(R.id.btnHomeVoice).setOnClickListener { launchVoiceSearch() }

        btnMouse.setOnClickListener { toggleMouseMode() }
        updateMouseButtonStyle()

        btnTabs.setOnClickListener {
            BrowserPanels.showTabManager(
                context = this,
                tabs = tabs.toList(),
                activeTabId = activeTabId,
                onNewTab = { createNewTab() },
                onSelectTab = { switchTab(it) },
                onCloseTab = { closeTab(it) },
                onFreeRam = { releaseBackgroundWebViews() }
            )
        }

        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { menuBtn ->
            val tab = currentTab()
            BrowserPanels.showQuickMenu(
                context = this,
                anchorView = menuBtn,
                isDesktopMode = tab.isDesktopMode,
                activeDownloadsCount = activeDownloadCount,
                onForward = { getActiveWebView()?.takeIf { it.canGoForward() }?.goForward() },
                onDownloads = { BrowserPanels.showDownloadManager(this, lifecycleScope, downloadEngine) },
                onBookmarks = { openBookmarksHistory() },
                onExtensions = { BrowserPanels.showExtensionsStore(this, lifecycleScope, extensionManager) },
                onToggleDesktop = { toggleDesktopMode() },
                onAddShortcut = {
                    if (tab.url == HOME_URL) {
                        Toast.makeText(this, "Open a website first to add a shortcut", Toast.LENGTH_SHORT).show()
                    } else {
                        shortcutHelper.promptAddShortcut(tab.title, tab.url) { setupQuickBookmarks() }
                    }
                },
                onVideoPlayer = {
                    BrowserPanels.showVideoPlayerOptions(
                        context = this,
                        detectedVideoUrl = detectedVideoUrls[activeTabId],
                        onOpenExternalPlayer = { streamUrl -> openInExternalPlayer(streamUrl) },
                        onEnterPiP = { enterPiPMode() }
                    )
                },
                onSettings = {
                    BrowserPanels.showSettings(
                        context = this,
                        scope = lifecycleScope,
                        settingsStore = settingsStore,
                        downloadEngine = downloadEngine,
                        hasStoragePermission = hasStoragePermission(),
                        hasInstallPermission = hasInstallPermission(),
                        onRequestStorage = { requestStoragePermissionsIfNeeded() },
                        onRequestInstallUnknown = { openInstallUnknownAppsSettings() },
                        onOpenSetupGuide = { openSetupGuide() }
                    )
                }
            )
        }
    }

    private fun openSetupGuide() {
        BrowserPanels.showSetupGuide(
            context = this,
            settingsStore = settingsStore,
            hasStoragePermission = { hasStoragePermission() },
            hasInstallPermission = { hasInstallPermission() },
            onRequestStorage = { requestStoragePermissionsIfNeeded() },
            onRequestInstallUnknown = { openInstallUnknownAppsSettings() }
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun setupQuickBookmarks() {
        val grid = findViewById<GridLayout>(R.id.quickBookmarksGrid)
        grid.removeAllViews()
        val screenWidthDp = resources.configuration.screenWidthDp
        val cols = if (screenWidthDp >= 600) 3 else 2
        grid.columnCount = cols

        val heroSub = findViewById<TextView>(R.id.tvHeroSubtitle)
        val adBlockLabel = if (settingsStore.settings.value.adBlockEnabled) "AdBlock ON" else "AdBlock OFF"
        heroSub.text = "Chromium  •  $adBlockLabel  •  2GB RAM Optimized"

        val accentPalette = listOf(
            Color.parseColor("#EF4444"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#10B981"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#06B6D4")
        )

        val bookmarks = shortcutHelper.getSavedShortcuts()
        bookmarks.forEachIndexed { idx, item ->
            val accent = accentPalette[idx % accentPalette.size]
            val badgeBg = Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent))
            val host = try {
                Uri.parse(item.url).host?.removePrefix("www.") ?: item.url
            } catch (_: Exception) {
                item.url
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.tv_focus_bg)
                isClickable = true
                isFocusable = true
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED, 1f),
                    GridLayout.spec(GridLayout.UNDEFINED, 1f)
                ).apply {
                    width = 0
                    height = dp(64)
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                }
                setOnClickListener { loadUrlOrSearch(item.url) }
            }

            val badge = TextView(this).apply {
                text = item.title.take(1).uppercase()
                setTextColor(accent)
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = android.view.Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(badgeBg)
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)))
                }
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    marginEnd = dp(10)
                }
            }

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = item.title
                setTextColor(Color.parseColor("#F8FAFC"))
                textSize = 13.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            col.addView(TextView(this).apply {
                text = host
                setTextColor(Color.parseColor("#64748B"))
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })

            card.addView(badge)
            card.addView(col)
            grid.addView(card)
        }
    }

    private fun initFirstTab() {
        val first = BrowserTab(
            url = settingsStore.settings.value.homeUrl,
            isDesktopMode = settingsStore.settings.value.desktopModeDefault
        )
        tabs.add(first)
        activeTabId = first.id
        renderActiveTab()
    }

    private fun observeDownloads() {
        lifecycleScope.launch {
            downloadEngine.downloads.collectLatest { list ->
                activeDownloadCount = list.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
            }
        }
    }

    private fun currentTab(): BrowserTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    private fun getActiveWebView(): WebView? = webViews[activeTabId]

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(tabId: String): WebView {
        webViews[tabId]?.let { return it }
        val tab = tabs.find { it.id == tabId }
        val wv = WebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                applyUserAgent(this, tab?.isDesktopMode ?: settingsStore.settings.value.desktopModeDefault)
            }

            setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                if (!url.isNullOrBlank()) {
                    val item = downloadEngine.enqueue(url, contentDisposition, mimeType)
                    Toast.makeText(
                        this@MainActivity,
                        "Downloading ${item.fileName} -> ${item.category.folderName}/",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    updateTab(tabId) { it.copy(progress = newProgress, isLoading = newProgress in 1..99) }
                    if (tabId == activeTabId) {
                        progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                        progressBar.progress = newProgress
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUrl = request?.url?.toString()
                    if (settingsStore.settings.value.adBlockEnabled && AdBlocker.isAdUrl(reqUrl)) {
                        return AdBlocker.emptyResponse()
                    }
                    if (!reqUrl.isNullOrBlank()) {
                        val lower = reqUrl.lowercase()
                        if (lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".mkv") || lower.contains(".webm") || lower.contains(".mpd")) {
                            detectedVideoUrls[tabId] = reqUrl
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(url = url, isLoading = true) }
                        if (tabId == activeTabId && !etAddressBar.isFocused) {
                            etAddressBar.setText(url)
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    updateTab(tabId) { it.copy(url = url ?: it.url, isLoading = false, progress = 100) }
                    if (!url.isNullOrBlank() && url != HOME_URL) {
                        val pageTitle = view?.title ?: url
                        historyBookmarkStore.recordVisit(pageTitle, url)
                        val payload = extensionManager.buildInjectionPayload(url)
                        if (!payload.isNullOrBlank()) {
                            view?.evaluateJavascript(payload, null)
                        }
                    }
                }
            }
        }
        webViews[tabId] = wv
        return wv
    }

    private fun applyUserAgent(ws: WebSettings, desktop: Boolean) {
        ws.userAgentString = if (desktop) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        } else {
            "Mozilla/5.0 (Linux; Android 9; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        }
    }

    private fun loadUrlOrSearch(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        val targetUrl = when {
            trimmed.equals(HOME_URL, ignoreCase = true) -> HOME_URL
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> settingsStore.settings.value.searchEngineUrl + URLEncoder.encode(trimmed, "UTF-8")
        }

        updateTab(activeTabId) { it.copy(url = targetUrl, title = if (targetUrl == HOME_URL) "New Tab" else targetUrl) }
        renderActiveTab()
        if (targetUrl != HOME_URL) {
            val wv = getOrCreateWebView(activeTabId)
            wv.loadUrl(targetUrl)
            wv.requestFocus()
        }
    }

    private fun renderActiveTab() {
        val tab = currentTab()
        btnTabs.text = "${tabs.size}"
        etAddressBar.setText(if (tab.url == HOME_URL) "" else tab.url)

        if (tab.url == HOME_URL) {
            homePageContainer.visibility = View.VISIBLE
            webViewContainer.visibility = View.GONE
            virtualMouseView.visibility = View.GONE
            progressBar.visibility = View.GONE
        } else {
            homePageContainer.visibility = View.GONE
            webViewContainer.visibility = View.VISIBLE
            virtualMouseView.visibility = if (virtualMouseView.mouseEnabled) View.VISIBLE else View.GONE
            val wv = getOrCreateWebView(tab.id)
            if (webViewContainer.childCount != 1 || webViewContainer.getChildAt(0) !== wv) {
                webViewContainer.removeAllViews()
                (wv.parent as? ViewGroup)?.removeView(wv)
                webViewContainer.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
            virtualMouseView.post { virtualMouseView.centerCursor() }
        }
    }

    private fun updateMouseButtonStyle() {
        val tint = if (virtualMouseView.mouseEnabled) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8")
        btnMouse.setColorFilter(tint)
    }

    private fun toggleMouseMode() {
        virtualMouseView.mouseEnabled = !virtualMouseView.mouseEnabled
        updateMouseButtonStyle()
        renderActiveTab()
        Toast.makeText(this, if (virtualMouseView.mouseEnabled) "Virtual Mouse ON" else "Virtual Mouse OFF", Toast.LENGTH_SHORT).show()
    }

    private fun toggleDesktopMode() {
        val tab = currentTab()
        val next = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        getActiveWebView()?.let { wv ->
            applyUserAgent(wv.settings, next)
            if (tab.url != HOME_URL) wv.reload()
        }
        renderActiveTab()
    }

    private fun createNewTab() {
        val newTab = BrowserTab(
            url = HOME_URL,
            isDesktopMode = settingsStore.settings.value.desktopModeDefault
        )
        tabs.add(newTab)
        activeTabId = newTab.id
        renderActiveTab()
    }

    private fun switchTab(tabId: String) {
        activeTabId = tabId
        renderActiveTab()
    }

    private fun closeTab(tabId: String) {
        webViews.remove(tabId)?.apply {
            stopLoading()
            destroy()
        }
        tabs.removeAll { it.id == tabId }
        if (tabs.isEmpty()) {
            createNewTab()
        } else {
            if (activeTabId == tabId) activeTabId = tabs.last().id
            renderActiveTab()
        }
    }

    private fun releaseBackgroundWebViews() {
        val toRemove = webViews.keys.filter { it != activeTabId }
        toRemove.forEach { id ->
            webViews.remove(id)?.apply {
                stopLoading()
                destroy()
            }
            updateTab(id) { it.copy(isSuspended = true) }
        }
        Toast.makeText(this, "Freed RAM from ${toRemove.size} background tab(s)", Toast.LENGTH_SHORT).show()
    }

    private fun goBack(): Boolean {
        val tab = currentTab()
        if (tab.url == HOME_URL) return false
        val wv = getActiveWebView()
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        updateTab(tab.id) { it.copy(url = HOME_URL, title = "New Tab") }
        renderActiveTab()
        return true
    }

    private fun reloadOrStop() {
        val tab = currentTab()
        if (tab.url == HOME_URL) return
        val wv = getActiveWebView() ?: return
        if (tab.isLoading) wv.stopLoading() else wv.reload()
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) tabs[idx] = transform(tabs[idx])
    }

    private fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStoragePermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else {
            storagePermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    private fun hasInstallPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            packageManager.canRequestPackageInstalls()
        } else true
    }

    private fun openInstallUnknownAppsSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:$packageName")
            })
        }
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak website or search query...")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Voice recognizer not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBookmarksHistory() {
        val tab = currentTab()
        BrowserPanels.showBookmarksAndHistory(
            context = this,
            store = historyBookmarkStore,
            currentTitle = tab.title,
            currentUrl = tab.url,
            onNavigate = { url -> loadUrlOrSearch(url) },
            onClearCacheAndCookies = { historyBookmarkStore.clearCacheAndCookies(getActiveWebView()) }
        )
    }

    private fun openInExternalPlayer(streamUrl: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(streamUrl), "video/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(Intent.createChooser(intent, "Open Video With (VLC / MX Player)"))
        } catch (_: Exception) {
            Toast.makeText(this, "No external video player installed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun enterPiPMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } else {
            Toast.makeText(this, "Picture-in-Picture not supported on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cycleNextTab() {
        if (tabs.size <= 1) {
            btnTabs.performClick()
            return
        }
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        val next = tabs[(idx + 1) % tabs.size]
        switchTab(next.id)
        Toast.makeText(this, "Tab: ${next.title}", Toast.LENGTH_SHORT).show()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_PROG_RED -> {
                    toggleMouseMode()
                    return true
                }
                KeyEvent.KEYCODE_PROG_GREEN -> {
                    cycleNextTab()
                    return true
                }
                KeyEvent.KEYCODE_PROG_YELLOW -> {
                    BrowserPanels.showDownloadManager(this, lifecycleScope, downloadEngine)
                    return true
                }
                KeyEvent.KEYCODE_PROG_BLUE -> {
                    openBookmarksHistory()
                    return true
                }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                    getActiveWebView()?.pageUp(false)
                    return true
                }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                    getActiveWebView()?.pageDown(false)
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (goBack()) return true
                }
            }
        }

        val tab = currentTab()
        val mouseActiveOnWeb = virtualMouseView.mouseEnabled &&
            tab.url != HOME_URL &&
            (currentFocus is WebView || currentFocus?.parent is WebView)

        if (mouseActiveOnWeb && event.action == KeyEvent.ACTION_DOWN) {
            val baseSpeed = settingsStore.settings.value.mouseSpeed
            val step = baseSpeed + (event.repeatCount.coerceAtMost(8) * 3.5f)
            val wv = getActiveWebView()
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    virtualMouseView.moveBy(-step, 0f, wv)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    virtualMouseView.moveBy(step, 0f, wv)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    virtualMouseView.moveBy(0f, -step, wv)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    virtualMouseView.moveBy(0f, step, wv)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (wv != null) {
                        virtualMouseView.clickAtCursor(wv)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            val toRemove = webViews.keys.filter { it != activeTabId }
            toRemove.forEach { id ->
                webViews.remove(id)?.apply {
                    stopLoading()
                    destroy()
                }
                updateTab(id) { it.copy(isSuspended = true) }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        webViews.values.forEach { it.destroy() }
        webViews.clear()
    }
}
