package com.auratv.browser.adblock

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlocker {
    private val blockedDomains = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ads.youtube.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "googletagmanager.com",
        "facebook.net",
        "connect.facebook.net",
        "pixel.facebook.com",
        "ads.twitter.com",
        "analytics.twitter.com",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "scorecardresearch.com",
        "quantserve.com",
        "amazon-adsystem.com",
        "moatads.com",
        "doubleverify.com",
        "adsrvr.org",
        "casalemedia.com",
        "demdex.net",
        "krxd.net",
        "mgid.com",
        "propellerads.com",
        "popads.net",
        "popcash.net",
        "adsterra.com",
        "exoclick.com",
        "juicyads.com",
        "revcontent.com",
        "zedo.com",
        "serving-sys.com",
        "adroll.com",
        "smartadserver.com",
        "33across.com",
        "bidswitch.net",
        "sharethrough.com",
        "yieldmo.com",
        "mediavine.com",
        "adthrive.com"
    )

    fun isAdUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = try {
            Uri.parse(url).host?.lowercase() ?: return false
        } catch (_: Exception) {
            return false
        }
        if (blockedDomains.contains(host)) return true
        var idx = host.indexOf('.')
        while (idx != -1) {
            val parent = host.substring(idx + 1)
            if (blockedDomains.contains(parent)) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }
}
