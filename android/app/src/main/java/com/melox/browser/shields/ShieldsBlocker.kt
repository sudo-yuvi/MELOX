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
        "ads.tiktok.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propu.sh",
        "adsterra.com",
        "highcpmgate.com",
        "topcreativeformat.com",
        "effectivegatecpm.com",
        "profitablegatecpm.com",
        "admaven.com",
        "exoclick.com",
        "realsrv.com",
        "trafficjunky.net",
        "juicyads.com",
        "mgid.com",
        "revcontent.com",
        "adblade.com",
        "adcash.com",
        "hilltopads.net",
        "clickadu.com",
        "monetag.com",
        "alwingulla.com",
        "onclickalgo.com",
        "a-ads.com",
        "coinzilla.com",
        "bidvertiser.com",
        "infolinks.com",
        "media.net",
        "advertising.com",
        "mc.yandex.ru",
        "adcolony.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "chartboost.com",
        "syndication.realsrv.com",
        "tsyndicate.com",
        "acscdn.com",
        "onclkds.com",
        "clksite.com",
        "clickaine.com",
        "trafficstars.com",
        "exosrv.com",
        "adskeeper.com",
        "sharethrough.com",
        "casalemedia.com",
        "3lift.com",
        "smartadserver.com",
        "indexww.com",
        "yieldmo.com",
        "bidswitch.net",
        "lijit.com",
        "mathtag.com",
        "adform.net",
        "serving-sys.com",
        "flashtalking.com",
        "doubleverify.com",
        "adsafeprotected.com",
        "onesignal.com",
        "pushengage.com",
        "webpushs.com",
        "izooto.com",
        "gravitec.net",
        "ads-fa.spotify.com",
        "adeventtracker.spotify.com",
        "analytics.spotify.com",
        "log.spotify.com",
        "pixel.spotify.com",
        "crashdump.spotify.com",
        "galaksion.com",
        "glksn.com",
        "trafficforce.com",
        "twinrdsrv.com",
        "twinrdengine.com",
        "magsrv.com",
        "exdynsrv.com",
        "dolohen.com",
        "whoursie.com",
        "thaudray.com",
        "glizauaf.net",
        "o333o.com",
        "acint.net",
        "richpush.co",
        "richads.com",
        "evadav.com",
        "pushground.com",
        "rollerads.com",
        "push.house",
        "megapu.sh",
        "zeropark.com",
        "adsterra.net",
        "highrevenuegate.com",
        "effectiveperformanceformat.com",
        "profitabledisplaynetwork.com",
        "profitableratecpm.com",
        "revenuenetwork.com",
        "wayfarerx.com",
        "strpst.com",
        "popmyads.com",
        "popvertiser.com",
        "bongacams.com",
        "chaturbate.com",
        "stripchat.com",
        "livejasmin.com",
        "camsoda.com",
        "nutaku.net",
        "bet365.com",
        "onclickmax.com",
        "onclickperformance.com",
        "onclickpredictiv.com",
        "puhtml.com",
        "pushsdk.com",
        "popunder.net",
        "adtng.com",
        "a-mo.net",
        "adkernel.com",
        "exoclick.net",
        "tsyndicate.net",
        "wpadmngr.com",
        "wpncdn.com",
        "alexametrics.com",
        "histats.com",
        "rtbhouse.com",
        "mgid.net",
        "adnxs.net",
        "yandexadexchange.net",
        "myadcash.com",
        "juicyads.net",
        "trafficholder.com",
        "s0.2mdn.net",
        "tpc.googlesyndication.com",
        "fundingchoicesmessages.google.com",
        "imasdk.googleapis.com",
        "jads.co",
        "poweredby.jads.co",
        "syndication.exoclick.com",
        "syndication.exdynsrv.com",
        "a.magsrv.com",
        "s.magsrv.com",
        "a.realsrv.com",
        "a.exoclick.com",
        "a.tsyndicate.com",
        "s.tsyndicate.com",
        "xhamsterlive.com",
        "xhspot.com",
        "xhads.com",
        "faphouse.com"
    )

    private val blockedHostKeywords = listOf(
        "1xbet",
        "1xpartners",
        "betway",
        "melbet",
        "parimatch",
        "dafabet",
        "fairplay",
        "lotus365",
        "reddyanna",
        "teenpatti",
        "rummy",
        "casino",
        "popads",
        "propeller",
        "adsterra",
        "adserver",
        "adsystem",
        "adservice",
        "doubleclick",
        "googlesyndication",
        "adskeeper",
        "clickadu",
        "monetag",
        "admaven",
        "ad-maven",
        "galaksion",
        "rollerads",
        "evadav",
        "richads",
        "richpush",
        "hilltopads",
        "mostbet",
        "4rabet",
        "1win",
        "linebet",
        "megapari",
        "rajabets",
        "khelo24",
        "jungleerummy",
        "adda52",
        "pokerbaazi",
        "winzo",
        "stripchat",
        "chaturbate",
        "bongacams",
        "popcash",
        "popmyads",
        "bet365",
        "satta",
        "matka",
        "gambl",
        "jackpot",
        "crickex",
        "popunder",
        "adnetwork",
        "adtrack",
        "adclick",
        "poptrck",
        "trackad",
        "adform",
        "outbrain",
        "taboola",
        "revcontent",
        "mgid",
        "exoclick",
        "trafficjunky",
        "juicyads",
        "adcash",
        "onclickmax",
        "onclickalgo",
        "onclickperf"
    )

    private val spamAdTlds = listOf(
        ".bet", ".casino", ".loan"
    )

    private val thirdPartyAdPathKeywords = listOf(
        "/popunder", "/adserver", "/adunit", "/adframe", "prebid", "hb_bid"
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
        "/generate_204?ad",
        "/adserver",
        "/adunit",
        "/adframe",
        "/adbanner",
        "/popunder",
        "/interstitial",
        "/vast.",
        "/vast?",
        "vast.xml",
        "/vmap",
        "imasdk.googleapis",
        "/preroll",
        "/midroll",
        "/spots/",
        "/ad_spot",
        "spot_id=",
        "spotid=",
        "xhamsterlive",
        "faphouse",
        "/ads/",
        "/ad-logic/",
        "/adv/",
        "banner_ad",
        "sponsor_ad",
        "1xbet",
        "1xgames",
        "aviator",
        "crashgame",
        "pop.js",
        "punder",
        "inpage-push",
        "social-bar",
        "native-banner",
        "/afu.php",
        "/apu.php",
        "/pfe/current/",
        "zoneid=",
        "zone_id=",
        "bannerid=",
        "adzone=",
        "/adclick",
        "/click.php",
        "/go.php",
        "/popads",
        "/pop-under",
        "/ad_pop",
        "/push-sdk",
        "/invoke.js",
        "/show_ads",
        "/pagead2",
        "smartlink",
        "directlink"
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

    fun shouldBlock(uri: Uri?, pageHost: String? = null, isMainFrame: Boolean = false): Boolean {
        if (!enabled || uri == null) return false
        val host = uri.host?.lowercase() ?: return false
        val isSpotifyPage = pageHost?.lowercase()?.contains("spotify.com") == true
        val rawPath = uri.toString().lowercase()
        val isSpotifyAdEndpoint = host.endsWith("spotify.com") && (
            host.startsWith("ads-") ||
                host.startsWith("adeventtracker.") ||
                host.startsWith("analytics.") ||
                host.startsWith("log.") ||
                host.startsWith("pixel.") ||
                host.startsWith("crashdump.") ||
                host.contains("ad-logic") ||
                rawPath.contains("/ads/") ||
                rawPath.contains("/ads/v") ||
                rawPath.contains("/ad-logic/") ||
                rawPath.contains("/adlogic/") ||
                rawPath.contains("/esperanto/spotify.ads") ||
                rawPath.contains("/gabo-receiver-service/") ||
                rawPath.contains("/sponsored") ||
                rawPath.contains("/hpto") ||
                rawPath.contains("/leaderboard")
            )
        if (isSpotifyAdEndpoint) {
            blockedCount.incrementAndGet()
            return true
        }
        if (isSpotifyPage &&
            (host.endsWith("spotify.com") || host.endsWith("scdn.co") || host.endsWith("spotifycdn.com") || host.endsWith("akamaized.net")) &&
            !host.startsWith("ads-")
        ) {
            return false
        }

        if (isHostBlocked(host) || blockedHostKeywords.any { host.contains(it) }) {
            blockedCount.incrementAndGet()
            return true
        }

        val full = uri.toString().lowercase()
        val isSpotifyCore = host.endsWith("spotify.com") && !host.startsWith("ads-") && !host.startsWith("adeventtracker") && !host.startsWith("analytics.") && !host.startsWith("log.") && !host.startsWith("pixel.")
        if (!isSpotifyCore && blockedPathKeywords.any { full.contains(it) }) {
            blockedCount.incrementAndGet()
            return true
        }

        val isTrustedMediaCdn = host.endsWith("youtube.com") ||
            host.endsWith("googlevideo.com") ||
            host.endsWith("ytimg.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("googleusercontent.com") ||
            host.endsWith("googleapis.com") ||
            host.endsWith("gstatic.com") ||
            host.endsWith("google.com") ||
            host.endsWith("spotify.com") ||
            host.endsWith("scdn.co")

        if (!isMainFrame && !isTrustedMediaCdn && !pageHost.isNullOrBlank()) {
            val basePage = pageHost.lowercase().removePrefix("www.")
            val isThirdParty = host != basePage && !host.endsWith(".$basePage")
            if (isThirdParty) {
                if (spamAdTlds.any { host.endsWith(it) } ||
                    thirdPartyAdPathKeywords.any { full.contains(it) }
                ) {
                    blockedCount.incrementAndGet()
                    return true
                }
            }
        }

        if (host.endsWith("googlevideo.com") &&
            (full.contains("&oad=") || full.contains("?oad=") || full.contains("adformat="))
        ) {
            blockedCount.incrementAndGet()
            return true
        }

        return false
    }

    private val trustedRedirectHosts = listOf(
        "google.", "youtube.", "youtu.be", "spotify.", "scdn.co", "spotifycdn.com",
        "search.brave.com", "brave.com",
        "github.com", "hubcloud", "gdflix", "filepress", "drive.google",
        "mega.nz", "mediafire.com", "gofile.io", "pixeldrain.com", "telegram.", "t.me"
    )

    private val adRedirectPatterns = listOf(
        "/afu.php", "/apu.php", "/smartlink", "/directlink",
        "popunder", "interstitial", "/adclick",
        "popads", "propeller", "adsterra", "monetag", "clickadu", "galaksion",
        "1xbet", "1xgames", "betway", "melbet", "parimatch", "fairplay", "lotus365"
    )

    fun isAdRedirect(uri: Uri?, pageHost: String? = null, isRedirect: Boolean = false): Boolean {
        if (!enabled || uri == null) return false
        val host = uri.host?.lowercase() ?: return false
        if (trustedRedirectHosts.any { host.contains(it) }) return false
        val full = uri.toString().lowercase()
        if (isHostBlocked(host) || blockedHostKeywords.any { host.contains(it) }) {
            blockedCount.incrementAndGet()
            return true
        }
        if (adRedirectPatterns.any { full.contains(it) }) {
            blockedCount.incrementAndGet()
            return true
        }
        return false
    }

    private val redirectTargetParams = listOf(
        "url", "u", "dest", "destination", "target", "redirect", "redirect_url", "goto", "to", "link"
    )

    fun unwrapRedirectUrl(uri: Uri?): String? {
        if (!enabled || uri == null) return null
        return try {
            for (param in redirectTargetParams) {
                val raw = uri.getQueryParameter(param)?.trim() ?: continue
                val candidate = when {
                    raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
                    raw.startsWith("http%3a", true) || raw.startsWith("https%3a", true) ->
                        android.net.Uri.decode(raw)
                    else -> continue
                }
                val candUri = Uri.parse(candidate)
                if (!candUri.host.isNullOrBlank() &&
                    !shouldBlock(candUri, uri.host, isMainFrame = true) &&
                    !isAdRedirect(candUri, uri.host, isRedirect = false)
                ) {
                    return stripTrackingParams(candidate)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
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

    fun emptyResponse(uri: Uri? = null): WebResourceResponse {
        val full = uri?.toString()?.lowercase() ?: ""
        val path = uri?.path?.lowercase() ?: ""
        if (full.contains("/vast") || full.contains("vast.xml") || full.contains("/vmap") || full.contains("imasdk.googleapis")) {
            return WebResourceResponse(
                "text/xml",
                "utf-8",
                200,
                "OK",
                emptyMap(),
                ByteArrayInputStream("<VAST version=\"3.0\"></VAST>".toByteArray())
            )
        }
        if (path.contains("ad_break") ||
            path.contains("get_midroll_info") ||
            (full.contains("spotify.com") && (
                full.contains("/ads/") ||
                    full.contains("/ad-logic/") ||
                    full.contains("/adlogic/") ||
                    full.contains("/esperanto/spotify.ads") ||
                    full.contains("/sponsored") ||
                    full.contains("/hpto")
                ))
        ) {
            return WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                emptyMap(),
                ByteArrayInputStream("{}".toByteArray())
            )
        }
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
