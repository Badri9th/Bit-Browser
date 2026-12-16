package com.auratv.browser.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.auratv.browser.BuildConfig
import com.auratv.browser.R
import com.auratv.browser.download.DownloadManagerEngine
import com.auratv.browser.download.formatBytes
import com.auratv.browser.extensions.ExtensionManager
import com.auratv.browser.model.BrowserTab
import com.auratv.browser.model.DownloadStatus
import com.auratv.browser.model.FileCategory
import com.auratv.browser.storage.HistoryBookmarkStore
import com.auratv.browser.storage.SettingsStore
import com.auratv.browser.updater.GitHubUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

object BrowserPanels {

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun styledButton(context: Context, label: String, textColor: Int = Color.WHITE): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(textColor)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.tv_focus_bg)
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9))
        }
    }

    private fun cardContainer(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#162033"))
                cornerRadius = dp(context, 12).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#243247"))
            }
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(context, 10)
            layoutParams = lp
        }
    }

    private fun buildModernDialog(
        context: Context,
        title: String?,
        bodyView: View,
        cancelable: Boolean = true
    ): AlertDialog {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = dp(context, 16).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#26354D"))
            }
            setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 16))
        }

        val dialog = AlertDialog.Builder(context)
            .setView(wrapper)
            .setCancelable(cancelable)
            .create()

        if (!title.isNullOrBlank()) {
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(context, 10)
                layoutParams = lp
            }
            val tvTitle = TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#F8FAFC"))
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnClose = styledButton(context, "✕", Color.parseColor("#94A3B8")).apply {
                setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
                setOnClickListener { dialog.dismiss() }
            }
            header.addView(tvTitle)
            header.addView(btnClose)
            wrapper.addView(header)

            val divider = View(context).apply {
                setBackgroundColor(Color.parseColor("#1E293B"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(context, 1)
                ).apply { bottomMargin = dp(context, 12) }
            }
            wrapper.addView(divider)
        }

        wrapper.addView(bodyView)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        return dialog
    }

    fun showTabManager(
        context: Context,
        tabs: List<BrowserTab>,
        activeTabId: String,
        onNewTab: () -> Unit,
        onSelectTab: (String) -> Unit,
        onCloseTab: (String) -> Unit,
        onFreeRam: () -> Unit
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(28, 24, 28, 24)
        }

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 16
            layoutParams = lp
        }

        lateinit var dialog: AlertDialog

        val btnNew = styledButton(context, "+ New Tab", Color.parseColor("#38BDF8")).apply {
            setOnClickListener {
                dialog.dismiss()
                onNewTab()
            }
        }
        val btnRam = styledButton(context, "Free Background RAM", Color.parseColor("#34D399")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 12
            layoutParams = lp
            setOnClickListener {
                onFreeRam()
                dialog.dismiss()
            }
        }
        actionsRow.addView(btnNew)
        actionsRow.addView(btnRam)
        root.addView(actionsRow)

        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        tabs.forEach { tab ->
            val isCurrent = tab.id == activeTabId
            val card = cardContainer(context).apply {
                if (isCurrent) setBackgroundColor(Color.parseColor("#172554"))
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val infoCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(TextView(context).apply {
                text = (if (isCurrent) "● " else "") + tab.title.ifBlank { "New Tab" }
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            infoCol.addView(TextView(context).apply {
                text = (if (tab.isSuspended) "[Suspended] " else "") + tab.url
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            val btnOpen = styledButton(context, "Open", Color.parseColor("#38BDF8")).apply {
                setOnClickListener {
                    dialog.dismiss()
                    onSelectTab(tab.id)
                }
            }
            val btnClose = styledButton(context, "✕", Color.parseColor("#F87171")).apply {
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginStart = 8
                layoutParams = lp
                setOnClickListener {
                    dialog.dismiss()
                    onCloseTab(tab.id)
                }
            }
            row.addView(infoCol)
            row.addView(btnOpen)
            row.addView(btnClose)
            card.addView(row)
            listLayout.addView(card)
        }

        val scroll = ScrollView(context).apply {
            addView(listLayout)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 520)
        }
        root.addView(scroll)

        dialog = buildModernDialog(context, "Tab Manager (${tabs.size})", root)
        dialog.show()
    }

    fun showDownloadManager(
        context: Context,
        scope: CoroutineScope,
        downloadEngine: DownloadManagerEngine
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }

        val urlRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 12
            layoutParams = lp
        }
        val etUrl = EditText(context).apply {
            hint = "Paste direct file or APK URL..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.tv_focus_bg)
            setPadding(18, 14, 18, 14)
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAdd = styledButton(context, "Download", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 10
            layoutParams = lp
            setOnClickListener {
                val u = etUrl.text.toString().trim()
                if (u.isNotBlank()) {
                    downloadEngine.enqueue(u)
                    etUrl.setText("")
                }
            }
        }
        urlRow.addView(etUrl)
        urlRow.addView(btnAdd)
        root.addView(urlRow)

        var selectedCat: FileCategory? = null
        val filterRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 12
            layoutParams = lp
        }

        val listContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply {
            addView(listContainer)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 520)
        }

        fun renderList() {
            listContainer.removeAllViews()
            val all = downloadEngine.downloads.value
            val filtered = if (selectedCat == null) all else all.filter { it.category == selectedCat }
            if (filtered.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "No downloads yet. Files auto-route into Downloads/AuraTV/Music, APK, Video, Images, Documents, Archives."
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(8, 24, 8, 24)
                })
                return
            }
            filtered.forEach { item ->
                val card = cardContainer(context)
                card.addView(TextView(context).apply {
                    text = item.fileName
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                val speedTxt = if (item.status == DownloadStatus.DOWNLOADING && item.speedBytesPerSec > 0) {
                    " • ${formatBytes(item.speedBytesPerSec)}/s"
                } else ""
                card.addView(TextView(context).apply {
                    text = "${item.category.folderName}/ • ${item.status.name} • ${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}$speedTxt"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 12f
                })
                card.addView(TextView(context).apply {
                    text = "Location: ${item.destinationPath}"
                    setTextColor(Color.parseColor("#64748B"))
                    textSize = 11f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                })
                if (!item.errorMessage.isNullOrBlank()) {
                    card.addView(TextView(context).apply {
                        text = item.errorMessage
                        setTextColor(Color.parseColor("#F87171"))
                        textSize = 12f
                    })
                }
                if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                    val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        isIndeterminate = item.totalBytes <= 0
                        progress = (item.progressFraction * 100).toInt()
                        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 14)
                        lp.topMargin = 8
                        lp.bottomMargin = 8
                        layoutParams = lp
                    }
                    card.addView(pb)
                }

                val btnRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    lp.topMargin = 8
                    layoutParams = lp
                }
                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        btnRow.addView(styledButton(context, "Pause", Color.parseColor("#FBBF24")).apply {
                            setOnClickListener { downloadEngine.pause(item.id) }
                        })
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                        btnRow.addView(styledButton(context, "Resume", Color.parseColor("#34D399")).apply {
                            setOnClickListener { downloadEngine.resume(item.id) }
                        })
                    }
                    DownloadStatus.COMPLETED -> {
                        val actionLabel = if (item.category == FileCategory.APK) "Install APK" else "Open File"
                        btnRow.addView(styledButton(context, actionLabel, Color.parseColor("#38BDF8")).apply {
                            setOnClickListener {
                                downloadEngine.openFile(item.destinationPath)
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                            }
                        })
                        btnRow.addView(styledButton(context, "Show in Folder", Color.parseColor("#34D399")).apply {
                            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                            lp.marginStart = 10
                            layoutParams = lp
                            setOnClickListener {
                                downloadEngine.openFolder(item.destinationPath)
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                            }
                        })
                    }
                    DownloadStatus.CANCELLED -> {}
                }
                btnRow.addView(styledButton(context, "Delete", Color.parseColor("#F87171")).apply {
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    lp.marginStart = 10
                    layoutParams = lp
                    setOnClickListener { downloadEngine.cancelAndDelete(item.id) }
                })
                card.addView(btnRow)
                listContainer.addView(card)
            }
        }

        val categories = listOf<FileCategory?>(null) + FileCategory.entries
        categories.forEach { cat ->
            val label = cat?.folderName ?: "All"
            filterRow.addView(styledButton(context, label, Color.parseColor("#CBD5E1")).apply {
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = 6
                layoutParams = lp
                textSize = 11f
                setPadding(14, 8, 14, 8)
                setOnClickListener {
                    selectedCat = cat
                    renderList()
                }
            })
        }

        val filterScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(context, 10)
            layoutParams = lp
            addView(filterRow)
        }
        root.addView(filterScroll)
        root.addView(scroll)

        var collectJob: Job? = null
        val dialog = buildModernDialog(context, "Download Manager", root)

        dialog.setOnShowListener {
            collectJob = scope.launch {
                downloadEngine.downloads.collectLatest {
                    renderList()
                }
            }
        }
        dialog.setOnDismissListener {
            collectJob?.cancel()
        }
        dialog.show()
    }

    fun showExtensionsStore(
        context: Context,
        scope: CoroutineScope,
        extensionManager: ExtensionManager
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }

        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 12
            layoutParams = lp
        }
        val etSearch = EditText(context).apply {
            hint = "Search GreasyFork store or paste .user.js URL..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.tv_focus_bg)
            setPadding(16, 12, 16, 12)
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSearch = styledButton(context, "Search / Install", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 8
            layoutParams = lp
        }
        searchRow.addView(etSearch)
        searchRow.addView(btnSearch)
        root.addView(searchRow)

        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply {
            addView(listLayout)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 540)
        }
        root.addView(scroll)

        fun renderAll(remoteResults: List<com.auratv.browser.model.StoreScriptEntry> = emptyList()) {
            listLayout.removeAllViews()

            listLayout.addView(TextView(context).apply {
                text = "Installed Extensions (${extensionManager.installed.value.size})"
                setTextColor(Color.parseColor("#38BDF8"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 4, 0, 8)
            })
            extensionManager.installed.value.forEach { ext ->
                val card = cardContainer(context)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = "${ext.name} v${ext.version}"
                    setTextColor(Color.WHITE)
                    setTypeface(null, Typeface.BOLD)
                })
                col.addView(TextView(context).apply {
                    text = ext.description
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 12f
                    maxLines = 2
                })
                val sw = Switch(context).apply {
                    isChecked = ext.enabled
                    setOnCheckedChangeListener { _, _ -> extensionManager.toggleExtension(ext.id) }
                }
                val btnDel = styledButton(context, "✕", Color.parseColor("#F87171")).apply {
                    setOnClickListener {
                        extensionManager.removeExtension(ext.id)
                        renderAll(remoteResults)
                    }
                }
                row.addView(col)
                row.addView(sw)
                row.addView(btnDel)
                card.addView(row)
                listLayout.addView(card)
            }

            listLayout.addView(TextView(context).apply {
                text = "Curated TV Extension Store"
                setTextColor(Color.parseColor("#34D399"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 12, 0, 8)
            })
            extensionManager.builtInStore.forEach { entry ->
                val installed = extensionManager.installed.value.any { it.name == entry.name }
                val card = cardContainer(context)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = entry.name
                    setTextColor(Color.WHITE)
                    setTypeface(null, Typeface.BOLD)
                })
                col.addView(TextView(context).apply {
                    text = entry.description
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 12f
                })
                val btnAdd = styledButton(context, if (installed) "Added" else "Add", Color.parseColor("#34D399")).apply {
                    isEnabled = !installed
                    setOnClickListener {
                        extensionManager.installFromStoreEntry(entry)
                        renderAll(remoteResults)
                    }
                }
                row.addView(col)
                row.addView(btnAdd)
                card.addView(row)
                listLayout.addView(card)
            }

            if (remoteResults.isNotEmpty()) {
                listLayout.addView(TextView(context).apply {
                    text = "GreasyFork Store Results"
                    setTextColor(Color.parseColor("#FBBF24"))
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, 12, 0, 8)
                })
                remoteResults.forEach { entry ->
                    val card = cardContainer(context)
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    col.addView(TextView(context).apply {
                        text = "${entry.name} (${entry.author})"
                        setTextColor(Color.WHITE)
                        setTypeface(null, Typeface.BOLD)
                    })
                    col.addView(TextView(context).apply {
                        text = entry.description
                        setTextColor(Color.parseColor("#94A3B8"))
                        textSize = 12f
                        maxLines = 2
                    })
                    val btnInstall = styledButton(context, "Install", Color.parseColor("#38BDF8")).apply {
                        setOnClickListener {
                            scope.launch {
                                extensionManager.installFromUrl(entry.codeUrl, entry.name)
                                    .onSuccess {
                                        Toast.makeText(context, "Installed ${it.name}", Toast.LENGTH_SHORT).show()
                                        renderAll(remoteResults)
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                    }
                    row.addView(col)
                    row.addView(btnInstall)
                    card.addView(row)
                    listLayout.addView(card)
                }
            }
        }

        btnSearch.setOnClickListener {
            val q = etSearch.text.toString().trim()
            if (q.startsWith("http://") || q.startsWith("https://")) {
                scope.launch {
                    extensionManager.installFromUrl(q)
                        .onSuccess {
                            Toast.makeText(context, "Installed ${it.name}", Toast.LENGTH_SHORT).show()
                            renderAll()
                        }
                        .onFailure {
                            Toast.makeText(context, "Install failed: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            } else {
                scope.launch {
                    extensionManager.searchGreasyFork(q)
                        .onSuccess { renderAll(it) }
                        .onFailure { Toast.makeText(context, "Store error: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            }
        }

        renderAll()

        buildModernDialog(context, "Extensions & Store", root).show()
    }

    fun showSettings(
        context: Context,
        scope: CoroutineScope,
        settingsStore: SettingsStore,
        downloadEngine: DownloadManagerEngine,
        hasStoragePermission: Boolean,
        hasInstallPermission: Boolean,
        onRequestStorage: () -> Unit,
        onRequestInstallUnknown: () -> Unit,
        onOpenSetupGuide: () -> Unit
    ) {
        val current = settingsStore.settings.value
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }

        // Permissions Card
        val permCard = cardContainer(context)
        permCard.addView(TextView(context).apply {
            text = "Permissions"
            setTextColor(Color.parseColor("#38BDF8"))
            setTypeface(null, Typeface.BOLD)
            textSize = 16f
        })
        permCard.addView(TextView(context).apply {
            text = "Storage Permission: ${if (hasStoragePermission) "Granted" else "Not Granted"}"
            setTextColor(if (hasStoragePermission) Color.parseColor("#34D399") else Color.parseColor("#FBBF24"))
            setPadding(0, 6, 0, 6)
        })
        if (!hasStoragePermission) {
            permCard.addView(styledButton(context, "Grant File & Folder Permission").apply {
                setOnClickListener { onRequestStorage() }
            })
        }
        permCard.addView(TextView(context).apply {
            text = "Unknown APK Install: ${if (hasInstallPermission) "Allowed" else "Not Allowed"}"
            setTextColor(if (hasInstallPermission) Color.parseColor("#34D399") else Color.parseColor("#FBBF24"))
            setPadding(0, 10, 0, 6)
        })
        permCard.addView(styledButton(context, if (hasInstallPermission) "Unknown APK Settings" else "Allow Unknown APK Install").apply {
            setOnClickListener { onRequestInstallUnknown() }
        })
        root.addView(permCard)

        // GitHub Updater Card
        val updateCard = cardContainer(context)
        updateCard.addView(TextView(context).apply {
            text = "App Updater (v${BuildConfig.VERSION_NAME} • #${BuildConfig.VERSION_CODE})"
            setTextColor(Color.parseColor("#34D399"))
            setTypeface(null, Typeface.BOLD)
            textSize = 16f
        })
        val etVersionUrl = EditText(context).apply {
            setText(current.githubVersionJsonUrl)
            hint = "GitHub version.json raw URL"
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.tv_focus_bg)
            setPadding(16, 12, 16, 12)
            isSingleLine = true
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 8
            lp.bottomMargin = 8
            layoutParams = lp
        }
        val tvUpdateStatus = TextView(context).apply {
            text = "Tap 'Check for Updates' to fetch version.json from GitHub."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
        }
        val swBetaUpdates = Switch(context).apply {
            text = "Beta version (receive beta pre-release updates)"
            setTextColor(Color.WHITE)
            isChecked = current.betaUpdatesEnabled
            setPadding(0, 6, 0, 10)
            setOnCheckedChangeListener { _, checked ->
                settingsStore.update { it.copy(betaUpdatesEnabled = checked) }
            }
        }
        val btnCheckUpdate = styledButton(context, "Check for Updates", Color.parseColor("#38BDF8"))
        val btnDownloadUpdate = styledButton(context, "Download & Install Update", Color.parseColor("#34D399")).apply {
            visibility = View.GONE
        }

        btnCheckUpdate.setOnClickListener {
            val url = etVersionUrl.text.toString().trim()
            val includeBeta = swBetaUpdates.isChecked
            settingsStore.update { it.copy(githubVersionJsonUrl = url, betaUpdatesEnabled = includeBeta) }
            tvUpdateStatus.text = "Checking $url (${if (includeBeta) "Beta + Stable" else "Stable"})..."
            scope.launch {
                GitHubUpdater.checkForUpdate(url, includeBeta = includeBeta)
                    .onSuccess { info ->
                        val channelTag = if (info.isBeta) "[BETA] " else "[STABLE] "
                        if (info.isUpdateAvailable) {
                            tvUpdateStatus.text = "${channelTag}Update v${info.versionName} available: ${info.changelog}"
                            tvUpdateStatus.setTextColor(Color.parseColor("#34D399"))
                            btnDownloadUpdate.visibility = View.VISIBLE
                            btnDownloadUpdate.setOnClickListener {
                                downloadEngine.enqueue(info.apkUrl, suggestedName = "AuraTVBrowser-v${info.versionName}.apk")
                                Toast.makeText(context, "Downloading update v${info.versionName}...", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            tvUpdateStatus.text = "${channelTag}Already on the latest version (v${info.versionName})."
                            tvUpdateStatus.setTextColor(Color.parseColor("#94A3B8"))
                        }
                    }
                    .onFailure {
                        tvUpdateStatus.text = "Update check failed: ${it.message}"
                        tvUpdateStatus.setTextColor(Color.parseColor("#F87171"))
                    }
            }
        }

        updateCard.addView(etVersionUrl)
        updateCard.addView(swBetaUpdates)
        updateCard.addView(btnCheckUpdate)
        updateCard.addView(btnDownloadUpdate)
        updateCard.addView(tvUpdateStatus)
        root.addView(updateCard)

        // Browser & Mouse Card
        val browserCard = cardContainer(context)
        browserCard.addView(TextView(context).apply {
            text = "Browser & Virtual Mouse"
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 16f
        })
        val swAdBlock = Switch(context).apply {
            text = "Built-in Ad & Tracker Blocker"
            setTextColor(Color.WHITE)
            isChecked = current.adBlockEnabled
            setPadding(0, 12, 0, 12)
            setOnCheckedChangeListener { _, checked -> settingsStore.update { it.copy(adBlockEnabled = checked) } }
        }
        val swDesktop = Switch(context).apply {
            text = "Desktop Mode by Default"
            setTextColor(Color.WHITE)
            isChecked = current.desktopModeDefault
            setPadding(0, 12, 0, 12)
            setOnCheckedChangeListener { _, checked -> settingsStore.update { it.copy(desktopModeDefault = checked) } }
        }
        val tvSpeed = TextView(context).apply {
            text = "Virtual Mouse Speed: ${current.mouseSpeed.toInt()}"
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 4)
        }
        val seekSpeed = SeekBar(context).apply {
            max = 32
            progress = (current.mouseSpeed.toInt() - 8).coerceIn(0, 32)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val speed = (p + 8).toFloat()
                    tvSpeed.text = "Virtual Mouse Speed: ${speed.toInt()}"
                    settingsStore.update { it.copy(mouseSpeed = speed) }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        browserCard.addView(swAdBlock)
        browserCard.addView(swDesktop)
        browserCard.addView(tvSpeed)
        browserCard.addView(seekSpeed)
        browserCard.addView(styledButton(context, "Reopen Setup Guide / Tutorial", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 14
            layoutParams = lp
            setOnClickListener { onOpenSetupGuide() }
        })
        root.addView(browserCard)

        val scroll = ScrollView(context).apply {
            addView(root)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 600)
        }

        buildModernDialog(context, "Settings", scroll).show()
    }

    fun showSetupGuide(
        context: Context,
        settingsStore: SettingsStore,
        hasStoragePermission: () -> Boolean,
        hasInstallPermission: () -> Boolean,
        onRequestStorage: () -> Unit,
        onRequestInstallUnknown: () -> Unit
    ) {
        var step = 0
        val totalSteps = 4

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(28, 24, 28, 24)
        }

        val tvStepHeader = TextView(context).apply {
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        val tvTitle = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 10)
        }
        val tvBody = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 14f
            setLineSpacing(6f, 1.0f)
        }
        val actionBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 16
            layoutParams = lp
        }
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 22
            layoutParams = lp
        }

        val btnPrev = styledButton(context, "◀ Back", Color.parseColor("#CBD5E1"))
        val btnSkip = styledButton(context, "Skip", Color.parseColor("#94A3B8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 10
            layoutParams = lp
        }
        val btnNext = styledButton(context, "Next ▶", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 10
            layoutParams = lp
        }
        navRow.addView(btnPrev)
        navRow.addView(btnSkip)
        navRow.addView(btnNext)

        root.addView(tvStepHeader)
        root.addView(tvTitle)
        root.addView(tvBody)
        root.addView(actionBox)
        root.addView(navRow)

        lateinit var dialog: AlertDialog

        fun renderStep() {
            tvStepHeader.text = "STEP ${step + 1} OF $totalSteps"
            actionBox.removeAllViews()
            btnPrev.visibility = if (step > 0) View.VISIBLE else View.GONE
            btnNext.text = if (step == totalSteps - 1) "Finish Setup ✓" else "Next ▶"

            when (step) {
                0 -> {
                    tvTitle.text = "Welcome to AuraTV Browser"
                    tvBody.text = "• Lightweight Chromium engine tuned for Android 9 TVs (2GB RAM).\n" +
                        "• Virtual Mouse: Press MENU on your TV remote (or the Mouse button in the top bar) to show/hide the cursor.\n" +
                        "• Use D-Pad arrows to move the pointer (hold to accelerate), and press OK / Center to click."
                }
                1 -> {
                    tvTitle.text = "Step 2: Grant Storage & APK Install Permissions"
                    tvBody.text = "To save downloads into Music, APK, Video, and Documents folders—and install APK updates directly—please enable both permissions:"
                    val storageOk = hasStoragePermission()
                    val installOk = hasInstallPermission()

                    actionBox.addView(TextView(context).apply {
                        text = "Storage Permission: ${if (storageOk) "Granted ✓" else "Not Granted"}"
                        setTextColor(if (storageOk) Color.parseColor("#34D399") else Color.parseColor("#FBBF24"))
                        setPadding(0, 4, 0, 6)
                    })
                    if (!storageOk) {
                        actionBox.addView(styledButton(context, "Grant File & Folder Permission", Color.parseColor("#38BDF8")).apply {
                            setOnClickListener { onRequestStorage() }
                        })
                    }

                    actionBox.addView(TextView(context).apply {
                        text = "Unknown APK Install: ${if (installOk) "Allowed ✓" else "Not Allowed"}"
                        setTextColor(if (installOk) Color.parseColor("#34D399") else Color.parseColor("#FBBF24"))
                        setPadding(0, 12, 0, 6)
                    })
                    actionBox.addView(styledButton(context, if (installOk) "Unknown APK Settings" else "Allow Unknown APK Install", Color.parseColor("#34D399")).apply {
                        setOnClickListener { onRequestInstallUnknown() }
                    })
                }
                2 -> {
                    tvTitle.text = "Step 3: Smart Downloads & Extension Store"
                    tvBody.text = "• Resumable Download Manager: Pause, Resume, Retry, and auto-sort files into Downloads/AuraTV/Music, APK, Video, Images, Documents, and Archives.\n" +
                        "• Completed files include 'Install APK' / 'Open File' and 'Show in Folder'.\n" +
                        "• Extension Store (Ext): Install curated TV extensions (YouTube Ad Skipper, Dark Mode, TV Focus Ring) or search GreasyFork."
                }
                3 -> {
                    tvTitle.text = "Step 4: Tab RAM Saver & GitHub Updates"
                    tvBody.text = "• Tab Manager: Switch tabs anytime and use 'Free Background RAM' to keep your 2GB TV smooth.\n" +
                        "• Updates: Go to Settings -> Check for Updates (using your GitHub version.json).\n" +
                        "• You can reopen this tutorial anytime from Settings -> Reopen Setup Guide / Tutorial."
                }
            }
        }

        btnPrev.setOnClickListener {
            if (step > 0) {
                step--
                renderStep()
            }
        }
        btnSkip.setOnClickListener {
            settingsStore.update { it.copy(hasCompletedSetup = true) }
            dialog.dismiss()
        }
        btnNext.setOnClickListener {
            if (step < totalSteps - 1) {
                step++
                renderStep()
            } else {
                settingsStore.update { it.copy(hasCompletedSetup = true) }
                dialog.dismiss()
            }
        }

        renderStep()

        dialog = buildModernDialog(context, "AuraTV Setup Guide", root, cancelable = false)
        dialog.show()
    }

    fun showBookmarksAndHistory(
        context: Context,
        store: HistoryBookmarkStore,
        currentTitle: String,
        currentUrl: String,
        onNavigate: (String) -> Unit,
        onClearCacheAndCookies: () -> Unit
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 12
            layoutParams = lp
        }

        lateinit var dialog: AlertDialog
        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun render() {
            listLayout.removeAllViews()
            listLayout.addView(TextView(context).apply {
                text = "Bookmarks (${store.bookmarks.value.size})"
                setTextColor(Color.parseColor("#FBBF24"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 4, 0, 8)
            })
            if (store.bookmarks.value.isEmpty()) {
                listLayout.addView(TextView(context).apply {
                    text = "No bookmarks yet."
                    setTextColor(Color.parseColor("#64748B"))
                    setPadding(0, 0, 0, 10)
                })
            } else {
                store.bookmarks.value.forEach { bm ->
                    val card = cardContainer(context)
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    col.addView(TextView(context).apply {
                        text = bm.title
                        setTextColor(Color.WHITE)
                        setTypeface(null, Typeface.BOLD)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    col.addView(TextView(context).apply {
                        text = bm.url
                        setTextColor(Color.parseColor("#94A3B8"))
                        textSize = 12f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    row.addView(col)
                    row.addView(styledButton(context, "Open", Color.parseColor("#38BDF8")).apply {
                        setOnClickListener {
                            dialog.dismiss()
                            onNavigate(bm.url)
                        }
                    })
                    row.addView(styledButton(context, "✕", Color.parseColor("#F87171")).apply {
                        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        lp.marginStart = 6
                        layoutParams = lp
                        setOnClickListener {
                            store.removeBookmark(bm.id)
                            render()
                        }
                    })
                    card.addView(row)
                    listLayout.addView(card)
                }
            }

            listLayout.addView(TextView(context).apply {
                text = "History (${store.history.value.size})"
                setTextColor(Color.parseColor("#38BDF8"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 12, 0, 8)
            })
            store.history.value.take(30).forEach { h ->
                val card = cardContainer(context)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = h.title
                    setTextColor(Color.WHITE)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                col.addView(TextView(context).apply {
                    text = h.url
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(col)
                row.addView(styledButton(context, "Go", Color.parseColor("#34D399")).apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onNavigate(h.url)
                    }
                })
                card.addView(row)
                listLayout.addView(card)
            }
        }

        actionRow.addView(styledButton(context, "+ Bookmark Page", Color.parseColor("#FBBF24")).apply {
            setOnClickListener {
                store.addBookmark(currentTitle, currentUrl)
                render()
            }
        })
        actionRow.addView(styledButton(context, "Clear History", Color.parseColor("#F87171")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 8
            layoutParams = lp
            setOnClickListener {
                store.clearHistory()
                render()
            }
        })
        actionRow.addView(styledButton(context, "Clear Cache/Cookies", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 8
            layoutParams = lp
            setOnClickListener {
                onClearCacheAndCookies()
                Toast.makeText(context, "Cleared WebView cache & cookies (freed RAM)", Toast.LENGTH_SHORT).show()
            }
        })

        val scroll = ScrollView(context).apply {
            addView(listLayout)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 520)
        }
        root.addView(actionRow)
        root.addView(scroll)

        render()

        dialog = buildModernDialog(context, "Bookmarks, History & Cache", root)
        dialog.show()
    }

    fun showVideoPlayerOptions(
        context: Context,
        detectedVideoUrl: String?,
        onOpenExternalPlayer: (String) -> Unit,
        onEnterPiP: () -> Unit
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }
        val etStream = EditText(context).apply {
            setText(detectedVideoUrl ?: "")
            hint = "Detected video URL (or paste .mp4 / .m3u8 stream)..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setBackgroundResource(R.drawable.tv_focus_bg)
            setPadding(16, 12, 16, 12)
            isSingleLine = true
        }
        root.addView(etStream)

        lateinit var dialog: AlertDialog
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 14
            layoutParams = lp
        }
        btnRow.addView(styledButton(context, "Open in VLC / MX Player", Color.parseColor("#34D399")).apply {
            setOnClickListener {
                val u = etStream.text.toString().trim()
                if (u.isBlank()) {
                    Toast.makeText(context, "No video stream detected yet — play a video first or paste URL", Toast.LENGTH_SHORT).show()
                } else {
                    dialog.dismiss()
                    onOpenExternalPlayer(u)
                }
            }
        })
        btnRow.addView(styledButton(context, "Picture-in-Picture (PiP)", Color.parseColor("#38BDF8")).apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = 10
            layoutParams = lp
            setOnClickListener {
                dialog.dismiss()
                onEnterPiP()
            }
        })
        root.addView(btnRow)

        dialog = buildModernDialog(context, "External Video Player & PiP", root)
        dialog.show()
    }

    fun showQuickMenu(
        context: Context,
        anchorView: View,
        isDesktopMode: Boolean,
        activeDownloadsCount: Int,
        onForward: () -> Unit,
        onDownloads: () -> Unit,
        onBookmarks: () -> Unit,
        onExtensions: () -> Unit,
        onToggleDesktop: () -> Unit,
        onAddShortcut: () -> Unit,
        onVideoPlayer: () -> Unit,
        onSettings: () -> Unit
    ) {
        val menuContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = dp(context, 14).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#26354D"))
            }
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
        }

        val popup = PopupWindow(
            menuContainer,
            dp(context, 250),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = dp(context, 12).toFloat()
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        fun addMenuItem(label: String, accentColor: Int, onClick: () -> Unit) {
            val item = TextView(context).apply {
                text = label
                setTextColor(accentColor)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.tv_focus_bg)
                isClickable = true
                isFocusable = true
                setPadding(dp(context, 14), dp(context, 11), dp(context, 14), dp(context, 11))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 4) }
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            }
            menuContainer.addView(item)
        }

        val dlLabel = if (activeDownloadsCount > 0) "⬇  Downloads ($activeDownloadsCount)" else "⬇  Downloads"
        val desktopLabel = if (isDesktopMode) "🖥  Desktop Mode: ON" else "📱  Desktop Mode: OFF"

        addMenuItem("▶  Forward", Color.parseColor("#E2E8F0"), onForward)
        addMenuItem(dlLabel, Color.parseColor("#38BDF8"), onDownloads)
        addMenuItem("★  Bookmarks & History", Color.parseColor("#FBBF24"), onBookmarks)
        addMenuItem("🧩  Extensions Store", Color.parseColor("#A78BFA"), onExtensions)
        addMenuItem("🎬  Video Player / PiP", Color.parseColor("#34D399"), onVideoPlayer)
        addMenuItem("＋  Add Shortcut", Color.parseColor("#FBBF24"), onAddShortcut)
        addMenuItem(desktopLabel, Color.parseColor("#34D399"), onToggleDesktop)
        addMenuItem("⚙  Settings & Updates", Color.parseColor("#38BDF8"), onSettings)

        popup.showAsDropDown(anchorView, -dp(context, 210), dp(context, 6))
    }
}
