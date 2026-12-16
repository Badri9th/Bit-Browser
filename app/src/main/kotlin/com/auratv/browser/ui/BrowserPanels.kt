package com.auratv.browser.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.auratv.browser.BuildConfig
import com.auratv.browser.R
import com.auratv.browser.download.DownloadManagerEngine
import com.auratv.browser.download.formatBytes
import com.auratv.browser.extensions.ExtensionManager
import com.auratv.browser.model.BrowserTab
import com.auratv.browser.model.DownloadStatus
import com.auratv.browser.model.FileCategory
import com.auratv.browser.model.StoreScriptEntry
import com.auratv.browser.storage.HistoryBookmarkStore
import com.auratv.browser.storage.SettingsStore
import com.auratv.browser.updater.GitHubUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

object BrowserPanels {

    private val BG_SURFACE = Color.parseColor("#0D1526")
    private val BG_CARD = Color.parseColor("#141F35")
    private val BG_CARD_ACTIVE = Color.parseColor("#162847")
    private val BORDER_SUBTLE = Color.parseColor("#24344F")
    private val BORDER_ACTIVE = Color.parseColor("#38BDF8")
    private val TEXT_PRIMARY = Color.parseColor("#F8FAFC")
    private val TEXT_SECONDARY = Color.parseColor("#94A3B8")
    private val TEXT_MUTED = Color.parseColor("#64748B")
    private val ACCENT_CYAN = Color.parseColor("#38BDF8")
    private val ACCENT_GREEN = Color.parseColor("#10B981")
    private val ACCENT_AMBER = Color.parseColor("#F59E0B")
    private val ACCENT_PURPLE = Color.parseColor("#A78BFA")
    private val ACCENT_ROSE = Color.parseColor("#FB7185")

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun pillDrawable(fill: Int, stroke: Int = Color.TRANSPARENT, radiusDp: Int = 10, context: Context): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (stroke != Color.TRANSPARENT) {
                setStroke(dp(context, 1), stroke)
            }
        }
    }

    private fun actionPill(
        context: Context,
        label: String,
        textColor: Int = TEXT_PRIMARY,
        fillColor: Int = Color.parseColor("#1A2742"),
        strokeColor: Int = Color.parseColor("#2C3E5E")
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(textColor)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = pillDrawable(fillColor, strokeColor, 10, context)
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9))
        }
    }

    private fun statusBadge(context: Context, text: String, accentColor: Int): TextView {
        val bg = Color.argb(42, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        val border = Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        return TextView(context).apply {
            this.text = text
            setTextColor(accentColor)
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            background = pillDrawable(bg, border, 20, context)
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
        }
    }

    private fun iconBadge(context: Context, iconRes: Int, accentColor: Int, sizeDp: Int = 36): FrameLayout {
        val bg = Color.argb(38, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        return FrameLayoutBadge(context, iconRes, accentColor, bg, sizeDp)
    }

    private fun FrameLayoutBadge(
        context: Context,
        iconRes: Int,
        tintColor: Int,
        bgColor: Int,
        sizeDp: Int
    ): android.widget.FrameLayout {
        return android.widget.FrameLayout(context).apply {
            val px = dp(context, sizeDp)
            layoutParams = LinearLayout.LayoutParams(px, px)
            background = pillDrawable(bgColor, Color.TRANSPARENT, 10, context)
            addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(tintColor)
                val iconPx = dp(context, (sizeDp * 0.54f).toInt())
                layoutParams = android.widget.FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
            })
        }
    }

    private fun glassCard(context: Context, highlighted: Boolean = false): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillDrawable(
                fill = if (highlighted) BG_CARD_ACTIVE else BG_CARD,
                stroke = if (highlighted) BORDER_ACTIVE else BORDER_SUBTLE,
                radiusDp = 14,
                context = context
            )
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
    }

    private fun styledInput(context: Context, hintText: String, initialText: String = ""): EditText {
        return EditText(context).apply {
            if (initialText.isNotEmpty()) setText(initialText)
            hint = hintText
            setTextColor(TEXT_PRIMARY)
            setHintTextColor(TEXT_MUTED)
            textSize = 13.5f
            background = pillDrawable(Color.parseColor("#0A101E"), BORDER_SUBTLE, 12, context)
            setPadding(dp(context, 14), dp(context, 11), dp(context, 14), dp(context, 11))
            isSingleLine = true
        }
    }

    private fun styledSwitch(context: Context, label: String, subtitle: String?, checked: Boolean, onChanged: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 10)
            }
        }
        textCol.addView(TextView(context).apply {
            text = label
            setTextColor(TEXT_PRIMARY)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        })
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(TEXT_SECONDARY)
                textSize = 11.5f
            })
        }
        val sw = SwitchCompat(context).apply {
            isChecked = checked
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(ACCENT_CYAN, Color.parseColor("#94A3B8"))
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.parseColor("#1D4E6E"), Color.parseColor("#1E293B"))
            )
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        row.addView(textCol)
        row.addView(sw)
        return row
    }

    private fun emptyStateView(context: Context, iconRes: Int, accent: Int, title: String, subtitle: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(context, 24), dp(context, 36), dp(context, 24), dp(context, 36))
            addView(iconBadge(context, iconRes, accent, 52))
            addView(TextView(context).apply {
                text = title
                setTextColor(TEXT_PRIMARY)
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, dp(context, 12), 0, dp(context, 4))
            })
            addView(TextView(context).apply {
                text = subtitle
                setTextColor(TEXT_SECONDARY)
                textSize = 12.5f
                gravity = Gravity.CENTER
            })
        }
    }

    private fun segmentedTabs(
        context: Context,
        labels: List<String>,
        selectedIndex: Int,
        onSelect: (Int) -> Unit
    ): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pillDrawable(Color.parseColor("#0A101E"), BORDER_SUBTLE, 12, context)
            setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 12) }
        }
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val tabBtn = TextView(context).apply {
                text = label
                setTextColor(if (selected) TEXT_PRIMARY else TEXT_SECONDARY)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                background = if (selected) pillDrawable(Color.parseColor("#1D3354"), ACCENT_CYAN, 9, context) else null
                setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onSelect(idx) }
            }
            bar.addView(tabBtn)
        }
        return bar
    }

    private fun buildSheetDialog(
        context: Context,
        title: String,
        subtitle: String,
        iconRes: Int,
        accentColor: Int,
        bodyView: View,
        cancelable: Boolean = true
    ): Dialog {
        val dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setCancelable(cancelable)
        }

        val shell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillDrawable(BG_SURFACE, BORDER_SUBTLE, 20, context)
            setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 18))
        }

        // Modern Header with Icon Badge + Title/Subtitle + Close Pill
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 12) }
        }
        header.addView(iconBadge(context, iconRes, accentColor, 40))

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 12)
                marginEnd = dp(context, 8)
            }
        }
        titleCol.addView(TextView(context).apply {
            text = title
            setTextColor(TEXT_PRIMARY)
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        titleCol.addView(TextView(context).apply {
            text = subtitle
            setTextColor(TEXT_SECONDARY)
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        header.addView(titleCol)

        if (cancelable) {
            header.addView(actionPill(context, "✕", TEXT_SECONDARY, Color.parseColor("#162136"), BORDER_SUBTLE).apply {
                setPadding(dp(context, 12), dp(context, 7), dp(context, 12), dp(context, 7))
                setOnClickListener { dialog.dismiss() }
            })
        }
        shell.addView(header)

        // Subtle Hairline Divider
        shell.addView(View(context).apply {
            setBackgroundColor(Color.parseColor("#1D2A42"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            ).apply { bottomMargin = dp(context, 14) }
        })

        shell.addView(bodyView)
        dialog.setContentView(shell)

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.76f)
            val dm = context.resources.displayMetrics
            val maxW = dp(context, 620)
            val targetW = minOf((dm.widthPixels * 0.93f).toInt(), maxW)
            setLayout(targetW, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        return dialog
    }

    private fun boundedScroll(context: Context, child: View, maxHeightDp: Int = 410): ScrollView {
        val dm = context.resources.displayMetrics
        val maxH = minOf(dp(context, maxHeightDp), (dm.heightPixels * 0.58f).toInt())
        return ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(child)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH)
        }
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
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        lateinit var dialog: Dialog

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 12) }
        }
        actionsRow.addView(actionPill(context, "＋  New Tab", ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 6)
            }
            setOnClickListener {
                dialog.dismiss()
                onNewTab()
            }
        })
        actionsRow.addView(actionPill(context, "⚡ Free Background RAM", ACCENT_GREEN, Color.parseColor("#0D332B"), ACCENT_GREEN).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 6)
            }
            setOnClickListener {
                onFreeRam()
                dialog.dismiss()
            }
        })
        root.addView(actionsRow)

        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        tabs.forEachIndexed { idx, tab ->
            val isCurrent = tab.id == activeTabId
            val card = glassCard(context, highlighted = isCurrent)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val numBadge = TextView(context).apply {
                text = "${idx + 1}"
                setTextColor(if (isCurrent) ACCENT_CYAN else TEXT_SECONDARY)
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                background = pillDrawable(
                    Color.parseColor(if (isCurrent) "#0E3554" else "#1D2A42"),
                    if (isCurrent) ACCENT_CYAN else Color.TRANSPARENT,
                    9,
                    context
                )
                layoutParams = LinearLayout.LayoutParams(dp(context, 32), dp(context, 32)).apply {
                    marginEnd = dp(context, 10)
                }
            }
            val infoCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(context, 8)
                }
            }
            val titleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(context).apply {
                text = tab.title.ifBlank { "New Tab" }
                setTextColor(TEXT_PRIMARY)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (isCurrent) {
                titleRow.addView(statusBadge(context, "ACTIVE", ACCENT_CYAN))
            } else if (tab.isSuspended) {
                titleRow.addView(statusBadge(context, "SAVED RAM", ACCENT_GREEN))
            }
            infoCol.addView(titleRow)
            infoCol.addView(TextView(context).apply {
                text = tab.url
                setTextColor(TEXT_SECONDARY)
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
            })

            row.addView(numBadge)
            row.addView(infoCol)
            if (!isCurrent) {
                row.addView(actionPill(context, "Switch", ACCENT_CYAN).apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onSelectTab(tab.id)
                    }
                })
            }
            row.addView(actionPill(context, "✕", ACCENT_ROSE, Color.parseColor("#2A1622"), Color.parseColor("#542334")).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(context, 6) }
                setOnClickListener {
                    dialog.dismiss()
                    onCloseTab(tab.id)
                }
            })
            card.addView(row)
            listLayout.addView(card)
        }

        root.addView(boundedScroll(context, listLayout, 360))
        dialog = buildSheetDialog(
            context = context,
            title = "Tab Manager (${tabs.size})",
            subtitle = "Switch tabs or free background RAM on 2GB TVs",
            iconRes = R.drawable.ic_globe,
            accentColor = ACCENT_CYAN,
            bodyView = root
        )
        dialog.show()
    }

    fun showDownloadManager(
        context: Context,
        scope: CoroutineScope,
        downloadEngine: DownloadManagerEngine
    ) {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val urlRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        val etUrl = styledInput(context, "Paste direct file or APK URL...").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAdd = actionPill(context, "⬇ Fetch", ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(context, 8) }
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
        val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val listContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun renderFilters() {
            filterRow.removeAllViews()
            val categories = listOf<FileCategory?>(null) + FileCategory.entries
            categories.forEach { cat ->
                val active = selectedCat == cat
                val label = cat?.folderName ?: "All"
                filterRow.addView(
                    actionPill(
                        context = context,
                        label = label,
                        textColor = if (active) TEXT_PRIMARY else TEXT_SECONDARY,
                        fillColor = if (active) Color.parseColor("#133A59") else Color.parseColor("#121B2E"),
                        strokeColor = if (active) ACCENT_CYAN else BORDER_SUBTLE
                    ).apply {
                        textSize = 11.5f
                        setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(context, 6) }
                        setOnClickListener {
                            selectedCat = cat
                            renderFilters()
                            // Trigger re-render below via tag
                            (listContainer.tag as? (() -> Unit))?.invoke()
                        }
                    }
                )
            }
        }

        fun renderList() {
            listContainer.removeAllViews()
            val all = downloadEngine.downloads.value
            val filtered = if (selectedCat == null) all else all.filter { it.category == selectedCat }
            if (filtered.isEmpty()) {
                listContainer.addView(
                    emptyStateView(
                        context = context,
                        iconRes = R.drawable.ic_download,
                        accent = ACCENT_CYAN,
                        title = "No Downloads Yet",
                        subtitle = "Multi-thread 4–8x Range downloads auto-sort into Downloads/AuraTV/Music, APK, Video, Images & Docs."
                    )
                )
                return
            }
            filtered.forEach { item ->
                val card = glassCard(context, highlighted = item.status == DownloadStatus.DOWNLOADING)
                val topRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val titleCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(context, 8)
                    }
                }
                titleCol.addView(TextView(context).apply {
                    text = item.fileName
                    setTextColor(TEXT_PRIMARY)
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                val speedTxt = if (item.status == DownloadStatus.DOWNLOADING && item.speedBytesPerSec > 0) {
                    " • ${formatBytes(item.speedBytesPerSec)}/s"
                } else ""
                titleCol.addView(TextView(context).apply {
                    text = "${item.category.folderName}/  •  ${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}$speedTxt"
                    setTextColor(TEXT_SECONDARY)
                    textSize = 11.5f
                })
                val statusColor = when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> ACCENT_CYAN
                    DownloadStatus.PAUSED -> ACCENT_AMBER
                    DownloadStatus.COMPLETED -> ACCENT_GREEN
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> ACCENT_ROSE
                }
                topRow.addView(titleCol)
                topRow.addView(statusBadge(context, item.status.name, statusColor))
                card.addView(topRow)

                card.addView(TextView(context).apply {
                    text = item.destinationPath
                    setTextColor(TEXT_MUTED)
                    textSize = 10.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                    setPadding(0, dp(context, 4), 0, 0)
                })

                if (!item.errorMessage.isNullOrBlank()) {
                    card.addView(TextView(context).apply {
                        text = item.errorMessage
                        setTextColor(ACCENT_ROSE)
                        textSize = 11.5f
                        setPadding(0, dp(context, 4), 0, 0)
                    })
                }

                if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                    card.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        isIndeterminate = item.totalBytes <= 0
                        progress = (item.progressFraction * 100).toInt()
                        progressDrawable = ContextCompat.getDrawable(context, R.drawable.seekbar_track)
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 8)).apply {
                            topMargin = dp(context, 8)
                            bottomMargin = dp(context, 4)
                        }
                    })
                }

                val btnRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(context, 10) }
                }
                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        btnRow.addView(actionPill(context, "⏸ Pause", ACCENT_AMBER).apply {
                            setOnClickListener { downloadEngine.pause(item.id) }
                        })
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                        btnRow.addView(actionPill(context, "▶ Resume", ACCENT_GREEN).apply {
                            setOnClickListener { downloadEngine.resume(item.id) }
                        })
                    }
                    DownloadStatus.COMPLETED -> {
                        val actionLabel = if (item.category == FileCategory.APK) "📦 Install APK" else "📂 Open"
                        btnRow.addView(actionPill(context, actionLabel, ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN).apply {
                            setOnClickListener {
                                downloadEngine.openFile(item.destinationPath)
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                            }
                        })
                        btnRow.addView(actionPill(context, "📁 Show in Folder", ACCENT_GREEN).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(context, 8) }
                            setOnClickListener {
                                downloadEngine.openFolder(item.destinationPath)
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                            }
                        })
                    }
                    DownloadStatus.CANCELLED -> {}
                }
                btnRow.addView(actionPill(context, "Delete", ACCENT_ROSE, Color.parseColor("#2A1622"), Color.parseColor("#542334")).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(context, 8) }
                    setOnClickListener { downloadEngine.cancelAndDelete(item.id) }
                })
                card.addView(btnRow)
                listContainer.addView(card)
            }
        }

        listContainer.tag = { renderList() }
        renderFilters()

        root.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 10)
            }
            addView(filterRow)
        })
        root.addView(boundedScroll(context, listContainer, 360))

        var collectJob: Job? = null
        val dialog = buildSheetDialog(
            context = context,
            title = "Download Manager",
            subtitle = "Multi-thread Range downloader • Auto-sorted folders",
            iconRes = R.drawable.ic_download,
            accentColor = ACCENT_CYAN,
            bodyView = root
        )
        dialog.setOnShowListener {
            collectJob = scope.launch {
                downloadEngine.downloads.collectLatest { renderList() }
            }
        }
        dialog.setOnDismissListener { collectJob?.cancel() }
        dialog.show()
    }

    fun showExtensionsStore(
        context: Context,
        scope: CoroutineScope,
        extensionManager: ExtensionManager
    ) {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var activeTab = 0 // 0 = Installed, 1 = Extension Store
        var remoteResults: List<StoreScriptEntry> = emptyList()

        val segContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        val etSearch = styledInput(context, "Search GreasyFork or paste .user.js URL...").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSearch = actionPill(context, "Search", ACCENT_PURPLE, Color.parseColor("#241B46"), ACCENT_PURPLE).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(context, 8) }
        }
        searchRow.addView(etSearch)
        searchRow.addView(btnSearch)

        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun renderTabsAndList() {
            segContainer.removeAllViews()
            segContainer.addView(
                segmentedTabs(
                    context = context,
                    labels = listOf("Installed (${extensionManager.installed.value.size})", "Extension Store"),
                    selectedIndex = activeTab
                ) { next ->
                    activeTab = next
                    renderTabsAndList()
                }
            )
            btnSearch.text = if (activeTab == 0) "Install URL" else "Search"
            etSearch.hint = if (activeTab == 0) "Paste .user.js URL to install..." else "Search GreasyFork store (e.g. youtube, dark)..."

            listLayout.removeAllViews()
            if (activeTab == 0) {
                val installed = extensionManager.installed.value
                if (installed.isEmpty()) {
                    listLayout.addView(
                        emptyStateView(
                            context,
                            R.drawable.ic_extension,
                            ACCENT_PURPLE,
                            "No Extensions Installed",
                            "Switch to Extension Store to add curated TV scripts or search GreasyFork."
                        )
                    )
                } else {
                    installed.forEach { ext ->
                        val card = glassCard(context, highlighted = ext.enabled)
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val col = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = dp(context, 8)
                            }
                        }
                        val titleRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        titleRow.addView(TextView(context).apply {
                            text = ext.name
                            setTextColor(TEXT_PRIMARY)
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        titleRow.addView(statusBadge(context, "v${ext.version}", ACCENT_PURPLE))
                        col.addView(titleRow)
                        col.addView(TextView(context).apply {
                            text = ext.description
                            setTextColor(TEXT_SECONDARY)
                            textSize = 11.5f
                            maxLines = 2
                        })

                        val sw = SwitchCompat(context).apply {
                            isChecked = ext.enabled
                            thumbTintList = ColorStateList(
                                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                                intArrayOf(ACCENT_PURPLE, Color.parseColor("#94A3B8"))
                            )
                            trackTintList = ColorStateList(
                                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                                intArrayOf(Color.parseColor("#352766"), Color.parseColor("#1E293B"))
                            )
                            setOnCheckedChangeListener { _, _ -> extensionManager.toggleExtension(ext.id) }
                        }
                        val btnDel = actionPill(context, "✕", ACCENT_ROSE, Color.parseColor("#2A1622"), Color.parseColor("#542334")).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(context, 6) }
                            setOnClickListener {
                                extensionManager.removeExtension(ext.id)
                                renderTabsAndList()
                            }
                        }
                        row.addView(col)
                        row.addView(sw)
                        row.addView(btnDel)
                        card.addView(row)
                        listLayout.addView(card)
                    }
                }
            } else {
                listLayout.addView(TextView(context).apply {
                    text = "CURATED TV EXTENSIONS"
                    setTextColor(ACCENT_GREEN)
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, 0, 0, dp(context, 8))
                })
                extensionManager.builtInStore.forEach { entry ->
                    val installed = extensionManager.installed.value.any { it.name == entry.name }
                    val card = glassCard(context)
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(context, 8)
                        }
                    }
                    col.addView(TextView(context).apply {
                        text = entry.name
                        setTextColor(TEXT_PRIMARY)
                        textSize = 14f
                        setTypeface(null, Typeface.BOLD)
                    })
                    col.addView(TextView(context).apply {
                        text = entry.description
                        setTextColor(TEXT_SECONDARY)
                        textSize = 11.5f
                        maxLines = 2
                    })
                    val btnAdd = actionPill(
                        context = context,
                        label = if (installed) "Added ✓" else "+ Add",
                        textColor = if (installed) TEXT_SECONDARY else ACCENT_GREEN,
                        fillColor = if (installed) Color.parseColor("#162136") else Color.parseColor("#0D332B"),
                        strokeColor = if (installed) BORDER_SUBTLE else ACCENT_GREEN
                    ).apply {
                        isEnabled = !installed
                        setOnClickListener {
                            extensionManager.installFromStoreEntry(entry)
                            renderTabsAndList()
                        }
                    }
                    row.addView(col)
                    row.addView(btnAdd)
                    card.addView(row)
                    listLayout.addView(card)
                }

                if (remoteResults.isNotEmpty()) {
                    listLayout.addView(TextView(context).apply {
                        text = "GREASYFORK RESULTS"
                        setTextColor(ACCENT_AMBER)
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, dp(context, 8), 0, dp(context, 8))
                    })
                    remoteResults.forEach { entry ->
                        val card = glassCard(context)
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val col = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = dp(context, 8)
                            }
                        }
                        col.addView(TextView(context).apply {
                            text = "${entry.name} • ${entry.author}"
                            setTextColor(TEXT_PRIMARY)
                            textSize = 13.5f
                            setTypeface(null, Typeface.BOLD)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        col.addView(TextView(context).apply {
                            text = entry.description
                            setTextColor(TEXT_SECONDARY)
                            textSize = 11.5f
                            maxLines = 2
                        })
                        val btnInstall = actionPill(context, "Install", ACCENT_CYAN).apply {
                            setOnClickListener {
                                scope.launch {
                                    extensionManager.installFromUrl(entry.codeUrl, entry.name)
                                        .onSuccess {
                                            Toast.makeText(context, "Installed ${it.name}", Toast.LENGTH_SHORT).show()
                                            renderTabsAndList()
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
        }

        btnSearch.setOnClickListener {
            val q = etSearch.text.toString().trim()
            if (q.startsWith("http://") || q.startsWith("https://")) {
                scope.launch {
                    extensionManager.installFromUrl(q)
                        .onSuccess {
                            Toast.makeText(context, "Installed ${it.name}", Toast.LENGTH_SHORT).show()
                            etSearch.setText("")
                            renderTabsAndList()
                        }
                        .onFailure {
                            Toast.makeText(context, "Install failed: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            } else {
                activeTab = 1
                scope.launch {
                    extensionManager.searchGreasyFork(q)
                        .onSuccess {
                            remoteResults = it
                            renderTabsAndList()
                        }
                        .onFailure { Toast.makeText(context, "Store error: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            }
        }

        renderTabsAndList()
        root.addView(segContainer)
        root.addView(searchRow)
        root.addView(boundedScroll(context, listLayout, 330))

        buildSheetDialog(
            context = context,
            title = "Extensions & Userscript Store",
            subtitle = "Curated TV extensions + GreasyFork .user.js installer",
            iconRes = R.drawable.ic_extension,
            accentColor = ACCENT_PURPLE,
            bodyView = root
        ).show()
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
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // 1. Permissions Card
        val permCard = glassCard(context)
        val permHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 10)
            }
        }
        permHeader.addView(iconBadge(context, R.drawable.ic_shield, ACCENT_CYAN, 32))
        permHeader.addView(TextView(context).apply {
            text = "Permissions & Security"
            setTextColor(TEXT_PRIMARY)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 10), 0, 0, 0)
        })
        permCard.addView(permHeader)

        fun addPermRow(name: String, granted: Boolean, btnLabel: String, onClick: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(context, 4), 0, dp(context, 6))
            }
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(context).apply {
                text = name
                setTextColor(TEXT_PRIMARY)
                textSize = 13.5f
            })
            row.addView(col)
            row.addView(statusBadge(context, if (granted) "GRANTED" else "REQUIRED", if (granted) ACCENT_GREEN else ACCENT_AMBER))
            row.addView(actionPill(context, btnLabel, ACCENT_CYAN).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(context, 8) }
                setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                setOnClickListener { onClick() }
            })
            permCard.addView(row)
        }

        addPermRow("File & Folder Storage", hasStoragePermission, if (hasStoragePermission) "Manage" else "Grant", onRequestStorage)
        addPermRow("Unknown APK Install", hasInstallPermission, if (hasInstallPermission) "Settings" else "Allow", onRequestInstallUnknown)
        root.addView(permCard)

        // 2. GitHub App Updater Card
        val updateCard = glassCard(context)
        val updHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 8)
            }
        }
        updHeader.addView(iconBadge(context, R.drawable.ic_download, ACCENT_GREEN, 32))
        updHeader.addView(TextView(context).apply {
            text = "App Updater"
            setTextColor(TEXT_PRIMARY)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 10)
            }
        })
        updHeader.addView(statusBadge(context, "v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})", ACCENT_GREEN))
        updateCard.addView(updHeader)

        val etVersionUrl = styledInput(context, "GitHub version.json raw URL", current.githubVersionJsonUrl).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 8)
            }
        }
        var betaEnabled = current.betaUpdatesEnabled
        val swBetaRow = styledSwitch(
            context = context,
            label = "Beta Version Channel",
            subtitle = "Receive early beta pre-release updates when checking",
            checked = betaEnabled
        ) { checked ->
            betaEnabled = checked
            settingsStore.update { it.copy(betaUpdatesEnabled = checked) }
        }
        val tvUpdateStatus = TextView(context).apply {
            text = "Tap Check for Updates to fetch version.json from GitHub."
            setTextColor(TEXT_SECONDARY)
            textSize = 11.5f
            setPadding(0, dp(context, 6), 0, dp(context, 8))
        }
        val updBtnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnCheckUpdate = actionPill(context, "↻ Check for Updates", ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN)
        val btnDownloadUpdate = actionPill(context, "⬇ Download & Install", ACCENT_GREEN, Color.parseColor("#0D332B"), ACCENT_GREEN).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(context, 8) }
        }

        btnCheckUpdate.setOnClickListener {
            val url = etVersionUrl.text.toString().trim()
            settingsStore.update { it.copy(githubVersionJsonUrl = url, betaUpdatesEnabled = betaEnabled) }
            tvUpdateStatus.text = "Checking $url (${if (betaEnabled) "Beta + Stable" else "Stable"})..."
            tvUpdateStatus.setTextColor(TEXT_SECONDARY)
            scope.launch {
                GitHubUpdater.checkForUpdate(url, includeBeta = betaEnabled)
                    .onSuccess { info ->
                        val tag = if (info.isBeta) "[BETA] " else "[STABLE] "
                        if (info.isUpdateAvailable) {
                            tvUpdateStatus.text = "${tag}Update v${info.versionName} available: ${info.changelog}"
                            tvUpdateStatus.setTextColor(ACCENT_GREEN)
                            btnDownloadUpdate.visibility = View.VISIBLE
                            btnDownloadUpdate.setOnClickListener {
                                downloadEngine.enqueue(info.apkUrl, suggestedName = "AuraTVBrowser-v${info.versionName}.apk")
                                Toast.makeText(context, "Downloading update v${info.versionName}...", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            tvUpdateStatus.text = "${tag}You are up to date (v${info.versionName})."
                            tvUpdateStatus.setTextColor(TEXT_SECONDARY)
                        }
                    }
                    .onFailure {
                        tvUpdateStatus.text = "Update check failed: ${it.message}"
                        tvUpdateStatus.setTextColor(ACCENT_ROSE)
                    }
            }
        }
        updBtnRow.addView(btnCheckUpdate)
        updBtnRow.addView(btnDownloadUpdate)

        updateCard.addView(etVersionUrl)
        updateCard.addView(swBetaRow)
        updateCard.addView(tvUpdateStatus)
        updateCard.addView(updBtnRow)
        root.addView(updateCard)

        // 3. Browser & Virtual Mouse Card
        val browserCard = glassCard(context)
        browserCard.addView(TextView(context).apply {
            text = "Browser & Virtual Mouse"
            setTextColor(TEXT_PRIMARY)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 6))
        })
        browserCard.addView(
            styledSwitch(context, "Built-in Ad & Tracker Blocker", "Blocks ad domains before loading (saves 2GB TV RAM)", current.adBlockEnabled) { enabled ->
                settingsStore.update { it.copy(adBlockEnabled = enabled) }
            }
        )
        browserCard.addView(
            styledSwitch(context, "Desktop Mode by Default", "Load full desktop websites on TV screen", current.desktopModeDefault) { desktop ->
                settingsStore.update { it.copy(desktopModeDefault = desktop) }
            }
        )
        val tvSpeed = TextView(context).apply {
            text = "Virtual Mouse Speed: ${current.mouseSpeed.toInt()}"
            setTextColor(TEXT_PRIMARY)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(context, 8), 0, dp(context, 6))
        }
        val seekSpeed = SeekBar(context).apply {
            max = 32
            progress = (current.mouseSpeed.toInt() - 8).coerceIn(0, 32)
            progressDrawable = ContextCompat.getDrawable(context, R.drawable.seekbar_track)
            thumb = ContextCompat.getDrawable(context, R.drawable.seekbar_thumb)
            splitTrack = false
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
        browserCard.addView(tvSpeed)
        browserCard.addView(seekSpeed)
        browserCard.addView(actionPill(context, "📖  Reopen Setup Guide / Tutorial", ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 12)
            }
            setOnClickListener { onOpenSetupGuide() }
        })
        root.addView(browserCard)

        // 4. TV Remote Shortcuts Legend Card
        val remoteCard = glassCard(context)
        remoteCard.addView(TextView(context).apply {
            text = "TV Remote Shortcuts"
            setTextColor(TEXT_PRIMARY)
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 6))
        })
        remoteCard.addView(TextView(context).apply {
            text = "MENU / RED → Virtual Mouse   •   GREEN → Next Tab\nYELLOW → Downloads   •   BLUE → Bookmarks\nCH+ / CH- → Page Up / Page Down"
            setTextColor(TEXT_SECONDARY)
            textSize = 12f
            setLineSpacing(dp(context, 4).toFloat(), 1f)
        })
        root.addView(remoteCard)

        buildSheetDialog(
            context = context,
            title = "Settings",
            subtitle = "Permissions, GitHub Updater, Beta channel & TV controls",
            iconRes = R.drawable.ic_settings,
            accentColor = ACCENT_CYAN,
            bodyView = boundedScroll(context, root, 430)
        ).show()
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

        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val stepDotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 12)
            }
        }
        val tvTitle = TextView(context).apply {
            setTextColor(TEXT_PRIMARY)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 8))
        }
        val contentCard = glassCard(context)
        val tvBody = TextView(context).apply {
            setTextColor(TEXT_SECONDARY)
            textSize = 13.5f
            setLineSpacing(dp(context, 5).toFloat(), 1f)
        }
        val actionBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 12)
            }
        }
        contentCard.addView(tvBody)
        contentCard.addView(actionBox)

        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
        }
        val btnPrev = actionPill(context, "◀ Back", TEXT_SECONDARY)
        val btnSkip = actionPill(context, "Skip", TEXT_MUTED).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(context, 8)
            }
        }
        val btnNext = actionPill(context, "Next ▶", ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(context, 8)
            }
        }
        navRow.addView(btnPrev)
        navRow.addView(btnSkip)
        navRow.addView(btnNext)

        root.addView(stepDotsRow)
        root.addView(tvTitle)
        root.addView(contentCard)
        root.addView(navRow)

        lateinit var dialog: Dialog

        fun renderStep() {
            stepDotsRow.removeAllViews()
            for (i in 0 until totalSteps) {
                val active = i == step
                stepDotsRow.addView(View(context).apply {
                    background = pillDrawable(if (active) ACCENT_CYAN else Color.parseColor("#24344F"), Color.TRANSPARENT, 6, context)
                    layoutParams = LinearLayout.LayoutParams(dp(context, if (active) 28 else 12), dp(context, 6)).apply {
                        marginEnd = dp(context, 6)
                    }
                })
            }
            stepDotsRow.addView(TextView(context).apply {
                text = "Step ${step + 1} of $totalSteps"
                setTextColor(ACCENT_CYAN)
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 6), 0, 0, 0)
            })

            actionBox.removeAllViews()
            btnPrev.visibility = if (step > 0) View.VISIBLE else View.GONE
            btnNext.text = if (step == totalSteps - 1) "Finish Setup ✓" else "Next ▶"

            when (step) {
                0 -> {
                    tvTitle.text = "Welcome to AuraTV Browser"
                    tvBody.text = "• Lightweight Chromium engine tuned for Android 9 TVs (2GB RAM).\n" +
                        "• Virtual Mouse: Press MENU (or RED remote key) or tap the Mouse icon to toggle cursor.\n" +
                        "• Voice Search: Tap the 🎤 mic inside the search bar to speak any query or site."
                }
                1 -> {
                    tvTitle.text = "Grant Storage & APK Permissions"
                    tvBody.text = "Enable Storage to save files into AuraTV/Music, APK, Video & Docs folders, and enable Unknown APK Install for in-app updates:"
                    val storageOk = hasStoragePermission()
                    val installOk = hasInstallPermission()

                    actionBox.addView(statusBadge(context, "Storage: ${if (storageOk) "GRANTED ✓" else "REQUIRED"}", if (storageOk) ACCENT_GREEN else ACCENT_AMBER))
                    if (!storageOk) {
                        actionBox.addView(actionPill(context, "Grant File & Folder Permission", ACCENT_CYAN).apply {
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = dp(context, 8)
                            }
                            setOnClickListener { onRequestStorage() }
                        })
                    }
                    actionBox.addView(statusBadge(context, "Unknown APK Install: ${if (installOk) "ALLOWED ✓" else "REQUIRED"}", if (installOk) ACCENT_GREEN else ACCENT_AMBER).apply {
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(context, 12)
                        }
                    })
                    actionBox.addView(actionPill(context, if (installOk) "Unknown APK Settings" else "Allow Unknown APK Install", ACCENT_GREEN).apply {
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(context, 8)
                        }
                        setOnClickListener { onRequestInstallUnknown() }
                    })
                }
                2 -> {
                    tvTitle.text = "Multi-Thread Downloads & Extensions"
                    tvBody.text = "• Fast Downloads: Splits large files into 4–8 parallel Range chunks with Pause/Resume, Install APK, and Show in Folder.\n" +
                        "• Extensions Store: Install curated TV scripts (YouTube Ad Skipper, Dark Mode, Focus Ring) or search GreasyFork.\n" +
                        "• Video Player: Play detected streams in VLC / MX Player or PiP."
                }
                3 -> {
                    tvTitle.text = "TV Remote Shortcuts & Updates"
                    tvBody.text = "• RED / MENU: Virtual Mouse   • GREEN: Next Tab\n" +
                        "• YELLOW: Downloads   • BLUE: Bookmarks & Cache Cleaner\n" +
                        "• Settings includes GitHub updates (with Beta channel toggle) and a button to reopen this guide anytime."
                }
            }
        }

        btnPrev.setOnClickListener { if (step > 0) { step--; renderStep() } }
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
        dialog = buildSheetDialog(
            context = context,
            title = "Setup Guide",
            subtitle = "Quick 4-step walkthrough for Android TV & Mobile",
            iconRes = R.drawable.ic_shield,
            accentColor = ACCENT_CYAN,
            bodyView = root,
            cancelable = false
        )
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
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var activeTab = 0 // 0 = Bookmarks, 1 = History

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        val segContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        lateinit var dialog: Dialog

        fun render() {
            segContainer.removeAllViews()
            segContainer.addView(
                segmentedTabs(
                    context = context,
                    labels = listOf("Bookmarks (${store.bookmarks.value.size})", "History (${store.history.value.size})"),
                    selectedIndex = activeTab
                ) { next ->
                    activeTab = next
                    render()
                }
            )

            listLayout.removeAllViews()
            if (activeTab == 0) {
                val bms = store.bookmarks.value
                if (bms.isEmpty()) {
                    listLayout.addView(
                        emptyStateView(
                            context,
                            R.drawable.ic_bookmark,
                            ACCENT_AMBER,
                            "No Bookmarks Saved",
                            "Open any site and tap + Bookmark Page to pin it here."
                        )
                    )
                } else {
                    bms.forEach { bm ->
                        val card = glassCard(context)
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val letter = TextView(context).apply {
                            text = bm.title.firstOrNull()?.uppercaseChar()?.toString() ?: "★"
                            setTextColor(ACCENT_AMBER)
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            gravity = Gravity.CENTER
                            background = pillDrawable(Color.parseColor("#2A2212"), Color.parseColor("#54421A"), 10, context)
                            layoutParams = LinearLayout.LayoutParams(dp(context, 34), dp(context, 34)).apply {
                                marginEnd = dp(context, 10)
                            }
                        }
                        val col = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = dp(context, 8)
                            }
                        }
                        col.addView(TextView(context).apply {
                            text = bm.title
                            setTextColor(TEXT_PRIMARY)
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        col.addView(TextView(context).apply {
                            text = bm.url
                            setTextColor(TEXT_SECONDARY)
                            textSize = 11.5f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.MIDDLE
                        })
                        row.addView(letter)
                        row.addView(col)
                        row.addView(actionPill(context, "Open", ACCENT_CYAN).apply {
                            setOnClickListener {
                                dialog.dismiss()
                                onNavigate(bm.url)
                            }
                        })
                        row.addView(actionPill(context, "✕", ACCENT_ROSE, Color.parseColor("#2A1622"), Color.parseColor("#542334")).apply {
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                marginStart = dp(context, 6)
                            }
                            setOnClickListener {
                                store.removeBookmark(bm.id)
                                render()
                            }
                        })
                        card.addView(row)
                        listLayout.addView(card)
                    }
                }
            } else {
                val hist = store.history.value
                if (hist.isEmpty()) {
                    listLayout.addView(
                        emptyStateView(
                            context,
                            R.drawable.ic_globe,
                            ACCENT_CYAN,
                            "History is Empty",
                            "Websites you visit will appear here for quick replay."
                        )
                    )
                } else {
                    hist.take(40).forEach { h ->
                        val card = glassCard(context)
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val col = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = dp(context, 8)
                            }
                        }
                        col.addView(TextView(context).apply {
                            text = h.title
                            setTextColor(TEXT_PRIMARY)
                            textSize = 13.5f
                            setTypeface(null, Typeface.BOLD)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        col.addView(TextView(context).apply {
                            text = h.url
                            setTextColor(TEXT_SECONDARY)
                            textSize = 11.5f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.MIDDLE
                        })
                        row.addView(col)
                        row.addView(actionPill(context, "Go", ACCENT_GREEN).apply {
                            setOnClickListener {
                                dialog.dismiss()
                                onNavigate(h.url)
                            }
                        })
                        card.addView(row)
                        listLayout.addView(card)
                    }
                }
            }
        }

        actionRow.addView(actionPill(context, "★ Bookmark Page", ACCENT_AMBER, Color.parseColor("#2A2212"), ACCENT_AMBER).apply {
            setOnClickListener {
                store.addBookmark(currentTitle, currentUrl)
                render()
            }
        })
        actionRow.addView(actionPill(context, "Clear History", ACCENT_ROSE).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(context, 6)
            }
            setOnClickListener {
                store.clearHistory()
                render()
            }
        })
        actionRow.addView(actionPill(context, "🧹 Clear Cache/Cookies", ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(context, 6)
            }
            setOnClickListener {
                onClearCacheAndCookies()
                Toast.makeText(context, "Cleared cache & cookies (freed RAM)", Toast.LENGTH_SHORT).show()
            }
        })

        render()
        root.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(actionRow)
        })
        root.addView(segContainer)
        root.addView(boundedScroll(context, listLayout, 330))

        dialog = buildSheetDialog(
            context = context,
            title = "Library & RAM Cleaner",
            subtitle = "Saved bookmarks, history & 2GB RAM cache wipe",
            iconRes = R.drawable.ic_bookmark,
            accentColor = ACCENT_AMBER,
            bodyView = root
        )
        dialog.show()
    }

    fun showVideoPlayerOptions(
        context: Context,
        detectedVideoUrl: String?,
        onOpenExternalPlayer: (String) -> Unit,
        onEnterPiP: () -> Unit
    ) {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val card = glassCard(context)
        card.addView(TextView(context).apply {
            text = "Stream URL"
            setTextColor(TEXT_PRIMARY)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 6))
        })
        val etStream = styledInput(context, "Play a video or paste .mp4 / .m3u8 URL...", detectedVideoUrl ?: "")
        card.addView(etStream)
        root.addView(card)

        lateinit var dialog: Dialog
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 4)
            }
        }
        btnRow.addView(actionPill(context, "▶  Open in VLC / MX Player", ACCENT_GREEN, Color.parseColor("#0D332B"), ACCENT_GREEN).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 6)
            }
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
        btnRow.addView(actionPill(context, "Picture-in-Picture", ACCENT_CYAN, Color.parseColor("#10324D"), ACCENT_CYAN).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 6)
            }
            setOnClickListener {
                dialog.dismiss()
                onEnterPiP()
            }
        })
        root.addView(btnRow)

        dialog = buildSheetDialog(
            context = context,
            title = "External Player & PiP",
            subtitle = "Send detected video streams to VLC, MX Player, or PiP",
            iconRes = R.drawable.ic_play,
            accentColor = ACCENT_GREEN,
            bodyView = root
        )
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
            background = pillDrawable(BG_SURFACE, BORDER_SUBTLE, 16, context)
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
        }

        val popup = PopupWindow(
            menuContainer,
            dp(context, 268),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = dp(context, 14).toFloat()
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        fun addMenuItem(iconRes: Int, label: String, accentColor: Int, badgeText: String? = null, onClick: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.tv_focus_bg)
                isClickable = true
                isFocusable = true
                setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 4) }
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            }
            row.addView(iconBadge(context, iconRes, accentColor, 28))
            row.addView(TextView(context).apply {
                text = label
                setTextColor(TEXT_PRIMARY)
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(context, 10)
                }
            })
            if (!badgeText.isNullOrBlank()) {
                row.addView(statusBadge(context, badgeText, accentColor))
            }
            menuContainer.addView(row)
        }

        addMenuItem(R.drawable.ic_back, "Forward Page", TEXT_SECONDARY, null, onForward)
        addMenuItem(
            R.drawable.ic_download,
            "Downloads",
            ACCENT_CYAN,
            if (activeDownloadsCount > 0) "$activeDownloadsCount ACTIVE" else null,
            onDownloads
        )
        addMenuItem(R.drawable.ic_bookmark, "Bookmarks & History", ACCENT_AMBER, null, onBookmarks)
        addMenuItem(R.drawable.ic_extension, "Extensions Store", ACCENT_PURPLE, null, onExtensions)
        addMenuItem(R.drawable.ic_play, "External Player / PiP", ACCENT_GREEN, null, onVideoPlayer)
        addMenuItem(R.drawable.ic_bookmark, "Add Site Shortcut", ACCENT_AMBER, "+", onAddShortcut)
        addMenuItem(R.drawable.ic_globe, "Desktop Mode", ACCENT_GREEN, if (isDesktopMode) "ON" else "OFF", onToggleDesktop)
        addMenuItem(R.drawable.ic_settings, "Settings & Updates", ACCENT_CYAN, null, onSettings)

        popup.showAsDropDown(anchorView, -dp(context, 224), dp(context, 6))
    }
}
