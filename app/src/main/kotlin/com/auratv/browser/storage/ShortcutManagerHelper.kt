package com.auratv.browser.storage

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout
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
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(24, 20, 24, 20)
        }
        val etName = EditText(context).apply {
            setText(currentTitle.ifBlank { Uri.parse(currentUrl).host ?: "Website" })
            hint = "Shortcut name"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setBackgroundResource(R.drawable.tv_focus_bg)
            setPadding(16, 12, 16, 12)
            isSingleLine = true
        }
        root.addView(etName)

        AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Add Website Shortcut")
            .setMessage("Pins to Home Screen (if supported by your TV launcher) and adds to Start Page.")
            .setView(root)
            .setPositiveButton("Add Shortcut") { _, _ ->
                val label = etName.text.toString().trim().ifBlank { "Shortcut" }
                addShortcut(label, currentUrl)
                onStartPageUpdated()
            }
            .setNegativeButton("Cancel", null)
            .show()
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
