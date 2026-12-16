package com.auratv.browser.storage

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.auratv.browser.MainActivity
import com.auratv.browser.R
import org.json.JSONArray
import org.json.JSONObject

data class SavedShortcut(val title: String, val url: String)

class ShortcutManagerHelper(private val context: Context) {
    private val prefs = context.getSharedPreferences("auratv_shortcuts", Context.MODE_PRIVATE)

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    fun getSavedShortcuts(): List<SavedShortcut> {
        val raw = prefs.getString("items", null) ?: return defaultShortcuts()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<SavedShortcut>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(SavedShortcut(obj.getString("title"), obj.getString("url")))
            }
            list
        } catch (_: Exception) {
            defaultShortcuts()
        }
    }

    private fun defaultShortcuts(): List<SavedShortcut> = listOf(
        SavedShortcut("YouTube", "https://www.youtube.com"),
        SavedShortcut("Google", "https://www.google.com"),
        SavedShortcut("GitHub", "https://github.com"),
        SavedShortcut("GreasyFork", "https://greasyfork.org/en"),
        SavedShortcut("DuckDuckGo", "https://duckduckgo.com"),
        SavedShortcut("Wikipedia", "https://en.wikipedia.org")
    )

    fun saveShortcutToStartPage(title: String, url: String) {
        val list = getSavedShortcuts().toMutableList()
        if (list.none { it.url.equals(url, ignoreCase = true) }) {
            list.add(SavedShortcut(title, url))
            val arr = JSONArray()
            list.forEach {
                arr.put(JSONObject().apply {
                    put("title", it.title)
                    put("url", it.url)
                })
            }
            prefs.edit().putString("items", arr.toString()).apply()
        }
    }

    fun promptAddShortcut(
        currentTitle: String,
        currentUrl: String,
        onStartPageUpdated: () -> Unit
    ) {
        val dialog = Dialog(context).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }

        val shell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D1526"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#24344F"))
            }
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }

        shell.addView(TextView(context).apply {
            text = "Add Website Shortcut"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        shell.addView(TextView(context).apply {
            text = "Pins to Home Screen (if supported by your launcher) and adds to Start Page."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, dp(4), 0, dp(14))
        })

        val etName = EditText(context).apply {
            setText(currentTitle.ifBlank { Uri.parse(currentUrl).host ?: "Website" })
            hint = "Shortcut name"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 14f
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A101E"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#24344F"))
            }
            setPadding(dp(14), dp(11), dp(14), dp(11))
            isSingleLine = true
        }
        shell.addView(etName)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }

        val btnCancel = TextView(context).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#162136"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#24344F"))
            }
            setPadding(dp(16), dp(9), dp(16), dp(9))
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog.dismiss() }
        }

        val btnAdd = TextView(context).apply {
            text = "Add Shortcut"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10324D"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(16), dp(9), dp(16), dp(9))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
            setOnClickListener {
                val label = etName.text.toString().trim().ifBlank { "Shortcut" }
                addShortcut(label, currentUrl)
                onStartPageUpdated()
                dialog.dismiss()
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnAdd)
        shell.addView(btnRow)

        dialog.setContentView(shell)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.76f)
            val dm = context.resources.displayMetrics
            setLayout(minOf((dm.widthPixels * 0.90f).toInt(), dp(520)), WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun addShortcut(title: String, url: String) {
        saveShortcutToStartPage(title, url)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val shortcutId = "site_${url.hashCode()}"
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(title.take(20))
            .setLongLabel(title.take(40))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(launchIntent)
            .build()

        try {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        } catch (_: Exception) {
        }

        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            val pinned = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            if (pinned) {
                Toast.makeText(context, "Shortcut '$title' requested for Home Screen & Start Page", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Added '$title' to Start Page", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(
                context,
                "Added '$title' to Start Page (your TV launcher doesn't support pinned home icons)",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
