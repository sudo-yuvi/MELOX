package com.melox.browser.shields

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

object ShieldsBlocker {
    @Volatile
    var enabled: Boolean = true

    private val blockedCount = AtomicInteger(0)

    private val blockedHosts = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "appsflyer.com",
        "branch.io",
        "adjust.com",
        "facebook.net",
        "connect.facebook.net",
        "pixel.facebook.com",
        "ads.twitter.com",
        "analytics.tiktok.com",
        "ads.tiktok.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/pcs/activeview",
        "/youtubei/v1/player/ad_break",
        "/get_midroll_info",
        "/ad_data_204",
        "/generate_204?ad"
    )

    private val trackingParams = setOf(
        "utm_source",
        "utm_medium",
        "utm_campaign",
        "utm_term",
        "utm_content",
        "fbclid",
        "gclid",
        "mc_cid",
        "mc_eid"
    )

    fun resetCount() {
        blockedCount.set(0)
    }

    fun getBlockedCount(): Int = blockedCount.get()

    fun shouldBlock(uri: Uri?): Boolean {
        if (!enabled || uri == null) return false
        val host = uri.host?.lowercase() ?: return false

        if (isHostBlocked(host)) {
            blockedCount.incrementAndGet()
            return true
        }

        val full = uri.toString().lowercase()
        if (blockedPathKeywords.any { full.contains(it) }) {
            blockedCount.incrementAndGet()
            return true
        }

        if (host.endsWith("googlevideo.com") &&
            (full.contains("&oad=") || full.contains("?oad=") || full.contains("adformat="))
        ) {
            blockedCount.incrementAndGet()
            return true
        }

        return false
    }

    private fun isHostBlocked(host: String): Boolean {
        if (blockedHosts.contains(host)) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (blockedHosts.contains(parent)) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun stripTrackingParams(rawUrl: String): String {
        if (!enabled) return rawUrl
        return try {
            val uri = Uri.parse(rawUrl)
            val names = uri.queryParameterNames
            if (names.isEmpty() || names.none { it in trackingParams }) return rawUrl

            val builder = uri.buildUpon().clearQuery()
            for (name in names) {
                if (name !in trackingParams) {
                    for (value in uri.getQueryParameters(name)) {
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
            builder.build().toString()
        } catch (_: Exception) {
            rawUrl
        }
    }
}
