package com.melox.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.melox.browser.media.PlaybackService
import com.melox.browser.shields.ShieldsBlocker
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class BrowserActivity : AppCompatActivity() {

    private data class BrowserTab(
        val id: Int,
        val webView: WebView,
        val isPrivate: Boolean,
        var title: String = if (isPrivate) "Private Tab" else "New Tab",
        var url: String = "",
        var modeHomeUrl: String? = null,
        var lastYtBrowseUrl: String? = null,
        var preview: Bitmap? = null,
        var isDesktopMode: Boolean = false,
        var hasLoadedOnce: Boolean = false,
        var returnToTabId: Int? = null
    )

    private lateinit var webContainer: FrameLayout
    private lateinit var urlBar: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var toolbar: View
    private lateinit var homeChooserContainer: View
    private lateinit var tabSwitcherOverlay: View
    private lateinit var tabGridContainer: LinearLayout
    private lateinit var tvTabSwitcherTitle: TextView
    private lateinit var btnHomeOpenTabs: TextView
    private lateinit var btnTabs: TextView
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenContainer: FrameLayout? = null

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1
    private var lastMediaTab: BrowserTab? = null
    private var lastMediaSourceKey: String = ""
    private var homePillContainer: LinearLayout? = null
    private var homePillArtwork: ImageView? = null
    private var homePillTitleTv: TextView? = null
    private var homePillSubTv: TextView? = null
    private var homePillPlayBtn: TextView? = null
    private var homePillTimerBtn: TextView? = null
    private var homePillIsPlaying: Boolean = false
    private var homePillTitle: String = ""
    private var homePillArtworkUrl: String = ""

    private val webView: WebView
        get() = tabs[activeTabIndex].webView

    private val activeTab: BrowserTab
        get() = tabs[activeTabIndex]

    companion object {
        private const val HOME_URL = "https://music.youtube.com/"
        private const val YOUTUBE_URL = "https://m.youtube.com/"
        private const val SPOTIFY_URL = "https://open.spotify.com/"
        private const val HDHUB_URL = "https://hdplay4u.net/"
        private const val NEW_TAB_URL = "https://www.google.com/"
        private const val UPDATE_JSON_URL =
            "https://raw.githubusercontent.com/sudo-yuvi/MELOX/main/version.json"
        private const val REQ_NOTIF = 101
    }

    inner class MediaBridge(private val ownerTabId: Int = -1) {
        @JavascriptInterface
        fun onMediaStateChanged(
            isPlaying: Boolean,
            title: String,
            subtitle: String,
            artworkUrl: String,
            durationMs: Long,
            positionMs: Long
        ) {
            runOnUiThread {
                val sourceTab = when {
                    ownerTabId != -1 && ytMiniTab?.id == ownerTabId -> ytMiniTab
                    ownerTabId != -1 -> tabs.firstOrNull { it.id == ownerTabId }
                    tabs.isNotEmpty() -> activeTab
                    else -> null
                }
                if (sourceTab != null) {
                    val isDedicatedMedia = sourceTab.modeHomeUrl == HOME_URL ||
                        sourceTab.modeHomeUrl == YOUTUBE_URL ||
                        sourceTab.modeHomeUrl == SPOTIFY_URL ||
                        sourceTab.url.contains("youtube.com") ||
                        sourceTab.url.contains("spotify.com")
                    val isRealThirdPartyMedia = !isDedicatedMedia && durationMs >= 10_000L
                    if (!isDedicatedMedia && (!isRealThirdPartyMedia || (!isPlaying && sourceTab !== lastMediaTab))) {
                        return@runOnUiThread
                    }
                    val isRealYtWatch = sourceTab.url.contains("/watch") || sourceTab.url.contains("/shorts/")
                    if (sourceTab.modeHomeUrl == YOUTUBE_URL && !isRealYtWatch && sourceTab !== ytMiniTab && !isPlaying) {
                        return@runOnUiThread
                    }
                    if (isPlaying) {
                        val shouldPauseOthers = sourceTab !== lastMediaTab || !homePillIsPlaying
                        if (sourceTab !== ytMiniTab && sourceTab.modeHomeUrl != YOUTUBE_URL && ytMiniTab != null) {
                            closeYtMiniPlayer()
                        }
                        lastMediaTab = sourceTab
                        lastMediaSourceKey = when {
                            sourceTab.modeHomeUrl == HOME_URL || sourceTab.url.contains("music.youtube.com") -> "ytm"
                            sourceTab.modeHomeUrl == YOUTUBE_URL || sourceTab === ytMiniTab || sourceTab.url.contains("youtube.com") -> "yt"
                            sourceTab.modeHomeUrl == SPOTIFY_URL || sourceTab.url.contains("spotify.com") -> "spotify"
                            sourceTab.modeHomeUrl == HDHUB_URL || sourceTab.url.contains("hdplay4u") -> "hdhub"
                            else -> lastMediaSourceKey
                        }
                        if (shouldPauseOthers) {
                            pauseOtherMediaTabs(sourceTab)
                        }
                    } else if (lastMediaTab == null || (lastMediaTab !== ytMiniTab && !tabs.contains(lastMediaTab))) {
                        if (isDedicatedMedia || isRealThirdPartyMedia) {
                            lastMediaTab = sourceTab
                        lastMediaSourceKey = when {
                            sourceTab.modeHomeUrl == HOME_URL || sourceTab.url.contains("music.youtube.com") -> "ytm"
                            sourceTab.modeHomeUrl == YOUTUBE_URL || sourceTab === ytMiniTab || sourceTab.url.contains("youtube.com") -> "yt"
                            sourceTab.modeHomeUrl == SPOTIFY_URL || sourceTab.url.contains("spotify.com") -> "spotify"
                            sourceTab.modeHomeUrl == HDHUB_URL || sourceTab.url.contains("hdplay4u") -> "hdhub"
                            else -> lastMediaSourceKey
                        }
                        }
                    } else if (sourceTab !== lastMediaTab && homePillIsPlaying) {
                        return@runOnUiThread
                    }
                }
                updateHomeLivePill(isPlaying, title, artworkUrl)
                val intent = Intent(this@BrowserActivity, PlaybackService::class.java).apply {
                    action = PlaybackService.ACTION_UPDATE
                    putExtra(PlaybackService.EXTRA_IS_PLAYING, isPlaying)
                    putExtra(PlaybackService.EXTRA_TITLE, title)
                    putExtra(PlaybackService.EXTRA_SUBTITLE, subtitle)
                    putExtra(PlaybackService.EXTRA_ARTWORK_URL, artworkUrl)
                    putExtra(PlaybackService.EXTRA_DURATION_MS, durationMs)
                    putExtra(PlaybackService.EXTRA_POSITION_MS, positionMs)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
        }

        @JavascriptInterface
        fun recordSearch(query: String) {
            runOnUiThread {
                if (!activeTab.isPrivate) {
                    recordSearchQuery(query)
                }
            }
        }

        @JavascriptInterface
        fun openSleepTimer() {
            runOnUiThread {
                showSleepTimerPickerDialog()
            }
        }

        @JavascriptInterface
        fun openSpotifyLibrary() {
            runOnUiThread {
                showSpotifyLibraryDialog()
            }
        }

        @JavascriptInterface
        fun setTopBarVisible(visible: Boolean, isLightBg: Boolean) {
            runOnUiThread {
                if (mediaTopBarVisible != visible || mediaTopBarIsLight != isLightBg) {
                    mediaTopBarVisible = visible
                    mediaTopBarIsLight = isLightBg
                    updateTimerButtonsUi()
                }
            }
        }

        @JavascriptInterface
        fun openSearchOverlay() {
            runOnUiThread {
                showBraveSearchOverlay()
            }
        }

        @JavascriptInterface
        fun addFavorite() {
            runOnUiThread {
                showAddFavoriteDialog {
                    if (activeTab.url == "https://melox.local/" || activeTab.url.isBlank()) {
                        openNewTabStartPage(activeTab.isPrivate)
                    }
                }
            }
        }

        @JavascriptInterface
        fun getFavoritesJson(): String {
            val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
            return prefs.getString("items", "[]") ?: "[]"
        }

        @JavascriptInterface
        fun favoriteOptions(url: String, title: String) {
            runOnUiThread {
                showFavoriteOptionsSheet(url, title)
            }
        }

        @JavascriptInterface
        fun removeFavorite(url: String, title: String) {
            runOnUiThread {
                showFavoriteOptionsSheet(url, title)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)

        val rootLayout: View = findViewById(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val trimPx = (6 * resources.displayMetrics.density).toInt()
            val topPad = maxOf(0, insets.top - trimPx)
            v.setPadding(insets.left, topPad, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        webContainer = findViewById(R.id.webContainer)
        urlBar = findViewById(R.id.urlBar)
        progressBar = findViewById(R.id.progressBar)
        toolbar = findViewById(R.id.toolbar)
        homeChooserContainer = findViewById(R.id.homeChooserContainer)
        tabSwitcherOverlay = findViewById(R.id.tabSwitcherOverlay)
        tabGridContainer = findViewById(R.id.tabGridContainer)
        tvTabSwitcherTitle = findViewById(R.id.tvTabSwitcherTitle)
        btnHomeOpenTabs = findViewById(R.id.btnHomeOpenTabs)
        btnTabs = findViewById(R.id.btnTabs)

        val btnNewTab: ImageButton = findViewById(R.id.btnNewTab)
        setupHomeLivePill()

        requestNotificationPermissionIfNeeded()
        trimOversizedCacheAsync()

        val restored = restoreBrowserTabs()
        if (!restored) {
            val initialTab = createTab(isPrivate = false)
            tabs.add(initialTab)
            webContainer.addView(
                initialTab.webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        updateTabBadge()
        if (restored) {
            homeChooserContainer.visibility = View.VISIBLE
        findViewById<HomeCatView>(R.id.homeCatView)?.apply {
            bringToFront()
            shouldPlaySound = { !homePillIsPlaying }
            isMusicPlaying = { homePillIsPlaying }
            logoViewProvider = { findViewById(R.id.homeMeloxLogo) }
            activeSourceResId = resolveActiveCatSourceResId()
            activeSourceViewProvider = {
                val srcTab = lastMediaTab ?: ytMiniTab
                val mode = srcTab?.modeHomeUrl.orEmpty()
                val curUrl = srcTab?.url.orEmpty().lowercase()
                when {
                    lastMediaSourceKey == "ytm" || mode == HOME_URL || curUrl.contains("music.youtube.com") -> findViewById(R.id.cardYtMusic)
                    lastMediaSourceKey == "yt" || mode == YOUTUBE_URL || srcTab === ytMiniTab || curUrl.contains("youtube.com") -> findViewById(R.id.cardYouTube)
                    lastMediaSourceKey == "spotify" || mode == SPOTIFY_URL || curUrl.contains("spotify.com") -> findViewById(R.id.cardSpotify)
                    lastMediaSourceKey == "hdhub" || mode == HDHUB_URL || curUrl.contains("hdplay4u") -> findViewById(R.id.cardHdHub)
                    else -> null
                }
            }
            startAnimation()
        }
            toolbar.visibility = View.GONE
            btnHomeOpenTabs.visibility = View.GONE
        }

        PlaybackService.onCommandFromNotification = { cmd ->
            runOnUiThread {
                val js = when {
                    cmd == "play" -> """
                        (function(){
                          var host = location.hostname || '';
                          if (host.indexOf('spotify.com') !== -1) {
                            var spBtn = document.querySelector('[data-testid="control-button-playpause"][aria-label*="Play" i], button[aria-label="Play" i]');
                            if (spBtn && spBtn.offsetParent !== null) { spBtn.click(); return; }
                            if (window.__meloxActionHandlers && window.__meloxActionHandlers.play) { try { window.__meloxActionHandlers.play(); return; } catch(_){} }
                            var anySp = document.querySelector('[data-testid="control-button-playpause"]');
                            if (anySp) { anySp.click(); return; }
                          }
                          if (host === 'music.youtube.com') {
                            var ymBtn = document.querySelector('ytmusic-player-bar .play-pause-button button, ytmusic-player-bar #play-pause-button');
                            if (ymBtn) {
                              var ml = (ymBtn.getAttribute('aria-label') || ymBtn.getAttribute('title') || '').toLowerCase();
                              if (ml.indexOf('play') !== -1) { ymBtn.click(); return; }
                            }
                          }
                          var mp = document.getElementById('movie_player');
                          if (mp && typeof mp.playVideo === 'function') { try { mp.playVideo(); return; } catch(_){} }
                          if (window.__meloxActionHandlers && window.__meloxActionHandlers.play) { try { window.__meloxActionHandlers.play(); return; } catch(_){} }
                          document.querySelectorAll('audio,video').forEach(function(m){ m.play().catch(function(){}); });
                        })();
                    """.trimIndent()
                    cmd == "pause" -> """
                        (function(){
                          var host = location.hostname || '';
                          if (host.indexOf('spotify.com') !== -1) {
                            var spBtn = document.querySelector('[data-testid="control-button-playpause"][aria-label*="Pause" i], button[aria-label="Pause" i]');
                            if (spBtn && spBtn.offsetParent !== null) { spBtn.click(); return; }
                            if (window.__meloxActionHandlers && window.__meloxActionHandlers.pause) { try { window.__meloxActionHandlers.pause(); return; } catch(_){} }
                            var anySp = document.querySelector('[data-testid="control-button-playpause"]');
                            if (anySp) { anySp.click(); return; }
                          }
                          if (host === 'music.youtube.com') {
                            var ymBtn = document.querySelector('ytmusic-player-bar .play-pause-button button, ytmusic-player-bar #play-pause-button');
                            if (ymBtn) {
                              var ml = (ymBtn.getAttribute('aria-label') || ymBtn.getAttribute('title') || '').toLowerCase();
                              if (ml.indexOf('pause') !== -1) { ymBtn.click(); return; }
                            }
                          }
                          var mp = document.getElementById('movie_player');
                          if (mp && typeof mp.pauseVideo === 'function') { try { mp.pauseVideo(); return; } catch(_){} }
                          if (window.__meloxActionHandlers && window.__meloxActionHandlers.pause) { try { window.__meloxActionHandlers.pause(); return; } catch(_){} }
                          document.querySelectorAll('audio,video').forEach(function(m){ m.pause(); });
                        })();
                    """.trimIndent()
                    cmd == "next" -> """
                        (function(){
                          var host = location.hostname || '';
                          if (host.indexOf('spotify.com') !== -1) {
                            var spNext = document.querySelector('[data-testid="control-button-skip-forward"], button[aria-label="Next" i], button[aria-label*="Skip to next" i], button[aria-label*="Next track" i]');
                            if (spNext && !spNext.disabled) {
                              spNext.click();
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 500); setTimeout(window.__meloxForceNotify, 1300); }
                              return;
                            }
                            if (window.__meloxActionHandlers && window.__meloxActionHandlers.nexttrack) {
                              try {
                                window.__meloxActionHandlers.nexttrack();
                                if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 500); setTimeout(window.__meloxForceNotify, 1300); }
                                return;
                              } catch(_){}
                            }
                            var spActN = window.__meloxActiveMediaEl;
                            if (spActN && isFinite(spActN.duration) && spActN.duration > 0) {
                              try { spActN.currentTime = Math.max(0, spActN.duration - 0.1); } catch(_){}
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                            }
                            return;
                          }
                          if (host === 'music.youtube.com') {
                            var handledNext = false;
                            if (window.__meloxActionHandlers && window.__meloxActionHandlers.nexttrack) {
                              try { window.__meloxActionHandlers.nexttrack(); handledNext = true; } catch(_){}
                            }
                            if (!handledNext) {
                              var ytmMpN = document.getElementById('movie_player');
                              if (ytmMpN && typeof ytmMpN.nextVideo === 'function') {
                                try { ytmMpN.nextVideo(); handledNext = true; } catch(_){}
                              }
                            }
                            if (!handledNext) {
                              var ymNext = document.querySelector('ytmusic-player-bar .next-button button, ytmusic-player-bar .next-button, tp-yt-paper-icon-button.next-button, button[aria-label*="Next" i], .next-button button, .next-button');
                              if (ymNext) {
                                try { ymNext.click(); } catch(_){}
                                try { ymNext.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch(_){}
                              }
                            }
                            if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 450); setTimeout(window.__meloxForceNotify, 1100); setTimeout(window.__meloxForceNotify, 1800); }
                            return;
                          }
                          var mp = document.getElementById('movie_player');
                          if (window.__meloxMiniLock) {
                            window.__meloxAllowMiniPause = true;
                            setTimeout(function(){ window.__meloxAllowMiniPause = false; }, 1200);
                          }
                          if (mp && typeof mp.nextVideo === 'function') {
                            try {
                              mp.nextVideo();
                              if (window.__meloxMiniLock) {
                                setTimeout(function(){ try { if (mp.playVideo) mp.playVideo(); } catch(_){} }, 500);
                              }
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                              return;
                            } catch(_){}
                          }
                          if (window.__meloxActionHandlers && window.__meloxActionHandlers.nexttrack) {
                            try {
                              window.__meloxActionHandlers.nexttrack();
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                              return;
                            } catch(_){}
                          }
                          var b = document.querySelector('ytmusic-player-bar .next-button button, .next-button button, .ytp-next-button, button[aria-label="Next" i], button[aria-label*="Next video" i]');
                          if (b) {
                            b.click();
                            if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                          }
                        })();
                    """.trimIndent()
                    cmd == "previous" -> """
                        (function(){
                          var host = location.hostname || '';
                          if (host.indexOf('spotify.com') !== -1) {
                            var spActP = window.__meloxActiveMediaEl;
                            var wasPastStart = Boolean(spActP && isFinite(spActP.currentTime) && spActP.currentTime > 2.5);
                            function findSpPrevBtn() {
                              var list = document.querySelectorAll('[data-testid="control-button-skip-back"], button[aria-label="Previous" i], button[aria-label*="Skip to previous" i], button[aria-label*="Previous track" i]');
                              for (var i = 0; i < list.length; i++) {
                                var b = list[i];
                                if (!b.disabled && b.getAttribute('aria-disabled') !== 'true') return b;
                              }
                              return null;
                            }
                            function triggerSpPrev() {
                              var h = window.__meloxActionHandlers && window.__meloxActionHandlers.previoustrack;
                              if (h) {
                                try { h(); return true; } catch(_){}
                              }
                              var btn = findSpPrevBtn();
                              if (btn) {
                                try { btn.click(); } catch(_){}
                                try { btn.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch(_){}
                                return true;
                              }
                              return false;
                            }
                            var didPrev = triggerSpPrev();
                            if (didPrev && wasPastStart) {
                              setTimeout(triggerSpPrev, 180);
                            } else if (!didPrev && spActP && isFinite(spActP.duration) && spActP.duration > 0) {
                              try { spActP.currentTime = 0; } catch(_){}
                            }
                            if (window.__meloxForceNotify) {
                              setTimeout(window.__meloxForceNotify, 450);
                              setTimeout(window.__meloxForceNotify, 1100);
                              setTimeout(window.__meloxForceNotify, 1800);
                            }
                            return;
                          }
                          if (host === 'music.youtube.com') {
                            var ytmV = document.querySelector('video, audio');
                            var ytmPastStart = !!(ytmV && isFinite(ytmV.currentTime) && ytmV.currentTime > 2.5);
                            function triggerYtmPrev() {
                              var h = window.__meloxActionHandlers && window.__meloxActionHandlers.previoustrack;
                              if (h) {
                                try { h(); return true; } catch(_){}
                              }
                              var ytmMpP = document.getElementById('movie_player');
                              if (ytmMpP && typeof ytmMpP.previousVideo === 'function') {
                                try { ytmMpP.previousVideo(); return true; } catch(_){}
                              }
                              var ymPrev = document.querySelector('ytmusic-player-bar .previous-button button, ytmusic-player-bar .previous-button, tp-yt-paper-icon-button.previous-button, button[aria-label*="Previous" i], .previous-button button, .previous-button');
                              if (ymPrev) {
                                try { ymPrev.click(); } catch(_){}
                                try { ymPrev.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch(_){}
                                return true;
                              }
                              return false;
                            }
                            var didYtmPrev = triggerYtmPrev();
                            if (didYtmPrev && ytmPastStart) {
                              setTimeout(triggerYtmPrev, 220);
                            }
                            if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 450); setTimeout(window.__meloxForceNotify, 1100); setTimeout(window.__meloxForceNotify, 1800); }
                            return;
                          }
                          var mp = document.getElementById('movie_player');
                          if (window.__meloxMiniLock) {
                            window.__meloxAllowMiniPause = true;
                            setTimeout(function(){ window.__meloxAllowMiniPause = false; }, 1200);
                          }
                          if (mp && typeof mp.previousVideo === 'function') {
                            try {
                              mp.previousVideo();
                              if (window.__meloxMiniLock) {
                                setTimeout(function(){ try { if (mp.playVideo) mp.playVideo(); } catch(_){} }, 500);
                              }
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                              return;
                            } catch(_){}
                          }
                          if (window.__meloxActionHandlers && window.__meloxActionHandlers.previoustrack) {
                            try {
                              window.__meloxActionHandlers.previoustrack();
                              if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                              return;
                            } catch(_){}
                          }
                          var b = document.querySelector('ytmusic-player-bar .previous-button button, .previous-button button, .ytp-prev-button, button[aria-label="Previous" i], button[aria-label*="Previous video" i]');
                          if (b) {
                            b.click();
                            if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 600); setTimeout(window.__meloxForceNotify, 1400); }
                          }
                        })();
                    """.trimIndent()
                    cmd.startsWith("seek:") -> {
                        val ms = cmd.removePrefix("seek:").toLongOrNull() ?: 0L
                        val sec = ms / 1000.0
                        """
                        (function(){
                          var t = $sec;
                          var host = location.hostname || '';
                          if (window.__meloxActionHandlers && window.__meloxActionHandlers.seekto) {
                            try { window.__meloxActionHandlers.seekto({ seekTime: t, fastSeek: false }); } catch(_){}
                          }
                          var active = window.__meloxActiveMediaEl;
                          if (active && isFinite(active.duration) && active.duration > 0) {
                            try { active.currentTime = Math.max(0, Math.min(active.duration, t)); } catch(_){}
                          }
                          document.querySelectorAll('video,audio').forEach(function(m){
                            if (isFinite(m.duration) && m.duration > 0) {
                              try { m.currentTime = Math.max(0, Math.min(m.duration, t)); } catch(_){}
                            }
                          });
                          if (host.indexOf('spotify.com') !== -1) {
                            var slider = document.querySelector('[data-testid="playback-progressbar"] input[type="range"], input[type="range"][aria-label*="progress" i], input[type="range"][aria-label*="seek" i]');
                            if (slider) {
                              var maxVal = parseFloat(slider.max) || 0;
                              var targetVal = maxVal > 10000 ? Math.round(t * 1000) : t;
                              try {
                                var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
                                if (setter) setter.call(slider, String(targetVal));
                                else slider.value = String(targetVal);
                                slider.dispatchEvent(new Event('input', { bubbles: true }));
                                slider.dispatchEvent(new Event('change', { bubbles: true }));
                              } catch(_){}
                            } else {
                              var bar = document.querySelector('[data-testid="playback-progressbar"], [role="progressbar"]');
                              if (bar) {
                                var br = bar.getBoundingClientRect();
                                var dur = (active && isFinite(active.duration) && active.duration > 0) ? active.duration : 0;
                                if (br.width > 40 && dur > 0) {
                                  var frac = Math.max(0, Math.min(1, t / dur));
                                  var cx = br.left + br.width * frac;
                                  var cy = br.top + br.height / 2;
                                  ['pointerdown','mousedown','mouseup','click'].forEach(function(ev){
                                    try { bar.dispatchEvent(new MouseEvent(ev, { bubbles: true, cancelable: true, clientX: cx, clientY: cy })); } catch(_){}
                                  });
                                }
                              }
                            }
                          }
                          if (window.__meloxForceNotify) { setTimeout(window.__meloxForceNotify, 250); }
                        })();
                        """.trimIndent()
                    }
                    else -> ""
                }
                if (js.isNotEmpty() && tabs.isNotEmpty()) {
                    if (cmd == "pause" || cmd == "stop") {
                        homePillIsPlaying = false
                        homePillPlayBtn?.text = "▶"
                    } else if (cmd == "play") {
                        homePillIsPlaying = true
                        homePillPlayBtn?.text = "❚❚"
                    }
                    val savedTab = lastMediaTab?.takeIf { tabs.contains(it) || it == ytMiniTab }
                    val targetWv = ytMiniTab?.takeIf {
                        savedTab == null || savedTab == ytMiniTab || savedTab.modeHomeUrl == YOUTUBE_URL
                    }?.webView ?: savedTab?.webView ?: if (activeTab.modeHomeUrl == HOME_URL || activeTab.modeHomeUrl == YOUTUBE_URL || activeTab.modeHomeUrl == SPOTIFY_URL || activeTab.url.contains("youtube.com") || activeTab.url.contains("spotify.com")) {
                        webView
                    } else {
                        tabs.firstOrNull {
                            it.modeHomeUrl == HOME_URL || it.modeHomeUrl == YOUTUBE_URL || it.modeHomeUrl == SPOTIFY_URL || it.url.contains("youtube.com") || it.url.contains("spotify.com")
                        }?.webView ?: webView
                    }
                    if (cmd == "pause" || cmd == "stop") {
                        val unlockPause = "(function(){window.__meloxWasPlaying=false;window.__meloxUserPaused=true;window.__meloxLastPauseAt=Date.now();window.__meloxAllowMiniPause=true;window.__meloxMiniLock=false;if(window.__meloxBgTimers){window.__meloxBgTimers.forEach(function(id){try{clearTimeout(id);}catch(_){}});window.__meloxBgTimers=[];}})();"
                        for (t in (tabs + listOfNotNull(ytMiniTab)).distinct()) {
                            try { t.webView.evaluateJavascript(unlockPause, null) } catch (_: Exception) {}
                        }
                    } else if (cmd == "play") {
                        targetWv.evaluateJavascript("(function(){window.__meloxUserPaused=false;window.__meloxLastPauseAt=0;})();", null)
                    }
                    targetWv.evaluateJavascript(js, null)
                }
            }
        }

        btnNewTab.setOnClickListener { openNewTab(isPrivate = false) }
        btnTabs.setOnClickListener { showTabSwitcher() }
        findViewById<View>(R.id.btnMore).setOnClickListener { showBrowserMenu() }

        btnHomeOpenTabs.setOnClickListener { showTabSwitcher() }
        findViewById<View>(R.id.btnHomeLegal).setOnClickListener { showLegalDialog() }
        findViewById<View>(R.id.btnSwitcherPrivate).setOnClickListener {
            tabSwitcherOverlay.visibility = View.GONE
            openNewTab(isPrivate = true)
        }
        findViewById<View>(R.id.btnSwitcherNewTab).setOnClickListener {
            tabSwitcherOverlay.visibility = View.GONE
            openNewTab(isPrivate = false)
        }
        findViewById<View>(R.id.btnSwitcherHome).setOnClickListener {
            tabSwitcherOverlay.visibility = View.GONE
            if (tabs.isNotEmpty() && (activeTab.modeHomeUrl == HOME_URL || activeTab.modeHomeUrl == YOUTUBE_URL || activeTab.modeHomeUrl == SPOTIFY_URL)) {
                val label = when (activeTab.modeHomeUrl) {
                    HOME_URL -> "YT Music"
                    SPOTIFY_URL -> "Spotify"
                    else -> "YouTube"
                }
                promptLeaveMediaToHome(label)
            } else {
                showHomeChooser()
            }
        }

        urlBar.isFocusable = false
        urlBar.isFocusableInTouchMode = false
        urlBar.setOnClickListener {
            showBraveSearchOverlay()
        }
        urlBar.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                navigateToInput(urlBar.text.toString())
                hideKeyboard()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    exitFullscreen()
                } else if (tabSwitcherOverlay.visibility == View.VISIBLE) {
                    tabSwitcherOverlay.visibility = View.GONE
                    if (tabs.isNotEmpty() && homeChooserContainer.visibility != View.VISIBLE) {
                        toolbar.visibility = if (activeTab.modeHomeUrl == null) View.VISIBLE else View.GONE
                    }
                } else if (homeChooserContainer.visibility != View.VISIBLE) {
                    val modeHome = activeTab.modeHomeUrl
                    val isBuiltInMediaMode = modeHome == HOME_URL || modeHome == SPOTIFY_URL || modeHome == YOUTUBE_URL
                    if (isBuiltInMediaMode) {
                        val cur = webView.url?.let { Uri.parse(it) }
                        val isAtHome = cur != null &&
                            (cur.path.isNullOrEmpty() || cur.path == "/") &&
                            cur.query.isNullOrEmpty()
                        if (modeHome == HOME_URL) {
                            webView.evaluateJavascript(
                                """
                                (function(){
                                  var playerPage = document.querySelector('ytmusic-player-page');
                                  var appLayout = document.querySelector('ytmusic-app-layout');
                                  var ppCs = playerPage ? window.getComputedStyle(playerPage) : null;
                                  var ppR = playerPage ? playerPage.getBoundingClientRect() : null;
                                  var ppVis = ppCs && ppCs.display !== 'none' && ppCs.visibility !== 'hidden' && parseFloat(ppCs.opacity || '1') > 0.1 && ppCs.pointerEvents !== 'none';
                                  var topMid = document.elementFromPoint(window.innerWidth * 0.5, 28);
                                  var navBarOnTop = !!(topMid && topMid.closest && topMid.closest('ytmusic-nav-bar, ytm-mobile-topbar-renderer'));
                                  var layoutSaysOpen = !!(appLayout && (
                                    appLayout.hasAttribute('player-page-open_') ||
                                    appLayout.hasAttribute('player-page-open') ||
                                    appLayout.hasAttribute('player-fullscreened_') ||
                                    appLayout.hasAttribute('player-fullscreened')
                                  ));
                                  var isVisFullscreen = !!(ppVis && ppR && ppR.height > window.innerHeight * 0.55 && ppR.width > window.innerWidth * 0.7 && ppR.top >= -20 && ppR.top < 120 && ppR.left >= -20);
                                  var hasPlayerTabsVisible = false;
                                  var tabEls = document.querySelectorAll('tp-yt-paper-tab, [role="tab"]');
                                  for (var ti = 0; ti < tabEls.length; ti++) {
                                    var tt = (tabEls[ti].textContent || '').trim().toLowerCase();
                                    if (tt === 'up next' || tt === 'lyrics') {
                                      var tr = tabEls[ti].getBoundingClientRect();
                                      if (tr.width > 20 && tr.height > 10 && tr.top > window.innerHeight * 0.5 && tr.bottom <= window.innerHeight + 16) {
                                        hasPlayerTabsVisible = true;
                                        break;
                                      }
                                    }
                                  }
                                  var isPlayerOpen = !navBarOnTop && (layoutSaysOpen || isVisFullscreen || hasPlayerTabsVisible);
                                  function ytmFireClick(el) {
                                    try {
                                      el.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, cancelable: true, composed: true }));
                                    } catch(_) {}
                                    ['mousedown', 'pointerup', 'mouseup', 'click'].forEach(function(en) {
                                      try { el.dispatchEvent(new MouseEvent(en, { bubbles: true, cancelable: true, composed: true })); } catch(_) {}
                                    });
                                    try { el.click(); } catch(_) {}
                                  }
                                  function ytmFindCollapseBtn() {
                                    var sel = 'ytmusic-player-page .collapse-button button, ytmusic-player-page .collapse-button, ytmusic-player-page [aria-label*="Collapse" i], ytmusic-player-page [aria-label*="Minimize" i], ytmusic-player-page [aria-label*="Close" i], ytmusic-player-page [aria-label*="Back" i]';
                                    var c = document.querySelector(sel);
                                    if (c) {
                                      var cr = c.getBoundingClientRect();
                                      if (cr.width > 0 && cr.height > 0 && cr.top >= 0 && cr.top < 140 && cr.left >= 0 && cr.left < 140) return c;
                                    }
                                    var roots = [];
                                    if (playerPage) {
                                      roots.push(playerPage);
                                      if (playerPage.shadowRoot) roots.push(playerPage.shadowRoot);
                                    }
                                    for (var ri = 0; ri < roots.length; ri++) {
                                      var btns = roots[ri].querySelectorAll('button, tp-yt-paper-icon-button, yt-icon-button');
                                      for (var bi = 0; bi < btns.length; bi++) {
                                        var b = btns[bi];
                                        var blbl = ((b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('title') || '') + ' ' + (b.textContent || '')).toLowerCase();
                                        if (/menu|guide|search|cast|account|profile|more|option|setting|share|home/.test(blbl)) continue;
                                        var br = b.getBoundingClientRect();
                                        if (br.width >= 18 && br.width <= 90 && br.height >= 18 && br.height <= 90 && br.left >= 0 && br.left <= 95 && br.top >= 0 && br.top <= 130) {
                                          return b;
                                        }
                                      }
                                    }
                                    var pts = [[38, 36], [52, 36], [38, 52], [52, 52], [44, 44]];
                                    for (var pi = 0; pi < pts.length; pi++) {
                                      var hit = document.elementFromPoint(pts[pi][0], pts[pi][1]);
                                      var hb = hit && hit.closest ? hit.closest('button, tp-yt-paper-icon-button, yt-icon-button, [role="button"]') : null;
                                      if (!hb) continue;
                                      if (hb.closest && hb.closest('ytmusic-nav-bar, ytmusic-player-bar, ytm-mobile-topbar-renderer')) continue;
                                      var hlbl = ((hb.getAttribute('aria-label') || '') + ' ' + (hb.getAttribute('title') || '')).toLowerCase();
                                      if (/menu|guide|search|cast|account|profile|more|option|setting|share|home/.test(hlbl)) continue;
                                      return hb;
                                    }
                                    return null;
                                  }
                                  function ytmGoHomeAfterCollapse() {
                                    setTimeout(function() {
                                      var tm = document.elementFromPoint(window.innerWidth * 0.5, 28);
                                      var navVis = !!(tm && tm.closest && tm.closest('ytmusic-nav-bar, ytm-mobile-topbar-renderer'));
                                      if (!navVis) {
                                        var al = document.querySelector('ytmusic-app-layout');
                                        var ae = document.querySelector('ytmusic-app');
                                        if (al && typeof al.closePlayerPage === 'function') { try { al.closePlayerPage(); } catch(_) {} }
                                        else if (ae && typeof ae.closePlayerPage === 'function') { try { ae.closePlayerPage(); } catch(_) {} }
                                        else if (window.history.length > 1) { try { window.history.back(); } catch(_) {} }
                                      }
                                      setTimeout(function() {
                                        var p = location.pathname || '/';
                                        var atHome = (p === '/' || p === '') && !/[?&](v|list|q)=/.test(location.search || '');
                                        if (!atHome) {
                                          var ht = document.querySelector('ytmusic-pivot-bar-item-renderer a[href="/"], ytmusic-guide-entry-renderer a[href="/"], [tab-id="FEmusic_home"]');
                                          if (ht) ytmFireClick(ht);
                                        }
                                      }, 180);
                                    }, 160);
                                  }
                                  if (isPlayerOpen) {
                                    var collapseBtn = ytmFindCollapseBtn();
                                    if (collapseBtn) {
                                      ytmFireClick(collapseBtn);
                                      ytmGoHomeAfterCollapse();
                                      return 'collapsed';
                                    }
                                    var appEl = document.querySelector('ytmusic-app');
                                    if (appLayout && typeof appLayout.closePlayerPage === 'function') { try { appLayout.closePlayerPage(); ytmGoHomeAfterCollapse(); return 'collapsed'; } catch(_) {} }
                                    if (appEl && typeof appEl.closePlayerPage === 'function') { try { appEl.closePlayerPage(); ytmGoHomeAfterCollapse(); return 'collapsed'; } catch(_) {} }
                                    if (window.history.length > 1) { try { window.history.back(); ytmGoHomeAfterCollapse(); return 'collapsed'; } catch(_) {} }
                                    var homeTab0 = document.querySelector('ytmusic-pivot-bar-item-renderer a[href="/"], ytmusic-guide-entry-renderer a[href="/"], [tab-id="FEmusic_home"]');
                                    if (homeTab0) { ytmFireClick(homeTab0); return 'collapsed'; }
                                    return 'collapsed';
                                  }
                                  var path = location.pathname || '/';
                                  var isHome = (path === '/' || path === '') && !/[?&](v|list|q)=/.test(location.search || '');
                                  if (!isHome) {
                                    if (window.history.length > 1) {
                                      window.history.back();
                                      return 'navigated_home';
                                    }
                                    var homeTab = document.querySelector('ytmusic-pivot-bar-item-renderer a[href="/"], ytmusic-guide-entry-renderer a[href="/"], [tab-id="FEmusic_home"]');
                                    if (homeTab) {
                                      ytmFireClick(homeTab);
                                      return 'navigated_home';
                                    }
                                    return 'at_home';
                                  }
                                  return 'at_home';
                                })();
                                """.trimIndent()
                            ) { res ->
                                if (res?.contains("collapsed") != true && res?.contains("navigated_home") != true) {
                                    showHomeChooser()
                                }
                            }
                        } else if (modeHome == SPOTIFY_URL) {
                            webView.evaluateJavascript(
                                """
                                (function(){
                                  function fireClick(el) {
                                    try { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, composed: true })); } catch(_) {}
                                    try { el.click(); } catch(_) {}
                                  }
                                  var npvBtn = document.querySelector('[data-testid="npv-close-button"], button[aria-label*="Collapse" i], button[aria-label*="Minimize" i], button[aria-label*="Exit full screen" i], button[aria-label*="Close Now Playing" i]');
                                  if (npvBtn && npvBtn.getBoundingClientRect().width > 0) {
                                    fireClick(npvBtn);
                                    return 'collapsed';
                                  }
                                  var pb = document.querySelector('[data-testid="control-button-playpause"], button[aria-label="Pause" i], button[aria-label="Play" i]');
                                  var isFullNp = false;
                                  if (pb) {
                                    var pr = pb.getBoundingClientRect();
                                    if (pr.top > window.innerHeight * 0.65 && pr.left > window.innerWidth * 0.25 && pr.left < window.innerWidth * 0.75) {
                                      isFullNp = true;
                                    }
                                  }
                                  if (isFullNp) {
                                    var topBtns = document.querySelectorAll('button');
                                    for (var j = 0; j < topBtns.length; j++) {
                                      var b = topBtns[j];
                                      var blbl = ((b.getAttribute('aria-label') || '') + ' ' + (b.textContent || '')).toLowerCase();
                                      if (/menu|setting|account|profile|log out|logout|search|library|option|more/.test(blbl)) continue;
                                      var br = b.getBoundingClientRect();
                                      if (br.width >= 20 && br.width <= 72 && br.height >= 20 && br.height <= 72 && br.left >= 0 && br.left <= 64 && br.top >= 0 && br.top <= 96) {
                                        fireClick(b);
                                        return 'collapsed';
                                      }
                                    }
                                  }
                                  var p = location.pathname || '/';
                                  if (p === '/' || p === '' || p === '/home') return 'at_home';
                                  var h = document.querySelector('a[href="/"], button[aria-label*="Home" i], [data-testid*="home"], [aria-label="Home" i]');
                                  if (h) { fireClick(h.closest('a, button') || h); return 'spa'; }
                                  if (window.history.length > 1) { window.history.back(); return 'spa'; }
                                  return 'at_home';
                                })();
                                """.trimIndent()
                            ) { res ->
                                when {
                                    res?.contains("collapsed") == true || res?.contains("spa") == true -> Unit
                                    res?.contains("at_home") == true -> showHomeChooser()
                                    else -> webView.evaluateJavascript("window.history.back();", null)
                                }
                            }
                        } else if (isAtHome) {
                            promptLeaveMediaToHome("YouTube")
                        } else {
                            val isWatchPage = cur?.path?.startsWith("/watch") == true || cur?.path?.startsWith("/shorts") == true
                            if (isWatchPage) {
                                minimizeYouTubeToMiniPlayer()
                            } else {
                                webView.evaluateJavascript(
                                    "(function(){ var h = document.querySelector('ytm-pivot-bar-item-renderer a[href=\"/\"], ytm-pivot-bar-item-renderer .pivot-bar-item-tab'); if (h && h.offsetParent !== null) { h.click(); return 'clicked'; } return 'fallback'; })();"
                                ) { res ->
                                    if (res?.contains("clicked") != true) {
                                        val bf = webView.copyBackForwardList()
                                        val prevUrl = if (bf.currentIndex > 0) bf.getItemAtIndex(bf.currentIndex - 1)?.url ?: "" else ""
                                        if (webView.canGoBack() && !prevUrl.contains("/watch") && !prevUrl.contains("/shorts")) {
                                            webView.goBack()
                                        } else {
                                            webView.loadUrl(YOUTUBE_URL)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (webView.canGoBack()) {
                        webView.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                        webView.goBack()
                        webView.postDelayed({ webView.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 800L)
                    } else if (activeTab.returnToTabId != null) {
                        val childTab = activeTab
                        val retTab = tabs.firstOrNull { it.id == childTab.returnToTabId }
                        if (retTab != null) {
                            switchToTab(tabs.indexOf(retTab))
                            val rmIdx = tabs.indexOf(childTab)
                            if (rmIdx in tabs.indices && tabs.size > 1) {
                                closeTab(rmIdx)
                            }
                        } else {
                            showHomeChooser()
                        }
                    } else {
                        showHomeChooser()
                    }
                } else {
                    moveTaskToBack(true)
                }
            }
        })

        findViewById<View>(R.id.cardYtMusic).setOnClickListener {
            openFromHome(HOME_URL, showToolbar = false, modeHomeUrl = HOME_URL)
        }
        findViewById<View>(R.id.cardYouTube).setOnClickListener {
            openFromHome(YOUTUBE_URL, showToolbar = false, modeHomeUrl = YOUTUBE_URL)
        }
        findViewById<View>(R.id.cardSpotify).setOnClickListener {
            openFromHome(SPOTIFY_URL, showToolbar = false, modeHomeUrl = SPOTIFY_URL)
        }
        findViewById<View>(R.id.cardHdHub)?.setOnClickListener {
            openFromHome(HDHUB_URL, showToolbar = false, modeHomeUrl = HDHUB_URL)
        }
        loadHdHubHomeLogo()
        findViewById<View>(R.id.cardNewTab).setOnClickListener {
            showAddHomeShortcutDialog()
        }
        findViewById<View>(R.id.btnHomeBrowser).setOnClickListener {
            val browserTabs = tabs.filter {
                it.modeHomeUrl == null && !it.isPrivate &&
                    !it.url.contains("music.youtube.com") &&
                    !it.url.contains("m.youtube.com") &&
                    !it.url.contains("open.spotify.com")
            }
            when {
                browserTabs.size > 1 -> {
                    homeChooserContainer.visibility = View.GONE
                    toolbar.visibility = View.GONE
                    showTabSwitcher()
                }
                browserTabs.size == 1 -> {
                    val target = browserTabs[0]
                    target.returnToTabId = null
                    switchToTab(tabs.indexOf(target))
                    if (activeTab.url.isBlank()) {
                        openNewTabStartPage(isPrivate = false)
                    }
                }
                else -> openNewTab(isPrivate = false)
            }
        }
        renderHomeCustomShortcuts()

        checkForAppUpdate()
        rootLayout.postDelayed({ DonationDialogHelper.maybeShow(this) }, 2500L)

        val externalUrl = intent?.dataString
        if (!externalUrl.isNullOrBlank()) {
            openDestination(externalUrl, showToolbar = true)
        } else {
            homeChooserContainer.visibility = View.VISIBLE
        findViewById<HomeCatView>(R.id.homeCatView)?.apply {
            bringToFront()
            shouldPlaySound = { !homePillIsPlaying }
            isMusicPlaying = { homePillIsPlaying }
            logoViewProvider = { findViewById(R.id.homeMeloxLogo) }
            activeSourceResId = resolveActiveCatSourceResId()
            activeSourceViewProvider = {
                val srcTab = lastMediaTab ?: ytMiniTab
                val mode = srcTab?.modeHomeUrl.orEmpty()
                val curUrl = srcTab?.url.orEmpty().lowercase()
                when {
                    lastMediaSourceKey == "ytm" || mode == HOME_URL || curUrl.contains("music.youtube.com") -> findViewById(R.id.cardYtMusic)
                    lastMediaSourceKey == "yt" || mode == YOUTUBE_URL || srcTab === ytMiniTab || curUrl.contains("youtube.com") -> findViewById(R.id.cardYouTube)
                    lastMediaSourceKey == "spotify" || mode == SPOTIFY_URL || curUrl.contains("spotify.com") -> findViewById(R.id.cardSpotify)
                    lastMediaSourceKey == "hdhub" || mode == HDHUB_URL || curUrl.contains("hdplay4u") -> findViewById(R.id.cardHdHub)
                    else -> null
                }
            }
            startAnimation()
        }
        }
    }

    private fun exitFullscreen() {
        val container = fullscreenContainer ?: return
        webView.evaluateJavascript(
            "(function(){ var s = document.getElementById('__melox_video_zoom'); if (s) s.remove(); })();",
            null
        )
        (window.decorView as? ViewGroup)?.removeView(container)
        fullscreenContainer = null
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    private fun captureTabPreview(tab: BrowserTab) {
        val wv = tab.webView
        if (wv.width <= 0 || wv.height <= 0) return
        try {
            val targetW = 320
            val targetH = ((wv.height.toFloat() / wv.width.toFloat()) * targetW).toInt().coerceIn(220, 560)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            val scale = targetW.toFloat() / wv.width.toFloat()
            canvas.scale(scale, scale)
            wv.draw(canvas)
            tab.preview = bmp
        } catch (_: Exception) {
            // Ignore preview capture failures
        }
    }

    private val sleepTimerHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var sleepTimerRunnable: Runnable? = null
    private var sleepTimerEndAtMs: Long = 0L
    private var sleepTimerOverlayBtn: android.widget.ImageView? = null
    private var mediaTopBarVisible: Boolean = true
    private var mediaTopBarIsLight: Boolean = false
    private var mediaLoadingOverlay: View? = null
    private val mediaLoadingHideRunnable = Runnable { hideMediaLoadingSkeleton() }

    private fun ensureMediaLoadingSkeleton(): View {
        mediaLoadingOverlay?.let { return it }
        val dp = resources.displayMetrics.density
        val parent = webContainer.parent as ViewGroup
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#09090B"))
            setPadding((14 * dp).toInt(), (18 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt())
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        fun shimmerBlock(wPx: Int, hDp: Int, radiusDp: Float = 10f, bottomMarginDp: Int = 14): View {
            return View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = radiusDp * dp
                    setColor(Color.parseColor("#1D1D24"))
                }
                layoutParams = LinearLayout.LayoutParams(wPx, (hDp * dp).toInt()).apply {
                    bottomMargin = (bottomMarginDp * dp).toInt()
                }
            }
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (18 * dp).toInt() }
        }
        topRow.addView(shimmerBlock((34 * dp).toInt(), 34, 17f, 0))
        topRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        topRow.addView(shimmerBlock((34 * dp).toInt(), 34, 17f, 0))
        root.addView(topRow)

        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (18 * dp).toInt() }
        }
        repeat(3) { idx ->
            chipRow.addView(View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 16 * dp
                    setColor(Color.parseColor("#1D1D24"))
                }
                layoutParams = LinearLayout.LayoutParams((74 * dp).toInt(), (30 * dp).toInt()).apply {
                    if (idx < 2) marginEnd = (10 * dp).toInt()
                }
            })
        }
        root.addView(chipRow)

        repeat(2) {
            root.addView(shimmerBlock(ViewGroup.LayoutParams.MATCH_PARENT, 175, 14f, 12))
            val metaRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (20 * dp).toInt() }
            }
            metaRow.addView(shimmerBlock((38 * dp).toInt(), 38, 19f, 0))
            val lines = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (10 * dp).toInt()
                }
            }
            lines.addView(shimmerBlock(ViewGroup.LayoutParams.MATCH_PARENT, 14, 6f, 8))
            lines.addView(shimmerBlock((160 * dp).toInt(), 12, 6f, 0))
            metaRow.addView(lines)
            root.addView(metaRow)
        }

        val hcIdx = parent.indexOfChild(homeChooserContainer)
        if (hcIdx >= 0) parent.addView(root, hcIdx) else parent.addView(root)
        mediaLoadingOverlay = root
        return root
    }

    private fun showMediaLoadingSkeleton() {
        val ov = ensureMediaLoadingSkeleton()
        sleepTimerHandler.removeCallbacks(mediaLoadingHideRunnable)
        ov.animate().cancel()
        ov.alpha = 1f
        ov.visibility = View.VISIBLE
        ov.animate().alpha(0.65f).setDuration(650L).withEndAction {
            if (ov.visibility == View.VISIBLE) {
                ov.animate().alpha(1f).setDuration(650L).start()
            }
        }.start()
        sleepTimerHandler.postDelayed(mediaLoadingHideRunnable, 9500L)
    }

    private fun pollMediaContentReady(tab: BrowserTab, attempt: Int = 0) {
        val ov = mediaLoadingOverlay ?: return
        if (ov.visibility != View.VISIBLE || tab != activeTab) return
        val checkJs = """
            (function(){
              var imgs = document.querySelectorAll('img');
              var loadedImgs = 0;
              for (var i = 0; i < imgs.length; i++) {
                if (imgs[i].complete && imgs[i].naturalWidth > 20) loadedImgs++;
              }
              var txtLen = (document.body && document.body.innerText) ? document.body.innerText.trim().length : 0;
              return (loadedImgs >= 3 && txtLen > 60) || (txtLen > 200 && loadedImgs >= 1) ? 'ready' : 'loading';
            })();
        """.trimIndent()
        tab.webView.evaluateJavascript(checkJs) { res ->
            if ((res != null && res.contains("ready")) || attempt >= 20) {
                tab.webView.postDelayed({ hideMediaLoadingSkeleton() }, 3000L)
            } else {
                sleepTimerHandler.postDelayed({ pollMediaContentReady(tab, attempt + 1) }, 280L)
            }
        }
    }

    private fun hideMediaLoadingSkeleton() {
        val ov = mediaLoadingOverlay ?: return
        sleepTimerHandler.removeCallbacks(mediaLoadingHideRunnable)
        if (ov.visibility != View.VISIBLE) return
        ov.animate().cancel()
        ov.animate().alpha(0f).setDuration(200L).withEndAction {
            ov.visibility = View.GONE
            ov.alpha = 1f
        }.start()
    }

    private fun ensureSleepTimerOverlayBtn(): android.widget.ImageView {
        sleepTimerOverlayBtn?.let { return it }
        val dp = resources.displayMetrics.density
        val parent = webContainer.parent as ViewGroup
        val btn = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_sleep_timer)
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            val pad = (8 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            background = null
            elevation = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                (38 * dp).toInt(),
                (38 * dp).toInt(),
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = (6 * dp).toInt()
                marginEnd = (52 * dp).toInt()
            }
            setOnClickListener {
                showSleepTimerPickerDialog()
            }
        }
        val hcIdx = parent.indexOfChild(homeChooserContainer)
        if (hcIdx >= 0) parent.addView(btn, hcIdx) else parent.addView(btn)
        sleepTimerOverlayBtn = btn
        return btn
    }

    private fun updateTimerButtonsUi() {
        val btn = sleepTimerOverlayBtn ?: return
        if (btn.visibility != View.GONE) {
            btn.visibility = View.GONE
        }
        refreshHomePillTimerLabel()
    }

    private fun cancelSleepTimer() {
        sleepTimerRunnable?.let { sleepTimerHandler.removeCallbacks(it) }
        sleepTimerRunnable = null
        sleepTimerEndAtMs = 0L
        updateTimerButtonsUi()
        refreshHomePillTimerLabel()
    }

    private fun scheduleSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val delayMs = minutes * 60_000L
        sleepTimerEndAtMs = System.currentTimeMillis() + delayMs
        val r = Runnable {
            sleepTimerRunnable = null
            sleepTimerEndAtMs = 0L
            updateTimerButtonsUi()
            stopAllMediaPlaybackByTimer()
        }
        sleepTimerRunnable = r
        sleepTimerHandler.postDelayed(r, delayMs)
        updateTimerButtonsUi()
    }

    private fun stopAllMediaPlaybackByTimer() {
        if (isFinishing || isDestroyed) return
        closeYtMiniPlayer()
        destroyYtBrowseTab()
        tabs.forEach { t ->
            try {
                t.webView.evaluateJavascript(
                    "document.querySelectorAll('audio,video').forEach(function(m){ m.pause(); });",
                    null
                )
            } catch (_: Exception) {}
        }
        try {
            startService(Intent(this, PlaybackService::class.java).apply {
                action = PlaybackService.ACTION_STOP
            })
        } catch (_: Exception) {}
        Toast.makeText(this, "Sleep timer finished — music stopped", Toast.LENGTH_SHORT).show()
    }

    private fun getSpotifyLibraryItems(): org.json.JSONArray {
        val prefs = getSharedPreferences("melox_spotify_lib", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        return try { org.json.JSONArray(raw) } catch (_: Exception) { org.json.JSONArray() }
    }

    private fun saveSpotifyLibraryItems(arr: org.json.JSONArray) {
        getSharedPreferences("melox_spotify_lib", MODE_PRIVATE)
            .edit()
            .putString("items", arr.toString())
            .apply()
    }

    private fun showSpotifyLibraryDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (16 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(Color.parseColor("#111116"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
        }
        val handle = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 3 * dp
                setColor(Color.parseColor("#3F3F46"))
            }
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * dp).toInt()
            }
        }
        val tag = TextView(this).apply {
            text = "MELOX LIBRARY"
            setTextColor(Color.parseColor("#1DB954"))
            textSize = 10.5f
            letterSpacing = 0.1f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val hdr = TextView(this).apply {
            text = "Your Saved Spotify"
            setTextColor(Color.parseColor("#F4F4F5"))
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (3 * dp).toInt(), 0, (12 * dp).toInt())
        }
        root.addView(handle)
        root.addView(tag)
        root.addView(hdr)

        val dlg = AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(true)
            .create()
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (16 * dp).toInt() }
        }

        val btnSave = Button(this).apply {
            text = "+ Save Current Page"
            isAllCaps = false
            setTextColor(Color.parseColor("#09090B"))
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#1DB954"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (44 * dp).toInt()
            ).apply { bottomMargin = (12 * dp).toInt() }
        }
        root.addView(btnSave)

        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (260 * dp).toInt()
            )
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)

        fun renderList() {
            list.removeAllViews()
            val arr = getSpotifyLibraryItems()
            if (arr.length() == 0) {
                list.addView(TextView(this).apply {
                    text = "No saved playlists or albums yet.\nOpen any playlist/album and tap + Save Current Page."
                    setTextColor(Color.parseColor("#71717A"))
                    textSize = 12.5f
                    gravity = Gravity.CENTER
                    setPadding(0, (32 * dp).toInt(), 0, (32 * dp).toInt())
                })
                return
            }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemTitle = obj.optString("title", "Spotify Item")
                val itemUrl = obj.optString("url", "")
                if (itemUrl.isBlank()) continue
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((12 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt())
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 12 * dp
                        setColor(Color.parseColor("#18181F"))
                        setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * dp).toInt() }
                    setOnClickListener {
                        dlg.dismiss()
                        webView.loadUrl(itemUrl)
                    }
                }
                val titleTv = TextView(this).apply {
                    text = itemTitle
                    setTextColor(Color.parseColor("#F4F4F5"))
                    textSize = 13.5f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val delBtn = TextView(this).apply {
                    text = "✕"
                    setTextColor(Color.parseColor("#A1A1AA"))
                    textSize = 14f
                    setPadding((10 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                    setOnClickListener {
                        val updated = org.json.JSONArray()
                        for (j in 0 until arr.length()) {
                            if (j != i) updated.put(arr.get(j))
                        }
                        saveSpotifyLibraryItems(updated)
                        renderList()
                    }
                }
                row.addView(titleTv)
                row.addView(delBtn)
                list.addView(row)
            }
        }

        btnSave.setOnClickListener {
            val curUrl = webView.url ?: activeTab.url
            if (curUrl.isBlank() || !curUrl.contains("spotify.com")) {
                Toast.makeText(this, "Open a Spotify playlist or album first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val cleanTitle = (activeTab.title.ifBlank { webView.title ?: "Spotify Item" })
                .replace(" - playlist by Spotify", "", ignoreCase = true)
                .replace(" | Spotify", "", ignoreCase = true)
                .trim()
            val arr = getSpotifyLibraryItems()
            var exists = false
            for (i in 0 until arr.length()) {
                if (arr.optJSONObject(i)?.optString("url") == curUrl) {
                    exists = true
                    break
                }
            }
            if (!exists) {
                val obj = org.json.JSONObject().apply {
                    put("title", cleanTitle.ifBlank { "Saved Spotify" })
                    put("url", curUrl)
                }
                val next = org.json.JSONArray()
                next.put(obj)
                for (i in 0 until arr.length()) next.put(arr.get(i))
                saveSpotifyLibraryItems(next)
                Toast.makeText(this, "Saved to Melox Library", Toast.LENGTH_SHORT).show()
                renderList()
            } else {
                Toast.makeText(this, "Already saved", Toast.LENGTH_SHORT).show()
            }
        }

        renderList()

        val btnClose = TextView(this).apply {
            text = "Close"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (12 * dp).toInt(), 0, (2 * dp).toInt())
            setOnClickListener { dlg.dismiss() }
        }
        root.addView(btnClose)
        dlg.show()
    }

    private fun showCustomSleepTimerDialog(onSet: (Int) -> Unit) {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (18 * dp).toInt(), pad, (16 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20 * dp
                setColor(Color.parseColor("#111116"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
        }
        val tag = TextView(this).apply {
            text = "SLEEP TIMER"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 10.5f
            letterSpacing = 0.1f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val hdr = TextView(this).apply {
            text = "Set custom minutes"
            setTextColor(Color.parseColor("#F4F4F5"))
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
        }
        val input = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Enter minutes (e.g. 20)"
            setTextColor(Color.parseColor("#F4F4F5"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 14.5f
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#18181F"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val dlg = AlertDialog.Builder(this)
            .setView(card)
            .setCancelable(true)
            .create()
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val btnCancel = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener { dlg.dismiss() }
        }
        val btnSet = Button(this).apply {
            text = "Set Timer"
            isAllCaps = false
            setTextColor(Color.parseColor("#09090B"))
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 11 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding((18 * dp).toInt(), 0, (18 * dp).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (38 * dp).toInt()
            )
            setOnClickListener {
                val custom = input.text.toString().trim().toIntOrNull()
                if (custom != null && custom > 0) {
                    dlg.dismiss()
                    onSet(custom)
                } else {
                    Toast.makeText(this@BrowserActivity, "Enter valid minutes", Toast.LENGTH_SHORT).show()
                }
            }
        }
        btnRow.addView(btnCancel)
        btnRow.addView(btnSet)
        card.addView(tag)
        card.addView(hdr)
        card.addView(input)
        card.addView(btnRow)
        dlg.show()
    }

    private fun showSleepTimerPickerDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (16 * dp).toInt(), pad, (16 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20 * dp
                setColor(Color.parseColor("#111116"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
        }
        val tag = TextView(this).apply {
            text = "SLEEP TIMER"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 10.5f
            letterSpacing = 0.1f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val hdr = TextView(this).apply {
            text = "Auto-stop playback"
            setTextColor(Color.parseColor("#F4F4F5"))
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
        }
        val dlg = AlertDialog.Builder(this)
            .setView(card)
            .setCancelable(true)
            .create()
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (16 * dp).toInt() }
        }
        val scroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val activeMins = if (sleepTimerEndAtMs > System.currentTimeMillis()) {
            maxOf(1, ((sleepTimerEndAtMs - System.currentTimeMillis() + 59_999L) / 60_000L).toInt())
        } else 0
        val presets = listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", -1 to "Custom")
        for ((mins, label) in presets) {
            val isActive = mins == activeMins
            val chip = TextView(this).apply {
                text = label
                textSize = 12.5f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(if (isActive) Color.parseColor("#09090B") else Color.parseColor("#E4E4E7"))
                setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999 * dp
                    setColor(if (isActive) Color.parseColor("#10B981") else Color.parseColor("#18181F"))
                    if (!isActive) setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    dlg.dismiss()
                    if (mins == 0) {
                        cancelSleepTimer()
                        Toast.makeText(this@BrowserActivity, "Sleep timer off", Toast.LENGTH_SHORT).show()
                    } else if (mins > 0) {
                        scheduleSleepTimer(mins)
                        Toast.makeText(this@BrowserActivity, "Sleep timer set: $mins min", Toast.LENGTH_SHORT).show()
                    } else {
                        showCustomSleepTimerDialog { custom ->
                            scheduleSleepTimer(custom)
                            Toast.makeText(this@BrowserActivity, "Sleep timer set: $custom min", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            row.addView(chip)
        }
        scroll.addView(row)
        val btnClose = TextView(this).apply {
            text = "Close"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
            setOnClickListener { dlg.dismiss() }
        }
        card.addView(tag)
        card.addView(hdr)
        card.addView(scroll)
        card.addView(btnClose)
        dlg.show()
    }

    private fun pauseOtherMediaTabs(exceptTab: BrowserTab) {
        val pauseJs = """
            (function(){
              try {
                window.__meloxAllowMiniPause = true;
                window.__meloxMiniLock = false;
                if (window.__meloxActiveMediaEl) {
                  try { window.__meloxActiveMediaEl.pause(); } catch (_) {}
                }
                document.querySelectorAll('audio, video').forEach(function(m) {
                  try { if (!m.paused) m.pause(); } catch (_) {}
                });
                var mp = document.getElementById('movie_player');
                if (mp) {
                  if (mp.pauseVideo) { try { mp.pauseVideo(); } catch (_) {} }
                  if (mp.stopVideo) { try { mp.stopVideo(); } catch (_) {} }
                }
                var sp = document.querySelector('[data-testid="control-button-playpause"]');
                if (sp && /pause/i.test(sp.getAttribute('aria-label') || '')) {
                  try { sp.click(); } catch (_) {}
                }
                setTimeout(function() { window.__meloxAllowMiniPause = false; }, 1500);
              } catch (_) {}
            })();
        """.trimIndent()
        for (t in tabs) {
            if (t !== exceptTab) {
                try { t.webView.evaluateJavascript(pauseJs, null) } catch (_: Exception) {}
            }
        }
        val mini = ytMiniTab
        if (mini != null && mini !== exceptTab) {
            try { closeYtMiniPlayer() } catch (_: Exception) {}
        }
    }

    private fun promptLeaveMediaToHome(appLabel: String) {
        showHomeChooser()
    }

    private fun setupHomeLivePill() {
        val host = homeChooserContainer as? FrameLayout ?: return
        val dp = resources.displayMetrics.density
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            elevation = 10 * dp
        }
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * dp).toInt(), (7 * dp).toInt(), (8 * dp).toInt(), (7 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                colors = intArrayOf(Color.parseColor("#F5121815"), Color.parseColor("#F50B0E0D"))
                orientation = android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT
                setStroke((1 * dp).toInt(), Color.parseColor("#4410B981"))
            }
            setOnClickListener {
                val lm = lastMediaTab
                val target = when {
                    lm != null && tabs.contains(lm) -> lm
                    lm != null && lm === ytMiniTab -> tabs.firstOrNull { it.modeHomeUrl == YOUTUBE_URL }
                    else -> tabs.firstOrNull {
                        it.modeHomeUrl == HOME_URL || it.modeHomeUrl == YOUTUBE_URL || it.modeHomeUrl == SPOTIFY_URL ||
                            it.url.contains("youtube.com") || it.url.contains("spotify.com")
                    }
                }
                if (target != null) {
                    homeChooserContainer.visibility = View.GONE
                    tabSwitcherOverlay.visibility = View.GONE
                    switchToTab(tabs.indexOf(target))
                    if (target.modeHomeUrl == YOUTUBE_URL && ytMiniTab != null) {
                        expandYtMiniPlayer()
                    }
                }
            }
        }
        val art = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#2E2C42"))
            }
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 14 * dp)
                }
            }
            layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10 * dp).toInt()
            }
        }
        val titleTv = TextView(this).apply {
            text = "Melox Player"
            setTextColor(Color.WHITE)
            textSize = 14.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#D4D4D8"))
            textSize = 12.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        textCol.addView(titleTv)
        textCol.addView(subTv)

        val playBtn = TextView(this).apply {
            text = "❚❚"
            setTextColor(Color.parseColor("#04150E"))
            textSize = 15f
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#10B981"))
            }
            layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt())
            setOnClickListener {
                val cmd = if (homePillIsPlaying) "pause" else "play"
                homePillIsPlaying = !homePillIsPlaying
                text = if (homePillIsPlaying) "❚❚" else "▶"
                animate().scaleX(0.88f).scaleY(0.88f).setDuration(80L).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }.start()
                PlaybackService.onCommandFromNotification?.invoke(cmd)
                val target = (lastMediaTab?.takeIf { tabs.contains(it) })
                    ?: tabs.firstOrNull {
                        it.modeHomeUrl == HOME_URL || it.modeHomeUrl == YOUTUBE_URL || it.modeHomeUrl == SPOTIFY_URL ||
                            it.url.contains("youtube.com") || it.url.contains("spotify.com")
                    }
                val targetWv = if (target?.modeHomeUrl == YOUTUBE_URL && ytMiniTab != null) ytMiniTab!!.webView else target?.webView
                if (cmd == "pause") {
                    val hardPauseJs = "(function(){try{window.__meloxAllowMiniPause=true;window.__meloxMiniLock=false;if(window.__meloxActiveMediaEl){try{window.__meloxActiveMediaEl.pause();}catch(_){}}var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo)try{mp.pauseVideo();}catch(_){}var sp=document.querySelector('[data-testid=\"control-button-playpause\"]');if(sp&&/pause/i.test(sp.getAttribute('aria-label')||''))try{sp.click();}catch(_){}var ytm=document.querySelector('#play-pause-button');if(ytm&&/pause/i.test(ytm.getAttribute('aria-label')||ytm.title||''))try{ytm.click();}catch(_){}document.querySelectorAll('audio,video').forEach(function(m){try{if(!m.paused)m.pause();}catch(_){}});setTimeout(function(){window.__meloxAllowMiniPause=false;},1500);}catch(_){}})();"
                    for (t in tabs) {
                        try { t.webView.evaluateJavascript(hardPauseJs, null) } catch (_: Exception) {}
                    }
                    ytMiniTab?.webView?.evaluateJavascript(hardPauseJs, null)
                } else {
                    targetWv?.evaluateJavascript(
                        "(function(){var sp=document.querySelector('[data-testid=\"control-button-playpause\"]');if(sp&&/play/i.test(sp.getAttribute('aria-label')||'')){sp.click();return;}var ytm=document.querySelector('#play-pause-button');if(ytm&&/play/i.test(ytm.getAttribute('aria-label')||ytm.title||'')){ytm.click();return;}var mp=document.getElementById('movie_player');if(mp&&mp.playVideo){try{mp.playVideo();}catch(_){}}if(window.__meloxActiveMediaEl){try{window.__meloxActiveMediaEl.play();}catch(_){}}document.querySelectorAll('audio,video').forEach(function(m){try{if(m.paused)m.play();}catch(_){}});})();",
                        null
                    )
                }
            }
        }
        pill.addView(art)
        pill.addView(textCol)
        pill.addView(playBtn)

        val timerBtn = TextView(this).apply {
            text = "⏱"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 23f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 18 * dp
                setColor(Color.parseColor("#E6111B16"))
                setStroke((1 * dp).toInt(), Color.parseColor("#4410B981"))
            }
            layoutParams = LinearLayout.LayoutParams(
                (48 * dp).toInt(),
                (56 * dp).toInt()
            ).apply {
                marginStart = (8 * dp).toInt()
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener {
                showWheelSleepTimerDialog()
            }
        }
        val removeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 15f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 18 * dp
                setColor(Color.parseColor("#CC28171C"))
                setStroke((1 * dp).toInt(), Color.parseColor("#38FCA5A5"))
            }
            layoutParams = LinearLayout.LayoutParams(
                (48 * dp).toInt(),
                (56 * dp).toInt()
            )
            setOnClickListener {
                cancelSleepTimer()
                val hardStopJs = "(function(){try{window.__meloxAllowMiniPause=true;window.__meloxMiniLock=false;if(window.__meloxActiveMediaEl){try{window.__meloxActiveMediaEl.pause();}catch(_){}}var mp=document.getElementById('movie_player');if(mp){if(mp.pauseVideo)try{mp.pauseVideo();}catch(_){}if(mp.stopVideo)try{mp.stopVideo();}catch(_){}}var sp=document.querySelector('[data-testid=\"control-button-playpause\"]');if(sp&&/pause/i.test(sp.getAttribute('aria-label')||''))try{sp.click();}catch(_){}document.querySelectorAll('audio,video').forEach(function(m){try{if(!m.paused)m.pause();}catch(_){}});}catch(_){}})();"
                for (t in tabs) {
                    try { t.webView.evaluateJavascript(hardStopJs, null) } catch (_: Exception) {}
                }
                stopAllMediaPlaybackByTimer()
                closeYtMiniPlayer()
                val stopIntent = Intent(this@BrowserActivity, PlaybackService::class.java).apply {
                    action = PlaybackService.ACTION_STOP
                }
                stopService(stopIntent)
                homePillTitle = ""
                homePillArtworkUrl = ""
                homePillIsPlaying = false
                lastMediaTab = null
                homePillContainer?.visibility = View.GONE
            }
        }

        wrap.addView(pill, LinearLayout.LayoutParams(
            0,
            (56 * dp).toInt(),
            1f
        ))
        wrap.addView(timerBtn)
        wrap.addView(removeBtn)

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = (20 * dp).toInt()
            marginStart = (14 * dp).toInt()
            marginEnd = (14 * dp).toInt()
        }
        host.addView(wrap, lp)

        homePillContainer = wrap
        homePillArtwork = art
        homePillTitleTv = titleTv
        homePillSubTv = subTv
        homePillPlayBtn = playBtn
        homePillTimerBtn = timerBtn
    }

    private fun showWheelSleepTimerDialog() {
        val dp = resources.displayMetrics.density
        val pad = (22 * dp).toInt()
        val tone = try {
            android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 100)
        } catch (_: Throwable) { null }
        val tickSoundPool: android.media.SoundPool? = try {
            android.media.SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .build()
        } catch (_: Throwable) { null }
        var tickSoundId = 0
        var tickSoundLoaded = false
        try {
            if (tickSoundPool != null) {
                tickSoundPool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0 && sampleId == tickSoundId) {
                        tickSoundLoaded = true
                    }
                }
                val wavFile = File(cacheDir, "melox_wheel_tick_v2.wav")
                if (!wavFile.exists() || wavFile.length() < 100L) {
                    val sampleRate = 44100
                    val count = (sampleRate * 0.042).toInt()
                    val dataSize = count * 2
                    val totalSize = 36 + dataSize
                    val buf = java.nio.ByteBuffer.allocate(44 + dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    buf.put("RIFF".toByteArray(Charsets.US_ASCII))
                    buf.putInt(totalSize)
                    buf.put("WAVE".toByteArray(Charsets.US_ASCII))
                    buf.put("fmt ".toByteArray(Charsets.US_ASCII))
                    buf.putInt(16)
                    buf.putShort(1) // PCM
                    buf.putShort(1) // Mono
                    buf.putInt(sampleRate)
                    buf.putInt(sampleRate * 2)
                    buf.putShort(2) // Block align
                    buf.putShort(16) // Bits per sample
                    buf.put("data".toByteArray(Charsets.US_ASCII))
                    buf.putInt(dataSize)
                    var phase = 0.0
                    for (i in 0 until count) {
                        val t = i.toDouble() / sampleRate
                        // Bold deep mechanical dial click: warm thump (290Hz -> 95Hz) + 2nd harmonic + crisp transient
                        val freq = 95.0 + 195.0 * kotlin.math.exp(-t * 82.0)
                        phase += 2.0 * Math.PI * freq / sampleRate
                        val bodyEnv = kotlin.math.exp(-t * 68.0)
                        val body = (kotlin.math.sin(phase) * 0.85 + kotlin.math.sin(phase * 2.0) * 0.22) * bodyEnv
                        val clickEnv = kotlin.math.exp(-t * 360.0)
                        val click = kotlin.math.sin(2.0 * Math.PI * 1120.0 * t) * clickEnv * 0.48
                        val raw = (body + click) * 1.15
                        // Soft-clip saturation for bold, punchy loudness without harsh crackle
                        val sat = kotlin.math.tanh(raw)
                        buf.putShort((sat * 32000.0).toInt().coerceIn(-32767, 32767).toShort())
                    }
                    wavFile.writeBytes(buf.array())
                }
                tickSoundId = tickSoundPool.load(wavFile.absolutePath, 1)
            }
        } catch (_: Throwable) {}

        fun playScrollTick(v: View) {
            try { v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } catch (_: Throwable) {}
            try {
                if (tickSoundPool != null && tickSoundLoaded && tickSoundId != 0) {
                    tickSoundPool.play(tickSoundId, 1.0f, 1.0f, 1, 0, 1.0f)
                } else {
                    tone?.startTone(android.media.ToneGenerator.TONE_DTMF_1, 32)
                }
            } catch (_: Throwable) {
                try { tone?.startTone(android.media.ToneGenerator.TONE_DTMF_1, 32) } catch (_: Throwable) {}
            }
        }

        val currentRem = if (sleepTimerEndAtMs > System.currentTimeMillis()) {
            maxOf(1, ((sleepTimerEndAtMs - System.currentTimeMillis() + 59_999L) / 60_000L).toInt())
        } else 15
        var initH = (currentRem / 60).coerceIn(0, 5)
        var initM = (currentRem % 60).coerceIn(0, 59)
        if (initH == 0 && initM == 0) initM = 15

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (20 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 26 * dp
                setColor(Color.parseColor("#0D1210"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
            alpha = 0f
            translationY = 60 * dp
            scaleX = 0.96f
            scaleY = 0.96f
        }

        val handle = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 3 * dp
                setColor(Color.parseColor("#3F3F52"))
            }
            layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
        }
        val title = TextView(this).apply {
            text = "Sleep Timer"
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val readout = TextView(this).apply {
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#10B981"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4 * dp).toInt()
                bottomMargin = (12 * dp).toInt()
            }
        }
        root.addView(handle)
        root.addView(title)
        root.addView(readout)

        val wheelWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20 * dp
                setColor(Color.parseColor("#131A17"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
        }

        fun styleWheelPicker(np: android.widget.NumberPicker) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                np.textColor = Color.WHITE
                np.textSize = 20f * resources.displayMetrics.scaledDensity
                np.selectionDividerHeight = (1 * dp).toInt()
            }
            np.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            np.wrapSelectorWheel = true
        }

        val hrPicker = android.widget.NumberPicker(this).apply {
            minValue = 0
            maxValue = 5
            displayedValues = arrayOf("0 h", "1 h", "2 h", "3 h", "4 h", "5 h")
            value = initH
            styleWheelPicker(this)
            layoutParams = LinearLayout.LayoutParams(0, (148 * dp).toInt(), 1f)
        }
        val colon = TextView(this).apply {
            text = ":"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 24f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), 0)
        }
        val minPicker = android.widget.NumberPicker(this).apply {
            minValue = 0
            maxValue = 59
            displayedValues = Array(60) { i -> String.format("%02d m", i) }
            value = initM
            styleWheelPicker(this)
            layoutParams = LinearLayout.LayoutParams(0, (148 * dp).toInt(), 1f)
        }

        fun updateReadout() {
            val total = hrPicker.value * 60 + minPicker.value
            if (total <= 0) {
                readout.text = "Off · Won't auto-stop"
                readout.setTextColor(Color.parseColor("#71717A"))
            } else {
                val h = total / 60
                val m = total % 60
                readout.text = when {
                    h > 0 && m > 0 -> "Auto-off in ${h}h ${m}m"
                    h > 0 -> "Auto-off in ${h}h"
                    else -> "Auto-off in ${m}m"
                }
                readout.setTextColor(Color.parseColor("#10B981"))
            }
        }
        hrPicker.setOnValueChangedListener { v, _, _ ->
            playScrollTick(v)
            updateReadout()
        }
        minPicker.setOnValueChangedListener { v, _, _ ->
            playScrollTick(v)
            updateReadout()
        }
        updateReadout()
        wheelWrap.addView(hrPicker)
        wheelWrap.addView(colon)
        wheelWrap.addView(minPicker)
        root.addView(wheelWrap)

        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(true)
            .create()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (16 * dp).toInt() }
        }
        dialog.setOnDismissListener {
            try { tickSoundPool?.release() } catch (_: Throwable) {}
            try { tone?.release() } catch (_: Throwable) {}
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val offBtn = Button(this).apply {
            text = "Turn Off"
            isAllCaps = false
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#26171C"))
                setStroke((1 * dp).toInt(), Color.parseColor("#3D2027"))
            }
            layoutParams = LinearLayout.LayoutParams(0, (46 * dp).toInt(), 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            setOnClickListener {
                cancelSleepTimer()
                refreshHomePillTimerLabel()
                dialog.dismiss()
                Toast.makeText(this@BrowserActivity, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
            }
        }
        val setBtn = Button(this).apply {
            text = "Set Timer"
            isAllCaps = false
            setTextColor(Color.parseColor("#04150E"))
            textSize = 14.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#10B981"))
            }
            layoutParams = LinearLayout.LayoutParams(0, (46 * dp).toInt(), 1.3f)
            setOnClickListener {
                val total = hrPicker.value * 60 + minPicker.value
                if (total <= 0) {
                    cancelSleepTimer()
                    Toast.makeText(this@BrowserActivity, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
                } else {
                    scheduleSleepTimer(total)
                    val h = total / 60
                    val m = total % 60
                    val msg = if (h > 0 && m > 0) "${h}h ${m}m" else if (h > 0) "${h}h" else "${m}m"
                    Toast.makeText(this@BrowserActivity, "Sleep timer set: $msg", Toast.LENGTH_SHORT).show()
                }
                refreshHomePillTimerLabel()
                dialog.dismiss()
            }
        }
        btnRow.addView(offBtn)
        btnRow.addView(setBtn)
        root.addView(btnRow)

        dialog.show()
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(260L)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.08f))
            .start()
    }

    private fun refreshHomePillTimerLabel() {
        val btn = homePillTimerBtn ?: return
        val rem = sleepTimerEndAtMs - System.currentTimeMillis()
        if (rem > 0L) {
            val mins = maxOf(1, ((rem + 59_999L) / 60_000L).toInt())
            btn.text = "${mins}m"
            btn.textSize = 12.5f
            btn.setTextColor(Color.parseColor("#10B981"))
        } else {
            btn.text = "⏱"
            btn.textSize = 23f
            btn.setTextColor(Color.parseColor("#10B981"))
        }
    }

    private fun resolveActiveCatSourceResId(): Int {
        val srcTab = lastMediaTab ?: ytMiniTab
        val mode = srcTab?.modeHomeUrl.orEmpty()
        val curUrl = srcTab?.url.orEmpty().lowercase()
        return when {
            lastMediaSourceKey == "ytm" || mode == HOME_URL || curUrl.contains("music.youtube.com") -> R.id.cardYtMusic
            lastMediaSourceKey == "yt" || mode == YOUTUBE_URL || srcTab === ytMiniTab || curUrl.contains("youtube.com") -> R.id.cardYouTube
            lastMediaSourceKey == "spotify" || mode == SPOTIFY_URL || curUrl.contains("spotify.com") -> R.id.cardSpotify
            lastMediaSourceKey == "hdhub" || mode == HDHUB_URL || curUrl.contains("hdplay4u") -> R.id.cardHdHub
            else -> 0
        }
    }

    private fun updateHomeLivePill(isPlaying: Boolean, rawTitle: String, artworkUrl: String) {
        homePillIsPlaying = isPlaying
        findViewById<HomeCatView>(R.id.homeCatView)?.let { cat ->
            cat.isMusicPlaying = { homePillIsPlaying }
            cat.activeSourceResId = resolveActiveCatSourceResId()
        }
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isNotEmpty() && !cleanTitle.contains("http://") && !cleanTitle.contains("https://")) {
            homePillTitle = cleanTitle
        }
        homePillTitleTv?.text = "Melox Player"
        homePillSubTv?.text = homePillTitle
        homePillPlayBtn?.text = if (isPlaying) "❚❚" else "▶"
        refreshHomePillTimerLabel()
        if (homePillContainer != null) {
            val shouldShow = homeChooserContainer.visibility == View.VISIBLE && homePillTitle.isNotBlank()
            homePillContainer?.visibility = if (shouldShow) View.VISIBLE else View.GONE
        }
        if (artworkUrl.startsWith("http") && artworkUrl != homePillArtworkUrl) {
            homePillArtworkUrl = artworkUrl
            thread {
                try {
                    val conn = (URL(artworkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    conn.inputStream.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream)
                        if (bmp != null) {
                            runOnUiThread {
                                if (homePillArtworkUrl == artworkUrl) {
                                    homePillArtwork?.setImageBitmap(bmp)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun showThemedLeaveMediaDialog(appLabel: String) {
        val isYt = appLabel.equals("YouTube", ignoreCase = true)
        val isYtm = appLabel.equals("YT Music", ignoreCase = true)
        val accentHex = when {
            isYt -> "#FF0033"
            isYtm -> "#FF3B5C"
            else -> "#1DB954"
        }
        val cardBgHex = when {
            isYt -> "#150D10"
            isYtm -> "#150E12"
            else -> "#0D1510"
        }
        val borderHex = when {
            isYt -> "#3D1620"
            isYtm -> "#3F1B26"
            else -> "#1A3B24"
        }
        val badgeText = when {
            isYt -> "YOUTUBE · BACKGROUND"
            isYtm -> "YT MUSIC · AUDIO"
            else -> "SPOTIFY · AUDIO"
        }
        val primaryTextHex = if (isYt || isYtm) "#FFFFFF" else "#05140A"

        val dp = resources.displayMetrics.density
        val pad = (22 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (16 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * dp
                setColor(Color.parseColor(cardBgHex))
                setStroke((1 * dp).toInt(), Color.parseColor(borderHex))
            }
        }

        val handle = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 3 * dp
                setColor(Color.parseColor(accentHex))
                alpha = 140
            }
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
        }
        val badge = TextView(this).apply {
            text = badgeText
            setTextColor(Color.parseColor(accentHex))
            textSize = 10.5f
            letterSpacing = 0.12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val title = TextView(this).apply {
            text = "Leave $appLabel?"
            setTextColor(Color.parseColor("#F4F4F5"))
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (3 * dp).toInt(), 0, (3 * dp).toInt())
        }
        val msg = TextView(this).apply {
            text = "Keep playing in background or stop & return home."
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
        }
        root.addView(handle)
        root.addView(badge)
        root.addView(title)
        root.addView(msg)

        var selectedMinutes = if (sleepTimerEndAtMs > System.currentTimeMillis()) {
            maxOf(1, ((sleepTimerEndAtMs - System.currentTimeMillis() + 59_999L) / 60_000L).toInt())
        } else 0

        val timerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#18181F"))
                setStroke((1 * dp).toInt(), Color.parseColor(borderHex))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
        }
        val timerHdrRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (9 * dp).toInt()
            }
        }
        val timerLabel = TextView(this).apply {
            text = "Sleep Timer"
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 12.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val timerStatus = TextView(this).apply {
            text = if (selectedMinutes > 0) "${selectedMinutes}m" else "Off"
            setTextColor(if (selectedMinutes > 0) Color.parseColor(accentHex) else Color.parseColor("#71717A"))
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        timerHdrRow.addView(timerLabel)
        timerHdrRow.addView(timerStatus)

        val timerScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val timerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        timerScroll.addView(timerRow)
        timerBox.addView(timerHdrRow)
        timerBox.addView(timerScroll)
        root.addView(timerBox)

        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(true)
            .create()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply {
                y = (16 * dp).toInt()
            }
        }

        val btnPlayWithHome = Button(this).apply {
            text = if (selectedMinutes > 0) "Keep Playing (${selectedMinutes}m)" else "Keep Playing"
            isAllCaps = false
            setTextColor(Color.parseColor(primaryTextHex))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor(accentHex))
            }
            textSize = 14.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (46 * dp).toInt()
            ).apply {
                bottomMargin = (9 * dp).toInt()
            }
            setOnClickListener {
                if (selectedMinutes > 0) {
                    scheduleSleepTimer(selectedMinutes)
                    Toast.makeText(this@BrowserActivity, "Sleep timer set: $selectedMinutes min", Toast.LENGTH_SHORT).show()
                } else {
                    cancelSleepTimer()
                }
                dialog.dismiss()
                showHomeChooser()
            }
        }

        val timerPresets = listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", -1 to "Custom")
        val chipViews = mutableListOf<Pair<Int, TextView>>()
        fun refreshTimerChips() {
            val isCustomActive = selectedMinutes > 0 && timerPresets.none { it.first == selectedMinutes }
            for ((mins, tv) in chipViews) {
                val active = (mins == selectedMinutes) || (mins == -1 && isCustomActive)
                tv.text = if (mins == -1 && isCustomActive) "${selectedMinutes}m" else timerPresets.first { it.first == mins }.second
                tv.setTextColor(if (active) Color.parseColor(primaryTextHex) else Color.parseColor("#D4D4D8"))
                tv.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999 * dp
                    setColor(if (active) Color.parseColor(accentHex) else Color.parseColor("#111116"))
                    if (!active) setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                }
            }
            timerStatus.text = if (selectedMinutes > 0) "Auto-off in ${selectedMinutes}m" else "Off"
            timerStatus.setTextColor(if (selectedMinutes > 0) Color.parseColor(accentHex) else Color.parseColor("#71717A"))
            btnPlayWithHome.text = if (selectedMinutes > 0) "Keep Playing (${selectedMinutes}m)" else "Keep Playing"
        }

        for ((mins, label) in timerPresets) {
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding((13 * dp).toInt(), (6 * dp).toInt(), (13 * dp).toInt(), (6 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (7 * dp).toInt()
                }
                setOnClickListener {
                    if (mins == -1) {
                        showCustomSleepTimerDialog { custom ->
                            selectedMinutes = custom
                            refreshTimerChips()
                        }
                    } else {
                        selectedMinutes = mins
                        refreshTimerChips()
                    }
                }
            }
            chipViews.add(mins to chip)
            timerRow.addView(chip)
        }
        refreshTimerChips()

        val btnCompleteLeave = Button(this).apply {
            text = "Stop & Exit"
            isAllCaps = false
            setTextColor(Color.parseColor("#FCA5A5"))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#1A1316"))
                setStroke((1 * dp).toInt(), Color.parseColor("#3F1D24"))
            }
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (46 * dp).toInt()
            ).apply {
                bottomMargin = (8 * dp).toInt()
            }
            setOnClickListener {
                cancelSleepTimer()
                dialog.dismiss()
                if (activeTab.modeHomeUrl == YOUTUBE_URL) {
                    closeYtMiniPlayer()
                    destroyYtBrowseTab()
                }
                webView.evaluateJavascript(
                    "document.querySelectorAll('audio,video').forEach(function(m){ m.pause(); });",
                    null
                )
                try {
                    startService(Intent(this@BrowserActivity, PlaybackService::class.java).apply {
                        action = PlaybackService.ACTION_STOP
                    })
                } catch (_: Exception) {}
                closeTab(activeTabIndex)
                showHomeChooser()
            }
        }

        val btnCancel = TextView(this).apply {
            text = "Cancel"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (42 * dp).toInt()
            )
            setOnClickListener { dialog.dismiss() }
        }

        root.addView(btnPlayWithHome)
        root.addView(btnCompleteLeave)
        root.addView(btnCancel)
        dialog.show()
    }

    private fun softRefreshOrReload(tab: BrowserTab) {
        val isMediaSpa = tab.modeHomeUrl == HOME_URL || tab.modeHomeUrl == YOUTUBE_URL || tab.modeHomeUrl == SPOTIFY_URL
        if (!isMediaSpa) {
            tab.webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
            tab.webView.reload()
            return
        }
        val js = """
            (function() {
              try {
                var playing = false;
                document.querySelectorAll('audio, video').forEach(function(m) {
                  if (!m.paused && !m.ended) playing = true;
                });
                if (!playing && location.hostname.indexOf('spotify.com') !== -1) {
                  var pb = document.querySelector('[data-testid="control-button-playpause"]');
                  if (pb && /pause/i.test(pb.getAttribute('aria-label') || '')) playing = true;
                }
                if (location.hostname === 'music.youtube.com') {
                  var home = document.querySelector('ytmusic-pivot-bar-item-renderer a[href="/"], [tab-id="FEmusic_home"], ytmusic-nav-bar a[href="/"]');
                  var alt = document.querySelector('ytmusic-pivot-bar-item-renderer a[href="/explore"], [tab-id="FEmusic_explore"], ytmusic-pivot-bar-item-renderer a[href="/library"], [tab-id="FEmusic_liked_videos"]');
                  if (alt && home) {
                    alt.click();
                    setTimeout(function() { home.click(); window.scrollTo(0, 0); }, 140);
                    return 'ytm_refresh';
                  }
                  return playing ? 'ytm_keep' : 'full_reload';
                }
                if (location.hostname.indexOf('youtube.com') !== -1) {
                  var yhome = document.querySelector('ytm-pivot-bar-item-renderer a[href="/"]');
                  var yalt = document.querySelector('ytm-pivot-bar-item-renderer a[href="/feed/subscriptions"], ytm-pivot-bar-item-renderer a[href="/feed/library"]');
                  if (yalt && yhome) {
                    yalt.click();
                    setTimeout(function() { yhome.click(); window.scrollTo(0, 0); }, 140);
                    return 'yt_refresh';
                  }
                  return playing ? 'yt_keep' : 'full_reload';
                }
                if (location.hostname.indexOf('spotify.com') !== -1) {
                  var shome = document.querySelector('a[href="/"], [data-testid="home-button"], [aria-label="Home" i]');
                  var salt = document.querySelector('a[href="/search"], [data-testid="search-link"], [aria-label="Search" i]');
                  if (salt && shome) {
                    salt.click();
                    setTimeout(function() { shome.click(); window.scrollTo(0, 0); }, 140);
                    return 'sp_refresh';
                  }
                  return playing ? 'sp_keep' : 'full_reload';
                }
              } catch (_) {}
              return 'full_reload';
            })();
        """.trimIndent()
        tab.webView.evaluateJavascript(js) { res ->
            if (res?.contains("full_reload") == true) {
                tab.webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
                tab.webView.reload()
            }
        }
    }

    private fun destroyPrivateTabData(wv: WebView) {
        try {
            wv.stopLoading()
            wv.clearHistory()
            wv.clearFormData()
            wv.clearMatches()
            CookieManager.getInstance().removeSessionCookies(null)
        } catch (_: Exception) {}
    }

    private fun purgePrivateTabsOnExit() {
        val privates = tabs.filter { it.isPrivate }
        if (privates.isEmpty()) return
        for (pt in privates) {
            destroyPrivateTabData(pt.webView)
            webContainer.removeView(pt.webView)
            pt.webView.destroy()
            tabs.remove(pt)
        }
        if (tabs.isEmpty()) {
            val fresh = createTab(isPrivate = false)
            tabs.add(fresh)
            webContainer.addView(
                fresh.webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            activeTabIndex = 0
        } else {
            activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex)
        }
        updateTabBadge()
    }

    private fun loadHdHubHomeLogo() {
        val imgView = findViewById<ImageView>(R.id.imgHdHubLogo) ?: return
        val fallback = findViewById<TextView>(R.id.tvHdHubFallback)
        thread {
            val candidates = listOf(
                "https://hdplay4u.net/apple-touch-icon.png",
                "https://www.google.com/s2/favicons?sz=256&domain=hdplay4u.net",
                "https://icon.horse/icon/hdplay4u.net",
                "https://icons.duckduckgo.com/ip3/hdplay4u.net.ico"
            )
            var bmp: android.graphics.Bitmap? = null
            for (c in candidates) {
                try {
                    val conn = java.net.URL(c).openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                    conn.connect()
                    if (conn.responseCode in 200..299) {
                        val decoded = android.graphics.BitmapFactory.decodeStream(conn.inputStream)
                        if (decoded != null && decoded.width >= 16 && decoded.height >= 16) {
                            bmp = decoded
                            conn.disconnect()
                            break
                        }
                    }
                    conn.disconnect()
                } catch (_: Exception) {}
            }
            if (bmp != null) {
                val finalBmp = bmp
                runOnUiThread {
                    imgView.setImageBitmap(finalBmp)
                    imgView.outlineProvider = object : android.view.ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: android.graphics.Outline) {
                            outline.setOval(0, 0, view.width, view.height)
                        }
                    }
                    imgView.clipToOutline = true
                    imgView.visibility = View.VISIBLE
                    fallback?.visibility = View.GONE
                }
            }
        }
    }

    private fun renderHomeCustomShortcuts() {
        val scroll = findViewById<android.widget.HorizontalScrollView>(R.id.homeCustomShortcutsScroll) ?: return
        val row = findViewById<LinearLayout>(R.id.homeCustomShortcutsRow) ?: return
        row.removeAllViews()
        val prefs = getSharedPreferences("melox_home_shortcuts", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        // Keep HDHUB only in the main default row next to Spotify (no duplicate below)
        val filtered = JSONArray()
        var removedDup = false
        for (k in 0 until arr.length()) {
            val item = arr.optJSONObject(k) ?: continue
            val u = item.optString("url").trim().trimEnd('/').lowercase()
            if (u == "https://hdplay4u.net") {
                removedDup = true
                continue
            }
            filtered.put(item)
        }
        if (removedDup) {
            prefs.edit().putString("items", filtered.toString()).apply()
        }
        scroll.visibility = View.VISIBLE
        if (filtered.length() == 0) {
            return
        }
        val dp = resources.displayMetrics.density
        for (i in 0 until filtered.length()) {
            val obj = filtered.optJSONObject(i) ?: continue
            val sUrl = obj.optString("url").trim()
            if (sUrl.isEmpty()) continue
            val sName = obj.optString("name").trim().ifEmpty {
                sUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
            }
            val host = try { Uri.parse(sUrl).host ?: "" } catch (_: Exception) { "" }
            val letter = sName.firstOrNull()?.uppercaseChar()?.toString() ?: "★"

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                setOnClickListener {
                    openFromHome(sUrl, showToolbar = false, modeHomeUrl = sUrl)
                }
                setOnLongClickListener {
                    showShortcutOptionsSheet(sName, sUrl)
                    true
                }
            }
            val circleWrap = FrameLayout(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.parseColor("#18181B"))
                    setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                }
                layoutParams = LinearLayout.LayoutParams((60 * dp).toInt(), (60 * dp).toInt())
            }
            val letterTv = TextView(this).apply {
                text = letter
                textSize = 20f
                setTextColor(Color.parseColor("#10B981"))
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val logoIv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
                clipToOutline = true
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        outline.setOval(
                            (8 * dp).toInt(),
                            (8 * dp).toInt(),
                            view.width - (8 * dp).toInt(),
                            view.height - (8 * dp).toInt()
                        )
                    }
                }
                visibility = View.GONE
            }
            circleWrap.addView(letterTv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
            circleWrap.addView(logoIv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
            val lbl = TextView(this).apply {
                text = sName
                textSize = 11.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#F4F4F5"))
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams((72 * dp).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (8 * dp).toInt()
                }
            }
            item.addView(circleWrap)
            item.addView(lbl)
            row.addView(item)

            if (host.isNotBlank()) {
                val encHost = URLEncoder.encode(host, "UTF-8")
                val candidates = listOf(
                    "https://$host/apple-touch-icon.png",
                    "https://www.google.com/s2/favicons?domain=$encHost&sz=256",
                    "https://icon.horse/icon/$encHost",
                    "https://icons.duckduckgo.com/ip3/$encHost.ico"
                )
                thread {
                    var bestBmp: Bitmap? = null
                    for (cand in candidates) {
                        try {
                            val conn = (URL(cand).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 4500
                                readTimeout = 4500
                                instanceFollowRedirects = true
                                setRequestProperty("User-Agent", "Mozilla/5.0")
                            }
                            if (conn.responseCode in 200..299) {
                                conn.inputStream.use { stream ->
                                    val bmp = BitmapFactory.decodeStream(stream)
                                    if (bmp != null) {
                                        if (bestBmp == null || (bmp.width * bmp.height) > (bestBmp!!.width * bestBmp!!.height)) {
                                            bestBmp = bmp
                                        }
                                    }
                                }
                            }
                            val b = bestBmp
                            if (b != null && b.width >= 96 && b.height >= 96) break
                        } catch (_: Exception) {}
                    }
                    val finalBmp = bestBmp
                    if (finalBmp != null && finalBmp.width >= 16) {
                        runOnUiThread {
                            logoIv.setImageBitmap(finalBmp)
                            logoIv.visibility = View.VISIBLE
                            letterTv.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun showShortcutOptionsSheet(existingName: String, existingUrl: String) {
        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (18 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * dp
                setColor(Color.parseColor("#0D1210"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
            alpha = 0f
            translationY = 48 * dp
        }
        val handle = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 3 * dp
                setColor(Color.parseColor("#3A4D44"))
            }
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
        }
        val titleTv = TextView(this).apply {
            text = existingName
            setTextColor(Color.WHITE)
            textSize = 17.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val urlTv = TextView(this).apply {
            text = existingUrl.removePrefix("https://").removePrefix("http://")
            setTextColor(Color.parseColor("#71717A"))
            textSize = 12f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (2 * dp).toInt()
                bottomMargin = (16 * dp).toInt()
            }
        }
        val dlg = AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(true)
            .create()
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (16 * dp).toInt() }
        }
        val editBtn = TextView(this).apply {
            text = "✎   Edit Shortcut"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 14.5f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#13201A"))
                setStroke((1 * dp).toInt(), Color.parseColor("#4410B981"))
            }
            setPadding(0, (13 * dp).toInt(), 0, (13 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (9 * dp).toInt() }
            setOnClickListener {
                dlg.dismiss()
                showAddHomeShortcutDialog(existingName, existingUrl)
            }
        }
        val removeBtn = TextView(this).apply {
            text = "✕   Remove from Home"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 14.5f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#241418"))
                setStroke((1 * dp).toInt(), Color.parseColor("#3DFCA5A5"))
            }
            setPadding(0, (13 * dp).toInt(), 0, (13 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * dp).toInt() }
            setOnClickListener {
                dlg.dismiss()
                val prefs = getSharedPreferences("melox_home_shortcuts", MODE_PRIVATE)
                val curArr = try {
                    JSONArray(prefs.getString("items", "[]") ?: "[]")
                } catch (_: Exception) { JSONArray() }
                val next = JSONArray()
                for (j in 0 until curArr.length()) {
                    val o = curArr.optJSONObject(j) ?: continue
                    if (o.optString("url") != existingUrl) next.put(o)
                }
                prefs.edit().putString("items", next.toString()).apply()
                renderHomeCustomShortcuts()
            }
        }
        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (10 * dp).toInt(), 0, (6 * dp).toInt())
            setOnClickListener { dlg.dismiss() }
        }
        root.addView(handle)
        root.addView(titleTv)
        root.addView(urlTv)
        root.addView(editBtn)
        root.addView(removeBtn)
        root.addView(cancelBtn)
        dlg.show()
        root.animate().alpha(1f).translationY(0f).setDuration(220L).start()
    }

    private fun showAddHomeShortcutDialog(initialName: String = "", initialUrl: String = "") {
        val dp = resources.displayMetrics.density
        val dlg = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt(), (18 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(Color.parseColor("#0D1210"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
        }
        val isEditing = initialUrl.isNotEmpty()
        val heading = TextView(this).apply {
            text = if (isEditing) "Edit Shortcut" else "Add to Home"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        }
        fun themedInput(hintText: String): EditText = EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setSingleLine(true)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#131A17"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
        val nameInput = themedInput("Name (e.g. Instagram)").apply { setText(initialName) }
        val urlInput = themedInput("Link / URL (e.g. instagram.com)").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(initialUrl)
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * dp).toInt() }
        }
        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#D4D4D8"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#1A1F1D"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2E3834"))
            }
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener { dlg.dismiss() }
        }
        val saveBtn = TextView(this).apply {
            text = "Save"
            setTextColor(Color.parseColor("#04150E"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (6 * dp).toInt()
            }
            setOnClickListener {
                val rawUrl = urlInput.text.toString().trim()
                if (rawUrl.isEmpty()) {
                    Toast.makeText(this@BrowserActivity, "Enter a link / URL", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else {
                    "https://$rawUrl"
                }
                val name = nameInput.text.toString().trim().ifEmpty {
                    rawUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
                }
                val prefs = getSharedPreferences("melox_home_shortcuts", MODE_PRIVATE)
                val arr = try {
                    JSONArray(prefs.getString("items", "[]") ?: "[]")
                } catch (_: Exception) { JSONArray() }
                val next = JSONArray()
                next.put(JSONObject().apply {
                    put("name", name)
                    put("url", fullUrl)
                })
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("url")
                    if (u != fullUrl && u != initialUrl) next.put(o)
                }
                prefs.edit().putString("items", next.toString()).apply()
                dlg.dismiss()
                renderHomeCustomShortcuts()
            }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(saveBtn)
        card.addView(heading)
        card.addView(nameInput)
        card.addView(urlInput)
        card.addView(btnRow)

        val wrap = FrameLayout(this).apply {
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            addView(card, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        dlg.setContentView(wrap)
        dlg.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dlg.show()
    }

    private fun showHomeChooser() {
        for (t in tabs) { t.returnToTabId = null }
        if (tabs.isNotEmpty() && activeTab.isPrivate) {
            purgePrivateTabsOnExit()
        } else if (tabs.isNotEmpty() && activeTab.url.isNotBlank()) {
            captureTabPreview(activeTab)
        }
        tabSwitcherOverlay.visibility = View.GONE
        toolbar.visibility = View.GONE
        ytMiniTab?.webView?.visibility = View.VISIBLE
        ytMiniPlayerCard?.visibility = View.GONE
        homeChooserContainer.visibility = View.VISIBLE
        findViewById<HomeCatView>(R.id.homeCatView)?.apply {
            bringToFront()
            shouldPlaySound = { !homePillIsPlaying }
            isMusicPlaying = { homePillIsPlaying }
            logoViewProvider = { findViewById(R.id.homeMeloxLogo) }
            activeSourceResId = resolveActiveCatSourceResId()
            activeSourceViewProvider = {
                val srcTab = lastMediaTab ?: ytMiniTab
                val mode = srcTab?.modeHomeUrl.orEmpty()
                val curUrl = srcTab?.url.orEmpty().lowercase()
                when {
                    lastMediaSourceKey == "ytm" || mode == HOME_URL || curUrl.contains("music.youtube.com") -> findViewById(R.id.cardYtMusic)
                    lastMediaSourceKey == "yt" || mode == YOUTUBE_URL || srcTab === ytMiniTab || curUrl.contains("youtube.com") -> findViewById(R.id.cardYouTube)
                    lastMediaSourceKey == "spotify" || mode == SPOTIFY_URL || curUrl.contains("spotify.com") -> findViewById(R.id.cardSpotify)
                    lastMediaSourceKey == "hdhub" || mode == HDHUB_URL || curUrl.contains("hdplay4u") -> findViewById(R.id.cardHdHub)
                    else -> null
                }
            }
            startAnimation()
        }
        sleepTimerOverlayBtn?.visibility = View.GONE
        updateTimerButtonsUi()
        refreshHomePillTimerLabel()
        homePillContainer?.visibility = if (homePillTitle.isNotBlank()) View.VISIBLE else View.GONE
        btnHomeOpenTabs.visibility = View.GONE
    }

    private fun ensureYtBrowseTabPrewarmed(initialUrl: String = YOUTUBE_URL) {
        if (ytBrowseTab != null) return
        val targetUrl = initialUrl.ifBlank { YOUTUBE_URL }
        ytBrowseTabLockedToUserSession = false
        val prewarm = createTab(isPrivate = false).apply {
            this.modeHomeUrl = YOUTUBE_URL
            this.url = targetUrl
            this.lastYtBrowseUrl = targetUrl
            webView.visibility = View.VISIBLE
        }
        webContainer.addView(
            prewarm.webView,
            0,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        prewarm.webView.loadUrl(targetUrl)
        ytBrowseTab = prewarm
        if (tabs.isNotEmpty()) {
            activeTab.webView.bringToFront()
        }
    }

    private fun openFromHome(url: String, showToolbar: Boolean, modeHomeUrl: String? = null) {
        if (modeHomeUrl != null) {
            val existingIdx = tabs.indexOfFirst { it.modeHomeUrl == modeHomeUrl }
            if (existingIdx != -1) {
                switchToTab(existingIdx)
                if (modeHomeUrl == YOUTUBE_URL) ensureYtBrowseTabPrewarmed()
                return
            }
        }
        if (activeTab.url.isNotBlank() || activeTab.modeHomeUrl != null) {
            val newTab = createTab(isPrivate = false)
            tabs.add(newTab)
            webContainer.addView(
                newTab.webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            switchToTab(tabs.lastIndex)
        }
        openDestination(url, showToolbar, modeHomeUrl)
        if (modeHomeUrl == YOUTUBE_URL) {
            ensureYtBrowseTabPrewarmed()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createTab(isPrivate: Boolean): BrowserTab {
        val tabId = nextTabId++
        var tabRef: BrowserTab? = null
        val wv = object : WebView(this) {
            override fun onWindowVisibilityChanged(visibility: Int) {
                val t = tabRef
                if (visibility != View.VISIBLE && t != null) {
                    super.onWindowVisibilityChanged(View.VISIBLE)
                } else {
                    super.onWindowVisibilityChanged(visibility)
                }
            }
        }
        val tab = BrowserTab(id = tabId, webView = wv, isPrivate = isPrivate)
        tabRef = tab

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = userAgentString.replace("; wv", "")
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
        }
        wv.isVerticalScrollBarEnabled = false
        wv.isHorizontalScrollBarEnabled = false
        wv.overScrollMode = View.OVER_SCROLL_NEVER
        CookieManager.getInstance().apply {
            setAcceptCookie(!isPrivate)
            setAcceptThirdPartyCookies(wv, !isPrivate)
        }
        wv.addJavascriptInterface(MediaBridge(tab.id), "MeloxMedia")

        wv.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            enqueueDownload(url, userAgent, contentDisposition, mimeType)
        }

        val swipeDensity = resources.displayMetrics.density
        var downX = 0f
        var downY = 0f
        var startedInPlayer = false
        var swipeMinimized = false
        var pullReady = false
        var pullTriggered = false
        var canPullRefresh = false
        val pullThresholdPx = maxOf(340f * swipeDensity, resources.displayMetrics.heightPixels * 0.42f)
        val pullShowPx = 115f * swipeDensity
        val pullBadge = TextView(this).apply {
            text = "↻"
            textSize = 18f
            setTextColor(Color.parseColor("#10B981"))
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#18181B"))
                setStroke((1 * swipeDensity).toInt(), Color.parseColor("#2E2E38"))
            }
            visibility = View.GONE
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                (38 * swipeDensity).toInt(),
                (38 * swipeDensity).toInt(),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = (14 * swipeDensity).toInt()
            }
        }
        webContainer.addView(pullBadge)
        fun hidePullBadge() {
            pullBadge.animate().cancel()
            pullBadge.animate().alpha(0f).setDuration(140L).withEndAction {
                pullBadge.visibility = View.GONE
                pullBadge.translationY = 0f
                pullBadge.rotation = 0f
                pullBadge.scaleX = 1.0f
                pullBadge.scaleY = 1.0f
                (pullBadge.background as? android.graphics.drawable.GradientDrawable)?.setStroke(
                    (1 * swipeDensity).toInt(),
                    Color.parseColor("#2E2E38")
                )
            }.start()
        }
        fun isAllowedPullRefresh(t: BrowserTab): Boolean {
            if (homeChooserContainer.visibility == View.VISIBLE || customView != null) return false
            val mode = t.modeHomeUrl ?: return true
            if (mode != HOME_URL && mode != YOUTUBE_URL && mode != SPOTIFY_URL) return true
            val cur = try { Uri.parse(t.url) } catch (_: Exception) { null }
            val p = cur?.path.orEmpty()
            return p.isEmpty() || p == "/" || p == "/home"
        }
        wv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    swipeMinimized = false
                    pullReady = false
                    pullTriggered = false
                    val isWatch = tab == activeTab &&
                        tab.modeHomeUrl == YOUTUBE_URL &&
                        customView == null &&
                        (tab.url.contains("/watch") || tab.url.contains("/shorts"))
                    startedInPlayer = isWatch && ev.y <= (v.height * 0.42f)
                    canPullRefresh = !startedInPlayer && tab == activeTab && v.scrollY <= 5 && isAllowedPullRefresh(tab)
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    startedInPlayer = false
                    canPullRefresh = false
                    pullReady = false
                    hidePullBadge()
                    tab.webView.evaluateJavascript(
                        "(function(){ window.__meloxMultiTouchCooldown = Date.now() + 2000; if (window.__meloxStop2xHold) window.__meloxStop2xHold(); })();",
                        null
                    )
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ev.pointerCount >= 2) {
                        startedInPlayer = false
                        canPullRefresh = false
                        pullReady = false
                        hidePullBadge()
                        tab.webView.evaluateJavascript(
                            "(function(){ window.__meloxMultiTouchCooldown = Date.now() + 2000; if (window.__meloxStop2xHold) window.__meloxStop2xHold(); })();",
                            null
                        )
                    } else if (startedInPlayer && !swipeMinimized && ev.pointerCount == 1) {
                        val dy = ev.y - downY
                        val dx = ev.x - downX
                        if (dy > 42f * swipeDensity && dy > kotlin.math.abs(dx) * 1.4f) {
                            swipeMinimized = true
                            startedInPlayer = false
                            val cancelEv = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                            v.onTouchEvent(cancelEv)
                            cancelEv.recycle()
                            v.post { handleYouTubeSwipeDown() }
                            return@setOnTouchListener true
                        }
                    } else if (canPullRefresh && ev.pointerCount == 1 && v.scrollY <= 5) {
                        val dy = ev.y - downY
                        val dx = ev.x - downX
                        if (dy > pullShowPx && dy > kotlin.math.abs(dx) * 1.5f) {
                            pullReady = true
                            val clamped = (dy - pullShowPx).coerceAtMost(pullThresholdPx - pullShowPx)
                            val frac = (clamped / (pullThresholdPx - pullShowPx)).coerceIn(0f, 1f)
                            pullBadge.visibility = View.VISIBLE
                            pullBadge.alpha = (0.35f + frac * 0.65f)
                            pullBadge.translationY = clamped * 0.36f
                            pullBadge.rotation = frac * 240f
                            pullBadge.bringToFront()
                            val armed = dy >= pullThresholdPx
                            if (armed != pullTriggered) {
                                pullTriggered = armed
                                pullBadge.scaleX = if (armed) 1.14f else 1.0f
                                pullBadge.scaleY = if (armed) 1.14f else 1.0f
                                (pullBadge.background as? android.graphics.drawable.GradientDrawable)?.setStroke(
                                    ((if (armed) 2f else 1f) * swipeDensity).toInt(),
                                    Color.parseColor(if (armed) "#10B981" else "#2E2E38")
                                )
                            }
                        } else if (dy < 0 && pullReady) {
                            pullReady = false
                            pullTriggered = false
                            hidePullBadge()
                        }
                    } else if (ev.pointerCount > 1) {
                        startedInPlayer = false
                        canPullRefresh = false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    startedInPlayer = false
                    if (ev.actionMasked == MotionEvent.ACTION_UP && pullTriggered && canPullRefresh && tab == activeTab) {
                        pullBadge.animate().rotationBy(360f).setDuration(350L).withEndAction { hidePullBadge() }.start()
                        softRefreshOrReload(tab)
                    } else if (pullReady) {
                        hidePullBadge()
                    }
                    canPullRefresh = false
                    pullReady = false
                    pullTriggered = false
                }
            }
            false
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame != true) return
                val failUrl = request.url?.toString() ?: tab.url
                if (!failUrl.startsWith("http")) return
                val errMsg = error?.description?.toString()?.ifBlank { "Connection timed out" } ?: "Connection timed out"
                val safeUrl = failUrl.replace("\"", "&quot;").replace("'", "\\'")
                val html = """
                    <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>
                      body{margin:0;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;background:#09090B;color:#F4F4F5;font-family:system-ui,-apple-system,sans-serif;text-align:center;padding:24px;box-sizing:border-box}
                      .icon{font-size:44px;margin-bottom:14px;opacity:.9}
                      h2{margin:0 0 8px;font-size:20px}
                      p{margin:0 0 6px;color:#A1A1AA;font-size:13.5px;word-break:break-all;max-width:320px}
                      .code{color:#71717A;font-size:12px;margin-bottom:22px}
                      button{background:#10B981;color:#04150E;border:none;border-radius:999px;padding:12px 28px;font-size:14.5px;font-weight:700;cursor:pointer}
                    </style></head><body>
                      <div class="icon">⟳</div>
                      <h2>Page couldn't load</h2>
                      <p>$safeUrl</p>
                      <div class="code">$errMsg</div>
                      <button onclick="location.replace('$safeUrl')">Refresh</button>
                    </body></html>
                """.trimIndent()
                view?.loadDataWithBaseURL(failUrl, html, "text/html", "UTF-8", failUrl)
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
                val isMain = request?.isForMainFrame ?: false
                if (ShieldsBlocker.shouldBlock(request?.url, pageHost, isMain)) {
                    return ShieldsBlocker.emptyResponse(request?.url)
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val raw = request?.url?.toString() ?: return false
                if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
                    if (raw.startsWith("intent://")) {
                        try {
                            val parsed = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
                            val fallback = parsed.getStringExtra("browser_fallback_url")
                            if (!fallback.isNullOrBlank()) {
                                view?.loadUrl(fallback)
                            }
                        } catch (_: Exception) {}
                    }
                    return true
                }
                val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
                val targetHost = request?.url?.host
                val isCrossDomain = !pageHost.isNullOrBlank() && !targetHost.isNullOrBlank() &&
                    !targetHost.equals(pageHost, ignoreCase = true) &&
                    !targetHost.endsWith(".$pageHost", ignoreCase = true)
                val isRedirect = request?.isRedirect ?: false
                val reqUri = request?.url
                if (ShieldsBlocker.shouldBlock(reqUri, pageHost, isMainFrame = !isCrossDomain) ||
                    (isCrossDomain && ShieldsBlocker.isAdRedirect(reqUri, pageHost, isRedirect))
                ) {
                    val unwrapped = ShieldsBlocker.unwrapRedirectUrl(reqUri)
                    if (!unwrapped.isNullOrBlank() && unwrapped != raw) {
                        view?.loadUrl(unwrapped)
                    }
                    return true
                }
                if (tab.isPrivate && isLoginUrl(raw)) {
                    Toast.makeText(
                        this@BrowserActivity,
                        "Private Tab: Account login is disabled",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }
                val cleaned = ShieldsBlocker.stripTrackingParams(raw)
                val isCustomShortcut = tab.modeHomeUrl != null &&
                    tab.modeHomeUrl != HOME_URL &&
                    tab.modeHomeUrl != YOUTUBE_URL &&
                    tab.modeHomeUrl != SPOTIFY_URL
                if (isCustomShortcut && isCrossDomain && request?.hasGesture() == true) {
                    val newTab = createTab(isPrivate = false).apply {
                        url = cleaned
                        returnToTabId = tab.id
                    }
                    tabs.add(newTab)
                    webContainer.addView(
                        newTab.webView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    switchToTab(tabs.lastIndex)
                    newTab.webView.loadUrl(cleaned)
                    return true
                }
                if (cleaned != raw) {
                    view?.loadUrl(cleaned)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                ShieldsBlocker.resetCount()
                tab.url = url ?: ""
                updateLastYtBrowseUrl(tab, url)
                if (tab == activeTab) updateTimerButtonsUi()
                if (tab == activeTab && tab.modeHomeUrl == YOUTUBE_URL && ytMiniTab != null &&
                    (url?.contains("/watch") == true || url?.contains("/shorts/") == true)
                ) {
                    closeYtMiniPlayer()
                }
                if (tab == activeTab && tab.modeHomeUrl == null) {
                    if (!url.isNullOrBlank() && url != "https://melox.local/") {
                        urlBar.setText(url)
                    } else {
                        urlBar.setText("")
                    }
                }
                if (tab == activeTab) {
                    if (!tab.hasLoadedOnce &&
                        homeChooserContainer.visibility != View.VISIBLE &&
                        (tab.modeHomeUrl == HOME_URL || tab.modeHomeUrl == YOUTUBE_URL || tab.modeHomeUrl == SPOTIFY_URL)
                    ) {
                        showMediaLoadingSkeleton()
                    }
                }
                injectBackgroundAndAdBlockScripts(tab)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) {
                    tab.url = url
                    updateLastYtBrowseUrl(tab, url)
                    if (tab == activeTab) updateTimerButtonsUi()
                    if (tab == activeTab && tab.modeHomeUrl == YOUTUBE_URL && ytMiniTab != null &&
                        (url.contains("/watch") || url.contains("/shorts/"))
                    ) {
                        closeYtMiniPlayer()
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                tab.url = url ?: ""
                updateLastYtBrowseUrl(tab, url)
                if (tab == activeTab) {
                    if (tab.modeHomeUrl == null && !url.isNullOrBlank() && url != "https://melox.local/") {
                        urlBar.setText(url)
                    }
                    injectMediaSessionObserver()
                    updateTimerButtonsUi()
                }
                injectBackgroundAndAdBlockScripts(tab)
                if (tab == activeTab && (tab.modeHomeUrl == HOME_URL || tab.modeHomeUrl == YOUTUBE_URL || tab.modeHomeUrl == SPOTIFY_URL)) {
                    pollMediaContentReady(tab, 0)
                }
                if (!tab.isPrivate) {
                    CookieManager.getInstance().flush()
                    if (tab.modeHomeUrl == null &&
                        !url.isNullOrBlank() &&
                        url != "https://melox.local/" &&
                        url.startsWith("http") &&
                        !url.contains("youtube.com")
                    ) {
                        recordHistory(tab.title.ifBlank { url }, url)
                        saveBrowserTabs()
                    }
                }
                view?.postDelayed({ captureTabPreview(tab) }, 350L)
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                return false
            }

            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                val msg = consoleMessage?.message() ?: return false
                if (activeTab.modeHomeUrl == SPOTIFY_URL &&
                    consoleMessage.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR &&
                    Regex("drm|eme|widevine|key.?system|protected|license|playback|audio|media|autoplay", RegexOption.IGNORE_CASE).containsMatchIn(msg)
                ) {
                    val now = System.currentTimeMillis()
                    if (now - lastSpotifyErrToastAt > 4000L) {
                        lastSpotifyErrToastAt = now
                        runOnUiThread {
                            Toast.makeText(this@BrowserActivity, "Spotify: ${msg.take(120)}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                if (request == null) return
                val protectedMedia = android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                if (request.resources.contains(protectedMedia)) {
                    runOnUiThread { try { request.grant(request.resources) } catch (_: Exception) {} }
                } else {
                    super.onPermissionRequest(request)
                }
            }

            override fun onJsBeforeUnload(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.confirm()
                return true
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (tab != activeTab) return
                val isMediaSpa = tab.modeHomeUrl != null
                if (isMediaSpa) {
                    progressBar.visibility = View.GONE
                    if (newProgress >= 100) tab.hasLoadedOnce = true
                    return
                }
                if (homeChooserContainer.visibility == View.VISIBLE) {
                    progressBar.visibility = View.GONE
                    if (newProgress >= 100) tab.hasLoadedOnce = true
                    return
                }
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                    if (newProgress >= 100) tab.hasLoadedOnce = true
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank() && title != "about:blank") {
                    tab.title = title
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null || customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                var videoScale = 1.00f
                val dp = resources.displayMetrics.density
                val zoomBadge = TextView(this@BrowserActivity).apply {
                    text = "1.00x"
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding((14 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
                    setBackgroundResource(R.drawable.bg_url_pill)
                    visibility = View.GONE
                }
                val hideBadgeRunnable = Runnable { zoomBadge.visibility = View.GONE }

                val container = object : FrameLayout(this@BrowserActivity) {
                    private val scaleDetector = ScaleGestureDetector(
                        context,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                videoScale = (videoScale * detector.scaleFactor).coerceIn(1.00f, 2.00f)
                                val scaleStr = String.format(java.util.Locale.US, "%.2f", videoScale)
                                zoomBadge.removeCallbacks(hideBadgeRunnable)
                                zoomBadge.text = "${scaleStr}x"
                                zoomBadge.visibility = View.VISIBLE
                                val css = if (videoScale > 1.005f) {
                                    "video, video.html5-main-video, #movie_player video { transform: scale($scaleStr) !important; transform-origin: center center !important; }"
                                } else {
                                    ""
                                }
                                webView.evaluateJavascript(
                                    "(function(){ var s=document.getElementById('__melox_video_zoom'); if(!s){ s=document.createElement('style'); s.id='__melox_video_zoom'; document.head.appendChild(s); } s.textContent='$css'; })();",
                                    null
                                )
                                return true
                            }

                            override fun onScaleEnd(detector: ScaleGestureDetector) {
                                zoomBadge.postDelayed(hideBadgeRunnable, 900L)
                            }
                        }
                    )

                    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                        scaleDetector.onTouchEvent(ev)
                        if (ev.pointerCount >= 2 || scaleDetector.isInProgress) {
                            return true
                        }
                        return super.dispatchTouchEvent(ev)
                    }
                }.apply {
                    setBackgroundColor(Color.BLACK)
                    addView(
                        view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    addView(
                        zoomBadge,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        ).apply {
                            topMargin = (20 * dp).toInt()
                        }
                    )
                }
                fullscreenContainer = container
                (window.decorView as ViewGroup).addView(
                    container,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }
        }
        return tab
    }

    private fun enqueueDownload(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        if (url.isNullOrBlank()) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, "Unsupported download URL", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                setTitle(fileName)
                setDescription("Downloading via Melox Player")
                try {
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
                } catch (_: Exception) {
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                }
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            val dmId = dm.enqueue(request)
            recordDownload(fileName, url, dmId)
            startDownloadProgressTracker()
            Toast.makeText(this, "Downloading $fileName...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Download failed: ${e.message ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }

    private val downloadSpeedSamples = HashMap<Long, Pair<Long, Long>>()
    private val downloadTrackerHandler = Handler(Looper.getMainLooper())
    private var downloadTrackerRunnable: Runnable? = null
    private var activeDownloadsDialogUpdater: (() -> Unit)? = null

    private data class DownloadProgressInfo(
        val status: Int,
        val downloaded: Long,
        val total: Long,
        val speedBytesPerSec: Long,
        val percent: Int
    )

    private fun formatByteSize(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format("%.2f GB", gb)
    }

    private fun queryDownloadProgress(dm: DownloadManager, dmId: Long): DownloadProgressInfo? {
        if (dmId <= 0L) return null
        val cursor = try {
            dm.query(DownloadManager.Query().setFilterById(dmId))
        } catch (_: Exception) {
            null
        } ?: return null
        cursor.use { c ->
            if (!c.moveToFirst()) return null
            val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val dlIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val status = if (statusIdx >= 0) c.getInt(statusIdx) else DownloadManager.STATUS_PENDING
            val downloaded = if (dlIdx >= 0) c.getLong(dlIdx).coerceAtLeast(0L) else 0L
            val total = if (totIdx >= 0) c.getLong(totIdx) else -1L
            val now = System.currentTimeMillis()
            val prev = downloadSpeedSamples[dmId]
            var speed = 0L
            if (status == DownloadManager.STATUS_RUNNING) {
                if (prev != null && now > prev.second) {
                    val dtMs = (now - prev.second).coerceAtLeast(250L)
                    val delta = (downloaded - prev.first).coerceAtLeast(0L)
                    speed = (delta * 1000L) / dtMs
                }
                downloadSpeedSamples[dmId] = downloaded to now
            } else {
                downloadSpeedSamples.remove(dmId)
            }
            val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
            return DownloadProgressInfo(status, downloaded, total, speed, percent)
        }
    }

    private fun ensureDownloadNotificationChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel("melox_downloads_ch") == null) {
            val ch = NotificationChannel(
                "melox_downloads_ch",
                "Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun startDownloadProgressTracker() {
        if (downloadTrackerRunnable != null) return
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureDownloadNotificationChannel(nm)

        val task = object : Runnable {
            override fun run() {
                val prefs = getSharedPreferences("melox_downloads", MODE_PRIVATE)
                val raw = prefs.getString("items", "[]") ?: "[]"
                val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
                var hasActive = false
                var prefsChanged = false

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val dmId = obj.optLong("dmId", -1L)
                    if (dmId <= 0L) continue
                    val info = queryDownloadProgress(dm, dmId) ?: continue
                    val title = obj.optString("title", "Download")
                    val notifId = (dmId % 100000L).toInt() + 4000

                    when (info.status) {
                        DownloadManager.STATUS_RUNNING,
                        DownloadManager.STATUS_PENDING,
                        DownloadManager.STATUS_PAUSED -> {
                            hasActive = true
                            val totalText = if (info.total > 0L) formatByteSize(info.total) else "..."
                            val speedText = if (info.status == DownloadManager.STATUS_PAUSED) {
                                "Paused"
                            } else if (info.speedBytesPerSec > 0L) {
                                "${formatByteSize(info.speedBytesPerSec)}/s"
                            } else {
                                "Starting..."
                            }
                            val line = if (info.total > 0L) {
                                "${info.percent}% • ${formatByteSize(info.downloaded)} / $totalText • $speedText"
                            } else {
                                "${formatByteSize(info.downloaded)} • $speedText"
                            }
                            val notif = NotificationCompat.Builder(this@BrowserActivity, "melox_downloads_ch")
                                .setSmallIcon(android.R.drawable.stat_sys_download)
                                .setContentTitle(title)
                                .setContentText(line)
                                .setProgress(100, info.percent, info.total <= 0L)
                                .setOngoing(true)
                                .setOnlyAlertOnce(true)
                                .build()
                            try { nm.notify(notifId, notif) } catch (_: SecurityException) {}
                        }
                        DownloadManager.STATUS_SUCCESSFUL,
                        DownloadManager.STATUS_FAILED -> {
                            if (!obj.optBoolean("notified", false)) {
                                obj.put("notified", true)
                                prefsChanged = true
                                val doneText = if (info.status == DownloadManager.STATUS_SUCCESSFUL) {
                                    "Completed • ${formatByteSize(info.total.coerceAtLeast(info.downloaded))}"
                                } else {
                                    "Download failed"
                                }
                                val notif = NotificationCompat.Builder(this@BrowserActivity, "melox_downloads_ch")
                                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                                    .setContentTitle(title)
                                    .setContentText(doneText)
                                    .setProgress(0, 0, false)
                                    .setOngoing(false)
                                    .setAutoCancel(true)
                                    .build()
                                try { nm.notify(notifId, notif) } catch (_: SecurityException) {}
                            }
                        }
                    }
                }
                if (prefsChanged) {
                    prefs.edit().putString("items", arr.toString()).apply()
                }
                activeDownloadsDialogUpdater?.invoke()
                if (hasActive) {
                    downloadTrackerHandler.postDelayed(this, 1000L)
                } else {
                    downloadTrackerRunnable = null
                }
            }
        }
        downloadTrackerRunnable = task
        downloadTrackerHandler.post(task)
    }

    private fun recordJsonEntry(prefsName: String, title: String, url: String, maxItems: Int = 50, dmId: Long = -1L) {
        val prefs = getSharedPreferences(prefsName, MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val updated = JSONArray()
        updated.put(JSONObject().apply {
            put("title", title)
            put("url", url)
            put("ts", System.currentTimeMillis())
            if (dmId > 0L) put("dmId", dmId)
        })
        for (i in 0 until arr.length()) {
            if (updated.length() >= maxItems) break
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("url") != url) {
                updated.put(obj)
            }
        }
        prefs.edit().putString("items", updated.toString()).apply()
    }

    private fun recordDownload(fileName: String, url: String, dmId: Long = -1L) {
        recordJsonEntry("melox_downloads", fileName, url, 40, dmId)
    }

    private fun recordHistory(title: String, url: String) {
        recordJsonEntry("melox_history", title, url, 60)
    }

    private fun formatDateSectionHeader(ts: Long): String {
        if (ts <= 0L) return "Earlier"
        val calItem = java.util.Calendar.getInstance().apply { timeInMillis = ts }
        val calToday = java.util.Calendar.getInstance()
        val calYesterday = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val fmt = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
        val dateStr = fmt.format(java.util.Date(ts))
        return when {
            calItem.get(java.util.Calendar.YEAR) == calToday.get(java.util.Calendar.YEAR) &&
                calItem.get(java.util.Calendar.DAY_OF_YEAR) == calToday.get(java.util.Calendar.DAY_OF_YEAR) ->
                "Today - $dateStr"
            calItem.get(java.util.Calendar.YEAR) == calYesterday.get(java.util.Calendar.YEAR) &&
                calItem.get(java.util.Calendar.DAY_OF_YEAR) == calYesterday.get(java.util.Calendar.DAY_OF_YEAR) ->
                "Yesterday - $dateStr"
            else -> dateStr
        }
    }

    private fun showSavedListDialog(titleText: String, prefsName: String, emptyMsg: String, allowOpenDownloads: Boolean = false) {
        val prefs = getSharedPreferences(prefsName, MODE_PRIVATE)
        val dp = resources.displayMetrics.density
        val padH = (16 * dp).toInt()
        val bgColor = Color.parseColor("#09090B")
        val dividerColor = Color.parseColor("#1F2028")

        val dialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            insets
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, (14 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
        }
        val hdr = TextView(this).apply {
            text = titleText
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val searchBox = EditText(this).apply {
            hint = "Search $titleText..."
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            textSize = 14f
            visibility = View.GONE
            setBackgroundResource(R.drawable.bg_chip_default)
            setPadding((14 * dp).toInt(), (9 * dp).toInt(), (14 * dp).toInt(), (9 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = padH
                marginEnd = padH
                bottomMargin = (8 * dp).toInt()
            }
        }
        val searchBtn = TextView(this).apply {
            text = "🔍"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            setOnClickListener {
                if (searchBox.visibility == View.VISIBLE) {
                    searchBox.setText("")
                    searchBox.visibility = View.GONE
                } else {
                    searchBox.visibility = View.VISIBLE
                    searchBox.requestFocus()
                }
            }
        }
        val timerBtn = TextView(this).apply {
            text = "⏱"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13f
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#B3000000"))
            }
            layoutParams = FrameLayout.LayoutParams(
                (30 * dp).toInt(),
                (30 * dp).toInt(),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = (6 * dp).toInt()
            }
            setOnClickListener {
                showSleepTimerPickerDialog()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            setOnClickListener { dialog.dismiss() }
        }
        topBar.addView(hdr)
        topBar.addView(searchBtn)
        topBar.addView(closeBtn)
        root.addView(topBar)
        root.addView(searchBox)

        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, (4 * dp).toInt(), padH, (12 * dp).toInt())
        }
        val dm = if (allowOpenDownloads) getSystemService(DOWNLOAD_SERVICE) as DownloadManager else null
        val downloadRowHolders = mutableListOf<Triple<Long, TextView, ProgressBar>>()

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * dp).toInt(), 0, (24 * dp).toInt())
        }
        scroll.addView(list)

        var renderList: (String) -> Unit = {}

        if (allowOpenDownloads) {
            actionBar.addView(TextView(this).apply {
                text = "Open System Downloads"
                setTextColor(Color.parseColor("#8AB4F8"))
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    dialog.dismiss()
                    try {
                        startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                    } catch (_: Exception) {}
                }
            })
            actionBar.addView(TextView(this).apply {
                text = "Clear list"
                setTextColor(Color.parseColor("#EF4444"))
                textSize = 13f
                setOnClickListener {
                    prefs.edit().remove("items").apply()
                    renderList(searchBox.text.toString())
                    Toast.makeText(this@BrowserActivity, "Downloads list cleared", Toast.LENGTH_SHORT).show()
                }
            })
        } else {
            actionBar.addView(TextView(this).apply {
                text = if (prefsName == "melox_history") "Delete browsing data..." else "Delete all bookmarks..."
                setTextColor(Color.parseColor("#8AB4F8"))
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setOnClickListener {
                    val curArr = try { JSONArray(prefs.getString("items", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
                    if (curArr.length() == 0) {
                        Toast.makeText(this@BrowserActivity, emptyMsg, Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    if (prefsName != "melox_history") {
                        prefs.edit().remove("items").apply()
                        renderList(searchBox.text.toString())
                        Toast.makeText(this@BrowserActivity, "Cleared", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val options = arrayOf("Last 1 Hour", "Last 24 Hours", "Delete All")
                    AlertDialog.Builder(this@BrowserActivity)
                        .setTitle("Delete History")
                        .setItems(options) { _, which ->
                            val now = System.currentTimeMillis()
                            when (which) {
                                0, 1 -> {
                                    val cutoff = now - if (which == 0) 3_600_000L else 86_400_000L
                                    val kept = JSONArray()
                                    for (k in 0 until curArr.length()) {
                                        val obj = curArr.optJSONObject(k) ?: continue
                                        val ts = obj.optLong("ts", 0L)
                                        if (ts < cutoff) kept.put(obj)
                                    }
                                    prefs.edit().putString("items", kept.toString()).apply()
                                    renderList(searchBox.text.toString())
                                    Toast.makeText(
                                        this@BrowserActivity,
                                        if (which == 0) "Deleted last 1 hour history" else "Deleted last 24 hours history",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                2 -> {
                                    prefs.edit().remove("items").apply()
                                    renderList(searchBox.text.toString())
                                    Toast.makeText(this@BrowserActivity, "All history deleted", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            })
        }
        root.addView(actionBar)
        root.addView(View(this).apply {
            setBackgroundColor(dividerColor)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt())
        })
        root.addView(scroll)

        val refreshDownloadRows = {
            if (allowOpenDownloads && dm != null) {
                for ((dmId, subTv, pb) in downloadRowHolders) {
                    val info = queryDownloadProgress(dm, dmId)
                    if (info == null) {
                        pb.visibility = View.GONE
                    } else {
                        when (info.status) {
                            DownloadManager.STATUS_RUNNING,
                            DownloadManager.STATUS_PENDING,
                            DownloadManager.STATUS_PAUSED -> {
                                pb.visibility = View.VISIBLE
                                pb.isIndeterminate = info.total <= 0L
                                pb.progress = info.percent
                                val totalTxt = if (info.total > 0L) formatByteSize(info.total) else "..."
                                val spdTxt = if (info.status == DownloadManager.STATUS_PAUSED) "Paused" else if (info.speedBytesPerSec > 0L) "${formatByteSize(info.speedBytesPerSec)}/s" else "Starting..."
                                subTv.text = if (info.total > 0L) {
                                    "${info.percent}% • ${formatByteSize(info.downloaded)} / $totalTxt • $spdTxt"
                                } else {
                                    "${formatByteSize(info.downloaded)} • $spdTxt"
                                }
                            }
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                pb.visibility = View.VISIBLE
                                pb.isIndeterminate = false
                                pb.progress = 100
                                subTv.text = "Completed • ${formatByteSize(info.total.coerceAtLeast(info.downloaded))}"
                            }
                            DownloadManager.STATUS_FAILED -> {
                                pb.visibility = View.GONE
                                subTv.text = "Failed"
                            }
                        }
                    }
                }
            }
        }

        renderList = { queryText ->
            list.removeAllViews()
            downloadRowHolders.clear()
            val arr = try { JSONArray(prefs.getString("items", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            val q = queryText.trim().lowercase()
            var shown = 0
            var lastDateHeader = ""

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val t = obj.optString("title", "Page")
                val u = obj.optString("url", "")
                val ts = obj.optLong("ts", 0L)
                val dmId = obj.optLong("dmId", -1L)
                if (q.isNotEmpty() && !t.lowercase().contains(q) && !u.lowercase().contains(q)) continue

                val dateHeader = formatDateSectionHeader(ts)
                if (dateHeader != lastDateHeader) {
                    lastDateHeader = dateHeader
                    list.addView(TextView(this).apply {
                        text = dateHeader
                        setTextColor(Color.parseColor("#9CA3AF"))
                        textSize = 13f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setPadding(padH, (14 * dp).toInt(), padH, (8 * dp).toInt())
                    })
                }

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(padH, (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
                    setOnClickListener {
                        dialog.dismiss()
                        if (allowOpenDownloads) {
                            try {
                                startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                            } catch (_: Exception) {}
                        } else if (u.isNotBlank()) {
                            webView.loadUrl(u)
                        }
                    }
                }

                val hostLabel = try {
                    Uri.parse(u).host?.removePrefix("www.") ?: u
                } catch (_: Exception) { u }
                val badgeChar = if (allowOpenDownloads) "⬇" else hostLabel.firstOrNull()?.uppercaseChar()?.toString() ?: "M"
                val badge = TextView(this).apply {
                    text = badgeChar
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.parseColor("#1E202B"))
                    }
                    layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()).apply {
                        marginEnd = (14 * dp).toInt()
                    }
                }

                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(this).apply {
                    text = t
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val subTv = TextView(this).apply {
                    text = hostLabel
                    setTextColor(Color.parseColor("#9CA3AF"))
                    textSize = 12f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                textCol.addView(subTv)
                if (allowOpenDownloads && dmId > 0L) {
                    val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        progress = 0
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (4 * dp).toInt()
                        ).apply { topMargin = (6 * dp).toInt() }
                    }
                    textCol.addView(pb)
                    downloadRowHolders.add(Triple(dmId, subTv, pb))
                }

                val delBtn = TextView(this).apply {
                    text = "✕"
                    setTextColor(Color.parseColor("#9CA3AF"))
                    textSize = 17f
                    setPadding((12 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
                    setOnClickListener {
                        if (allowOpenDownloads && dmId > 0L) {
                            try { dm?.remove(dmId) } catch (_: Exception) {}
                            try {
                                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                                nm.cancel((dmId % 100000L).toInt() + 4000)
                            } catch (_: Exception) {}
                        }
                        val updated = JSONArray()
                        for (j in 0 until arr.length()) {
                            if (j != i) updated.put(arr.get(j))
                        }
                        prefs.edit().putString("items", updated.toString()).apply()
                        renderList(searchBox.text.toString())
                    }
                }
                row.addView(badge)
                row.addView(textCol)
                row.addView(delBtn)
                list.addView(row)
                shown++
            }

            if (shown == 0) {
                list.addView(TextView(this).apply {
                    text = if (q.isNotEmpty()) "No matching results" else emptyMsg
                    setTextColor(Color.parseColor("#71717A"))
                    textSize = 14f
                    setPadding(padH, (24 * dp).toInt(), padH, (12 * dp).toInt())
                })
            }

            if (allowOpenDownloads && downloadRowHolders.isNotEmpty()) {
                refreshDownloadRows()
            }
        }

        searchBox.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        renderList("")
        if (allowOpenDownloads && downloadRowHolders.isNotEmpty()) {
            activeDownloadsDialogUpdater = refreshDownloadRows
            dialog.setOnDismissListener { activeDownloadsDialogUpdater = null }
            startDownloadProgressTracker()
        }
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(bgColor))
            statusBarColor = bgColor
            navigationBarColor = bgColor
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        dialog.show()
    }

    private fun showFindInPageDialog() {
        val dp = resources.displayMetrics.density
        val pad = (18 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.bg_donation_dialog)
        }
        root.addView(TextView(this).apply {
            text = "Find in Page"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        val input = EditText(this).apply {
            hint = "Enter text to find..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#71717A"))
            setBackgroundResource(R.drawable.bg_url_pill)
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * dp).toInt() }
        }
        root.addView(input)

        val dialog = AlertDialog.Builder(this).setView(root).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * dp).toInt() }
        }
        row.addView(Button(this).apply {
            text = "Find"
            isAllCaps = false
            setTextColor(Color.parseColor("#09090B"))
            setBackgroundResource(R.drawable.bg_chip_selected)
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply { marginEnd = (6 * dp).toInt() }
            setOnClickListener {
                val q = input.text.toString().trim()
                if (q.isNotEmpty()) webView.findAllAsync(q)
            }
        })
        row.addView(Button(this).apply {
            text = "Next"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_chip_default)
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply { marginEnd = (6 * dp).toInt() }
            setOnClickListener { webView.findNext(true) }
        })
        row.addView(Button(this).apply {
            text = "Clear"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_chip_default)
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f)
            setOnClickListener {
                webView.clearMatches()
                dialog.dismiss()
            }
        })
        root.addView(row)
        dialog.show()
    }

    private fun showBrowserMenu() {
        val dp = resources.displayMetrics.density
        val pad = (12 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.bg_donation_dialog)
        }
        val dialog = AlertDialog.Builder(this).setView(root).create()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM or Gravity.END)
            attributes = attributes.apply {
                width = (280 * dp).toInt()
                x = (10 * dp).toInt()
                y = (62 * dp).toInt()
            }
        }

        // Top Chrome-style quick-action icon row: Back | Forward | Reload | Bookmark | Share
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_chip_default)
            setPadding((4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * dp).toInt() }
        }

        fun addQuickIcon(symbol: String, enabled: Boolean = true, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = symbol
                gravity = Gravity.CENTER
                setTextColor(if (enabled) Color.WHITE else Color.parseColor("#52525B"))
                textSize = 18.5f
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = enabled
                if (enabled) {
                    setOnClickListener {
                        dialog.dismiss()
                        onClick()
                    }
                }
            }
            topRow.addView(tv)
        }

        addQuickIcon("←", webView.canGoBack()) {
            webView.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
            webView.goBack()
            webView.postDelayed({ webView.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 800L)
        }
        addQuickIcon("→", webView.canGoForward()) { webView.goForward() }
        addQuickIcon("↻") { softRefreshOrReload(activeTab) }
        addQuickIcon("★") {
            val u = webView.url
            if (!u.isNullOrBlank() && u.startsWith("http")) {
                recordJsonEntry("melox_bookmarks", activeTab.title.ifBlank { u }, u, 50)
                Toast.makeText(this, "Bookmarked!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            }
        }
        addQuickIcon("↗") {
            val u = webView.url
            if (!u.isNullOrBlank() && u.startsWith("http")) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, u)
                }
                startActivity(Intent.createChooser(share, "Share link"))
            }
        }
        root.addView(topRow)

        fun addMenuItem(label: String, colorHex: String = "#F4F4F5", onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(colorHex))
                textSize = 15.5f
                setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            root.addView(tv)
        }

        addMenuItem("+   New Tab") { openNewTab(isPrivate = false) }
        addMenuItem("🕶   New Private Tab", "#E9D5FF") { openNewTab(isPrivate = true) }
        addMenuItem("⬇   Downloads") {
            showSavedListDialog("Downloads", "melox_downloads", "No downloads yet.", allowOpenDownloads = true)
        }
        addMenuItem("📑   Bookmarks") {
            showSavedListDialog("Bookmarks", "melox_bookmarks", "No bookmarks yet.")
        }
        addMenuItem("🕘   History") {
            showSavedListDialog("History", "melox_history", "No history yet.")
        }
        addMenuItem("🔍   Find in Page") {
            showFindInPageDialog()
        }
        val deskLabel = if (activeTab.isDesktopMode) "✓   Desktop Site (On)" else "🖥   Desktop Site"
        addMenuItem(deskLabel, if (activeTab.isDesktopMode) "#34D399" else "#F4F4F5") {
            activeTab.isDesktopMode = !activeTab.isDesktopMode
            webView.settings.apply {
                userAgentString = if (activeTab.isDesktopMode) {
                    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                } else {
                    WebSettings.getDefaultUserAgent(this@BrowserActivity).replace("; wv", "")
                }
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            webView.setInitialScale(0)
            val curUrl = webView.url ?: ""
            if (activeTab.isDesktopMode && (curUrl.startsWith("https://m.") || curUrl.startsWith("http://m."))) {
                webView.loadUrl(curUrl.replace("://m.", "://www."))
            } else {
                webView.reload()
            }
        }
        addMenuItem("🧹   Clear Cache") {
            webView.clearCache(true)
            Toast.makeText(this, "Cache cleared", Toast.LENGTH_SHORT).show()
        }
        addMenuItem("🏠   Home Screen") {
            showHomeChooser()
        }

        dialog.show()
    }

    private fun isLoginUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("accounts.google.") ||
            lower.contains("accounts.youtube.") ||
            lower.contains("/servicelogin") ||
            lower.contains("/signin") ||
            lower.contains("login.")
    }

    private fun updateTabBadge() {
        val browserCount = tabs.count { it.modeHomeUrl == null }.coerceAtLeast(1)
        btnTabs.text = browserCount.toString()
        if (tabs.isNotEmpty() && activeTab.isPrivate) {
            btnTabs.setBackgroundResource(R.drawable.bg_tab_count_private)
            btnTabs.setTextColor(Color.parseColor("#E9D5FF"))
        } else {
            btnTabs.setBackgroundResource(R.drawable.bg_tab_count)
            btnTabs.setTextColor(Color.parseColor("#F4F4F5"))
        }
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        val targetTab = tabs[index]
        val prevTab = if (tabs.isNotEmpty() && activeTabIndex in tabs.indices) tabs[activeTabIndex] else null
        if (prevTab != null && prevTab.isPrivate && prevTab !== targetTab) {
            destroyPrivateTabData(prevTab.webView)
            webContainer.removeView(prevTab.webView)
            prevTab.webView.destroy()
            tabs.remove(prevTab)
        }
        val newIndex = tabs.indexOf(targetTab)
        if (newIndex < 0) return
        activeTabIndex = newIndex
        tabs.forEachIndexed { i, tab ->
            tab.webView.visibility = if (i == newIndex) View.VISIBLE else View.GONE
        }
        val tab = activeTab
        CookieManager.getInstance().apply {
            setAcceptCookie(!tab.isPrivate)
            setAcceptThirdPartyCookies(tab.webView, !tab.isPrivate)
        }
        homeChooserContainer.visibility = View.GONE
        toolbar.visibility = if (tab.modeHomeUrl == null) View.VISIBLE else View.GONE
        val allowZoom = tab.modeHomeUrl == null
        tab.webView.settings.setSupportZoom(allowZoom)
        tab.webView.settings.builtInZoomControls = allowZoom
        val u = tab.url
        if (tab.webView.url.isNullOrBlank() && u.startsWith("http") && u != "https://melox.local/") {
            tab.webView.loadUrl(u)
        }
        urlBar.setText(if (tab.modeHomeUrl == null && u.isNotBlank() && u != "https://melox.local/") u else "")
        updateTabBadge()
        if (ytMiniTab != null && tab.modeHomeUrl == YOUTUBE_URL) {
            ytMiniTab?.webView?.visibility = View.VISIBLE
            ytMiniTab?.webView?.bringToFront()
            ytMiniPlayerCard?.visibility = View.VISIBLE
            ytMiniPlayerCard?.bringToFront()
        } else {
            ytMiniTab?.webView?.visibility = View.GONE
            ytMiniPlayerCard?.visibility = View.GONE
        }
        updateTimerButtonsUi()
    }

    private var ytMiniTab: BrowserTab? = null
    private var ytBrowseTab: BrowserTab? = null
    private var ytBrowseTabLockedToUserSession: Boolean = false
    private var ytMiniPlayerCard: FrameLayout? = null
    private var ytMiniPlayPauseBtn: TextView? = null
    private var ytMiniPaused = false
    private var lastSpotifyErrToastAt = 0L

    private fun ensureYtMiniPlayerCard(): FrameLayout {
        ytMiniPlayerCard?.let { return it }
        val dp = resources.displayMetrics.density
        val card = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.TRANSPARENT)
                setStroke((1 * dp).toInt(), Color.parseColor("#2A2A35"))
            }
            elevation = 18 * dp
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                (188 * dp).toInt(),
                (106 * dp).toInt(),
                Gravity.TOP or Gravity.START
            )
        }
        val miniW = (188 * dp).toInt()
        val miniH = (106 * dp).toInt()
        val padX = (12 * dp).toInt()
        val topSafe = (54 * dp).toInt()
        val bottomSafe = (60 * dp).toInt()
        val updateMiniPosition = { left: Int, top: Int ->
            (card.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                lp.gravity = Gravity.TOP or Gravity.START
                lp.leftMargin = left
                lp.topMargin = top
                card.layoutParams = lp
            }
            (ytMiniTab?.webView?.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                lp.gravity = Gravity.TOP or Gravity.START
                lp.leftMargin = left
                lp.topMargin = top
                ytMiniTab?.webView?.layoutParams = lp
            }
        }
        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var dragStartLeft = 0
        var dragStartTop = 0
        var isDraggingMini = false
        val tapOverlay = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, ev ->
                val w = webContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                val h = webContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
                val maxLeft = maxOf(padX, w - miniW - padX)
                val maxTop = maxOf(topSafe, h - miniH - bottomSafe)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val lp = card.layoutParams as? FrameLayout.LayoutParams
                        dragStartRawX = ev.rawX
                        dragStartRawY = ev.rawY
                        dragStartLeft = lp?.leftMargin ?: maxLeft
                        dragStartTop = lp?.topMargin ?: maxTop
                        isDraggingMini = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ev.rawX - dragStartRawX
                        val dy = ev.rawY - dragStartRawY
                        if (!isDraggingMini && (kotlin.math.abs(dx) > 8 * dp || kotlin.math.abs(dy) > 8 * dp)) {
                            isDraggingMini = true
                        }
                        if (isDraggingMini) {
                            val newLeft = (dragStartLeft + dx.toInt()).coerceIn(padX, maxLeft)
                            val newTop = (dragStartTop + dy.toInt()).coerceIn(topSafe, maxTop)
                            updateMiniPosition(newLeft, newTop)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!isDraggingMini) {
                            expandYtMiniPlayer()
                        } else {
                            val lp = card.layoutParams as? FrameLayout.LayoutParams
                            val curLeft = lp?.leftMargin ?: maxLeft
                            val curTop = lp?.topMargin ?: maxTop
                            val snapLeft = if (curLeft + miniW / 2 < w / 2) padX else maxLeft
                            val snapTop = if (curTop + miniH / 2 < h / 2) topSafe else maxTop
                            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                                duration = 160L
                                addUpdateListener { anim ->
                                    val f = anim.animatedValue as Float
                                    val l = (curLeft + (snapLeft - curLeft) * f).toInt()
                                    val t = (curTop + (snapTop - curTop) * f).toInt()
                                    updateMiniPosition(l, t)
                                }
                                start()
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        val playPauseBtn = TextView(this).apply {
            text = "⏸"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13f
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#B3000000"))
            }
            layoutParams = FrameLayout.LayoutParams(
                (30 * dp).toInt(),
                (30 * dp).toInt(),
                Gravity.TOP or Gravity.START
            ).apply {
                marginStart = (6 * dp).toInt()
                topMargin = (6 * dp).toInt()
            }
            setOnClickListener {
                val mini = ytMiniTab ?: return@setOnClickListener
                ytMiniPaused = !ytMiniPaused
                text = if (ytMiniPaused) "▶" else "⏸"
                val js = if (ytMiniPaused) {
                    "(function(){ window.__meloxAllowMiniPause = true; var mp=document.getElementById('movie_player'); if(mp&&mp.pauseVideo)mp.pauseVideo(); document.querySelectorAll('video,audio').forEach(function(m){ m.pause(); }); setTimeout(function(){ window.__meloxAllowMiniPause = false; }, 150); })();"
                } else {
                    "(function(){ window.__meloxAllowMiniPause = false; var mp=document.getElementById('movie_player'); if(mp&&mp.playVideo)mp.playVideo(); document.querySelectorAll('video,audio').forEach(function(m){ m.play().catch(function(){}); }); })();"
                }
                mini.webView.evaluateJavascript(js, null)
            }
        }
        val timerBtn = TextView(this).apply {
            text = "⏱"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13f
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#B3000000"))
            }
            layoutParams = FrameLayout.LayoutParams(
                (30 * dp).toInt(),
                (30 * dp).toInt(),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = (6 * dp).toInt()
            }
            setOnClickListener {
                showSleepTimerPickerDialog()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13f
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#B3000000"))
            }
            layoutParams = FrameLayout.LayoutParams(
                (30 * dp).toInt(),
                (30 * dp).toInt(),
                Gravity.TOP or Gravity.END
            ).apply {
                marginEnd = (6 * dp).toInt()
                topMargin = (6 * dp).toInt()
            }
            setOnClickListener { closeYtMiniPlayer() }
        }
        card.addView(tapOverlay)
        card.addView(playPauseBtn)
        card.addView(timerBtn)
        card.addView(closeBtn)
        webContainer.addView(card)
        ytMiniPlayerCard = card
        ytMiniPlayPauseBtn = playPauseBtn
        return card
    }

    private fun updateLastYtBrowseUrl(tab: BrowserTab, url: String?) {
        if (tab.modeHomeUrl == YOUTUBE_URL && !url.isNullOrBlank() &&
            url.contains("youtube.com") &&
            !url.contains("/watch") &&
            !url.contains("/shorts/")
        ) {
            tab.lastYtBrowseUrl = url
            val cached = ytBrowseTab
            if (tab == activeTab && ytMiniTab == null && cached != null && !ytBrowseTabLockedToUserSession &&
                cached.url.trimEnd('/') != url.trimEnd('/')
            ) {
                cached.url = url
                cached.lastYtBrowseUrl = url
                cached.webView.loadUrl(url)
            }
        }
    }

    private fun destroyYtBrowseTab() {
        val cached = ytBrowseTab ?: return
        ytBrowseTab = null
        ytBrowseTabLockedToUserSession = false
        cached.webView.stopLoading()
        (cached.webView.parent as? ViewGroup)?.removeView(cached.webView)
        cached.webView.destroy()
    }

    private fun handleYouTubeSwipeDown() {
        if (tabs.isEmpty()) return
        val checkJs = """
            (function(){
              var panels = document.querySelectorAll('ytm-playlist-panel-renderer, ytm-bottom-sheet-renderer, ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"]');
              for (var i = 0; i < panels.length; i++) {
                var p = panels[i];
                var pr = p.getBoundingClientRect();
                var pcs = window.getComputedStyle(p);
                if (pr.height < 120 || pr.width < 150 || pr.top >= window.innerHeight || pr.bottom <= 80 || pcs.display === 'none' || pcs.visibility === 'hidden' || parseFloat(pcs.opacity || '1') < 0.2) continue;
                var closeBtn = p.querySelector('.playlist-panel-close-button button, button[aria-label*="Close" i], button[aria-label*="Dismiss" i]');
                if (closeBtn) {
                  var br = closeBtn.getBoundingClientRect();
                  var bcs = window.getComputedStyle(closeBtn);
                  if (br.width >= 16 && br.height >= 16 && bcs.display !== 'none' && bcs.visibility !== 'hidden') {
                    try { closeBtn.click(); } catch(_) {}
                    return 'closed';
                  }
                }
              }
              return 'none';
            })();
        """.trimIndent()
        activeTab.webView.evaluateJavascript(checkJs) { result ->
            if (result == null || !result.contains("closed")) {
                minimizeYouTubeToMiniPlayer()
            }
        }
    }

    private fun minimizeYouTubeToMiniPlayer() {
        if (tabs.isEmpty()) return
        closeYtMiniPlayer()
        val dp = resources.displayMetrics.density
        val playingTab = activeTab
        val idx = activeTabIndex
        val targetBrowseUrl = playingTab.lastYtBrowseUrl ?: YOUTUBE_URL
        val cached = ytBrowseTab
        val browseTab = if (cached != null) {
            ytBrowseTab = null
            ytBrowseTabLockedToUserSession = false
            cached
        } else {
            createTab(isPrivate = false).apply {
                modeHomeUrl = YOUTUBE_URL
                url = targetBrowseUrl
                lastYtBrowseUrl = targetBrowseUrl
                webContainer.addView(
                    webView,
                    0,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                webView.loadUrl(targetBrowseUrl)
            }
        }
        tabs[idx] = browseTab
        val card = ensureYtMiniPlayerCard()
        val w = webContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val h = webContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val miniW = (188 * dp).toInt()
        val miniH = (106 * dp).toInt()
        val padX = (12 * dp).toInt()
        val topSafe = (54 * dp).toInt()
        val bottomSafe = (60 * dp).toInt()
        val initLeft = maxOf(padX, w - miniW - padX)
        val initTop = maxOf(topSafe, h - miniH - bottomSafe)
        card.layoutParams = FrameLayout.LayoutParams(
            miniW,
            miniH,
            Gravity.TOP or Gravity.START
        ).apply {
            leftMargin = initLeft
            topMargin = initTop
        }
        playingTab.webView.layoutParams = FrameLayout.LayoutParams(
            miniW,
            miniH,
            Gravity.TOP or Gravity.START
        ).apply {
            leftMargin = initLeft
            topMargin = initTop
        }
        playingTab.webView.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 12f * dp)
            }
        }
        playingTab.webView.clipToOutline = true
        playingTab.webView.elevation = 16 * dp
        playingTab.webView.visibility = View.VISIBLE
        ytMiniTab = playingTab
        ytMiniPaused = false
        ytMiniPlayPauseBtn?.text = "⏸"
        val miniJs = """
            (function(){
              window.__meloxMiniLock = true;
              window.__meloxAllowMiniPause = false;
              if (!HTMLMediaElement.prototype.__meloxOrigPause) {
                HTMLMediaElement.prototype.__meloxOrigPause = HTMLMediaElement.prototype.pause;
                HTMLMediaElement.prototype.pause = function() {
                  if (window.__meloxMiniLock && !window.__meloxAllowMiniPause) return;
                  return HTMLMediaElement.prototype.__meloxOrigPause.apply(this, arguments);
                };
              }
              var st = document.getElementById('__melox_mini_css');
              if (!st && document.head) {
                st = document.createElement('style');
                st.id = '__melox_mini_css';
                st.textContent = 'html.__melox_mini, html.__melox_mini body { overflow: hidden !important; background: #000 !important; margin: 0 !important; padding: 0 !important; } html.__melox_mini #player-container-id, html.__melox_mini .html5-video-player, html.__melox_mini .html5-video-container, html.__melox_mini video { position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; object-fit: cover !important; z-index: 2147483647 !important; background: #000 !important; } html.__melox_mini .ytp-chrome-top, html.__melox_mini .ytp-chrome-bottom, html.__melox_mini ytm-mobile-topbar-renderer, html.__melox_mini .player-controls-content, html.__melox_mini .player-controls-background, html.__melox_mini .ytm-player-controls-background, html.__melox_mini .ytp-gradient-top, html.__melox_mini .ytp-gradient-bottom, html.__melox_mini .ytp-pause-overlay, html.__melox_mini ytm-custom-control { display: none !important; opacity: 0 !important; }';
                document.head.appendChild(st);
              }
              document.documentElement.classList.add('__melox_mini');
              window.scrollTo(0, 0);
              var mp = document.getElementById('movie_player');
              if (mp && mp.playVideo) mp.playVideo();
              document.querySelectorAll('video').forEach(function(v){
                if (!v.__meloxMiniPauseListener) {
                  v.__meloxMiniPauseListener = true;
                  v.addEventListener('pause', function() {
                    if (window.__meloxMiniLock && !window.__meloxAllowMiniPause && !window.__meloxUserPaused) {
                      setTimeout(function() {
                        if (window.__meloxMiniLock && !window.__meloxAllowMiniPause && !window.__meloxUserPaused && v.paused) {
                          v.play().catch(function(){});
                        }
                      }, 40);
                    }
                  });
                }
                if (v.paused) v.play().catch(function(){});
              });
            })();
        """.trimIndent()
        playingTab.webView.evaluateJavascript(miniJs, null)
        playingTab.webView.postDelayed({
            if (ytMiniTab == playingTab && !ytMiniPaused) {
                playingTab.webView.evaluateJavascript(
                    "(function(){ var mp=document.getElementById('movie_player'); if(mp&&mp.playVideo)mp.playVideo(); document.querySelectorAll('video').forEach(function(v){ if(v.paused) v.play().catch(function(){}); }); })();",
                    null
                )
            }
        }, 250L)
        browseTab.webView.visibility = View.VISIBLE
        switchToTab(idx)
        playingTab.webView.bringToFront()
        card.visibility = View.VISIBLE
        card.bringToFront()
        webContainer.postDelayed({
            if (ytMiniTab != null) {
                playingTab.webView.bringToFront()
                card.bringToFront()
            }
        }, 500L)
    }

    private fun expandYtMiniPlayer() {
        val mini = ytMiniTab ?: return
        val wasPaused = ytMiniPaused
        ytMiniTab = null
        ytMiniPlayerCard?.visibility = View.GONE
        mini.webView.clipToOutline = false
        mini.webView.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        mini.webView.elevation = 0f
        mini.webView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        mini.webView.requestLayout()
        mini.webView.invalidate()
        val ytIdx = tabs.indexOfFirst { it.modeHomeUrl == YOUTUBE_URL }
        if (ytIdx != -1) {
            val old = tabs[ytIdx]
            destroyYtBrowseTab()
            old.webView.evaluateJavascript(
                "document.querySelectorAll('video,audio').forEach(function(m){m.pause();});",
                null
            )
            old.webView.visibility = View.GONE
            ytBrowseTab = old
            ytBrowseTabLockedToUserSession = true
            tabs[ytIdx] = mini
            switchToTab(ytIdx)
        } else {
            tabs.add(mini)
            switchToTab(tabs.lastIndex)
        }
        mini.webView.visibility = View.VISIBLE
        mini.webView.bringToFront()
        mini.webView.onResume()
        val expandJs = """
            (function(){
              window.__meloxMiniLock = false;
              window.__meloxAllowMiniPause = false;
              window.__meloxUserPaused = false;
              document.documentElement.classList.remove('__melox_mini');
              document.documentElement.classList.add('melox-yt-watch');
              var s = document.getElementById('__melox_mini_css');
              if (s) s.remove();
              document.documentElement.style.overflow = '';
              document.body.style.overflow = '';
              window.dispatchEvent(new Event('resize'));
              var mp = document.getElementById('movie_player');
              if (mp && mp.setSize) { try { mp.setSize(); } catch(_) {} }
              if (${if (wasPaused) "false" else "true"}) {
                if (mp) {
                  try {
                    if (mp.classList) {
                      mp.classList.remove('paused-mode');
                      mp.classList.add('playing-mode');
                    }
                    if (mp.playVideo) mp.playVideo();
                  } catch(_) {}
                }
                document.querySelectorAll('video').forEach(function(v){
                  v.style.opacity = '0.99';
                  requestAnimationFrame(function(){ v.style.opacity = '1'; });
                  if (v.paused) {
                    v.play().catch(function(){});
                  } else {
                    try {
                      v.dispatchEvent(new Event('play'));
                      v.dispatchEvent(new Event('playing'));
                    } catch(_) {}
                  }
                });
                var vidEl = document.querySelector('video');
                var playToggle = document.querySelector('.ytp-play-button, button[aria-label="Play" i], ytm-custom-control button[aria-label="Play" i]');
                if (playToggle && vidEl && !vidEl.paused) {
                  try {
                    playToggle.setAttribute('aria-label', 'Pause');
                    playToggle.setAttribute('title', 'Pause');
                  } catch(_) {}
                }
              }
            })();
        """.trimIndent()
        mini.webView.evaluateJavascript(expandJs, null)
        mini.webView.postDelayed({
            mini.webView.requestLayout()
            mini.webView.invalidate()
            mini.webView.evaluateJavascript(expandJs, null)
        }, 120L)
        mini.webView.postDelayed({
            mini.webView.evaluateJavascript(expandJs, null)
        }, 350L)
        mini.webView.postDelayed({
            if (!wasPaused) {
                mini.webView.evaluateJavascript(
                    "(function(){ var mp=document.getElementById('movie_player'); if(mp&&mp.playVideo){ try{mp.playVideo();}catch(_){} } document.querySelectorAll('video').forEach(function(v){ if(v.paused) v.play().catch(function(){}); }); })();",
                    null
                )
            }
        }, 650L)
    }

    private fun closeYtMiniPlayer() {
        val mini = ytMiniTab ?: return
        ytMiniTab = null
        ytMiniPlayerCard?.visibility = View.GONE
        mini.webView.evaluateJavascript(
            "window.__meloxMiniLock = false; window.__meloxAllowMiniPause = true; document.querySelectorAll('video,audio').forEach(function(m){m.pause();});",
            null
        )
        (mini.webView.parent as? ViewGroup)?.removeView(mini.webView)
        mini.webView.stopLoading()
        mini.webView.destroy()
        if (tabs.isNotEmpty() && activeTab.modeHomeUrl == YOUTUBE_URL) {
            ensureYtBrowseTabPrewarmed(activeTab.lastYtBrowseUrl ?: YOUTUBE_URL)
        }
    }

    private fun openNewTab(isPrivate: Boolean) {
        val newTab = createTab(isPrivate)
        tabs.add(newTab)
        webContainer.addView(
            newTab.webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        switchToTab(tabs.lastIndex)
        openNewTabStartPage(isPrivate)
    }

    private fun saveBrowserTabs() {
        try {
            val arr = JSONArray()
            for (t in tabs) {
                if (!t.isPrivate && t.modeHomeUrl == null &&
                    t.url.startsWith("http") && t.url != "https://melox.local/"
                ) {
                    arr.put(JSONObject().apply {
                        put("url", t.url)
                        put("title", t.title)
                    })
                }
            }
            getSharedPreferences("melox_saved_tabs", MODE_PRIVATE)
                .edit()
                .putString("tabs", arr.toString())
                .apply()
        } catch (_: Exception) {}
    }

    private fun restoreBrowserTabs(): Boolean {
        return try {
            val raw = getSharedPreferences("melox_saved_tabs", MODE_PRIVATE)
                .getString("tabs", "[]") ?: "[]"
            val arr = JSONArray(raw)
            if (arr.length() == 0) return false
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val savedUrl = obj.optString("url").trim()
                if (!savedUrl.startsWith("http") || savedUrl == "https://melox.local/") continue
                val savedTitle = obj.optString("title").trim()
                val t = createTab(isPrivate = false).apply {
                    url = savedUrl
                    title = savedTitle
                    hasLoadedOnce = true
                }
                tabs.add(t)
                webContainer.addView(
                    t.webView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                t.webView.visibility = View.GONE
                count++
            }
            activeTabIndex = 0
            count > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        removed.webView.stopLoading()
        webContainer.removeView(removed.webView)
        removed.webView.destroy()
        if (removed.isPrivate) {
            destroyPrivateTabData(removed.webView)
        }
        saveBrowserTabs()

        if (tabs.isEmpty()) {
            val fresh = createTab(isPrivate = false)
            tabs.add(fresh)
            webContainer.addView(
                fresh.webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            activeTabIndex = 0
            updateTabBadge()
            showHomeChooser()
        } else {
            val nextIdx = minOf(activeTabIndex, tabs.lastIndex)
            switchToTab(nextIdx)
        }
    }

    private fun showTabSwitcher() {
        sleepTimerOverlayBtn?.visibility = View.GONE
        if (tabs.isNotEmpty() && activeTab.url.isNotBlank()) {
            captureTabPreview(activeTab)
        }
        val rawShortcuts = getSharedPreferences("melox_home_shortcuts", MODE_PRIVATE).getString("items", "[]") ?: "[]"
        val shortcutHosts = try {
            val arr = JSONArray(rawShortcuts)
            (0 until arr.length()).mapNotNull { i ->
                val su = arr.optJSONObject(i)?.optString("url") ?: ""
                try { Uri.parse(su).host?.lowercase()?.removePrefix("www.") } catch (_: Exception) { null }
            }.filter { it.isNotBlank() }.toSet()
        } catch (_: Exception) { emptySet() }
        val browserTabs = tabs.mapIndexedNotNull { idx, t ->
            val tHost = try { Uri.parse(t.url).host?.lowercase()?.removePrefix("www.") } catch (_: Exception) { null }
            val isSavedShortcut = tHost != null && shortcutHosts.any { tHost == it || tHost.endsWith(".$it") }
            if (t.modeHomeUrl == null &&
                !isSavedShortcut &&
                !t.url.contains("music.youtube.com") &&
                !t.url.contains("m.youtube.com") &&
                !t.url.contains("open.spotify.com")
            ) idx to t else null
        }
        tvTabSwitcherTitle.text = "Tabs (${browserTabs.size})"
        tabGridContainer.removeAllViews()

        val dp = resources.displayMetrics.density
        val gap = (8 * dp).toInt()
        val cardRadius = (14 * dp)

        var rowLayout: LinearLayout? = null
        browserTabs.forEachIndexed { gridPos, pair ->
            val idx = pair.first
            val tab = pair.second
            if (gridPos % 2 == 0) {
                rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = gap
                    }
                }
                tabGridContainer.addView(rowLayout)
            }

            val isActive = idx == activeTabIndex
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                clipToOutline = true
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, cardRadius)
                    }
                }
                setBackgroundResource(
                    when {
                        tab.isPrivate -> R.drawable.bg_tab_count_private
                        isActive -> R.drawable.bg_chooser_card
                        else -> R.drawable.bg_chip_default
                    }
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (gridPos % 2 == 0) marginEnd = gap / 2 else marginStart = gap / 2
                }
                setOnClickListener {
                    tabSwitcherOverlay.visibility = View.GONE
                    switchToTab(idx)
                }
            }

            val headerBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(
                    if (tab.isPrivate) Color.parseColor("#2A183D") else Color.parseColor("#181820")
                )
                setPadding((10 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
            }

            val titleTv = TextView(this).apply {
                val prefix = if (tab.isPrivate) "🕶 " else ""
                text = prefix + tab.title.ifBlank { if (tab.isPrivate) "Private Tab" else "New Tab" }
                setTextColor(if (tab.isPrivate) Color.parseColor("#E9D5FF") else Color.WHITE)
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val closeTv = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#E4E4E7"))
                textSize = 18f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding((12 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                setOnClickListener {
                    closeTab(idx)
                    if (homeChooserContainer.visibility != View.VISIBLE) {
                        showTabSwitcher()
                    } else {
                        tabSwitcherOverlay.visibility = View.GONE
                    }
                }
            }

            headerBar.addView(titleTv)
            headerBar.addView(closeTv)
            card.addView(headerBar)

            val previewImg = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (175 * dp).toInt()
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#0D0D12"))
                if (tab.preview != null) {
                    setImageBitmap(tab.preview)
                } else {
                    scaleType = ImageView.ScaleType.CENTER
                    setImageResource(
                        when {
                            tab.url.contains("music.youtube.com") -> R.drawable.ic_yt_music
                            tab.url.contains("youtube.com") -> R.drawable.ic_youtube
                            else -> R.mipmap.ic_launcher
                        }
                    )
                }
            }
            card.addView(previewImg)

            rowLayout?.addView(card)
        }

        if (browserTabs.size % 2 == 1) {
            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                    marginStart = gap / 2
                }
            }
            rowLayout?.addView(spacer)
        }

        tabSwitcherOverlay.visibility = View.VISIBLE
    }

    private fun openDestination(url: String, showToolbar: Boolean, modeHomeUrl: String? = null) {
        if (activeTab.isPrivate && isLoginUrl(url)) {
            Toast.makeText(this, "Private Tab: Account login is disabled", Toast.LENGTH_SHORT).show()
            return
        }
        activeTab.modeHomeUrl = modeHomeUrl
        if (activeTab.isDesktopMode && modeHomeUrl != null) {
            activeTab.isDesktopMode = false
            webView.settings.userAgentString = WebSettings.getDefaultUserAgent(this).replace("; wv", "")
        }
        homeChooserContainer.visibility = View.GONE
        toolbar.visibility = if (showToolbar) View.VISIBLE else View.GONE
        val allowZoom = modeHomeUrl == null
        webView.settings.setSupportZoom(allowZoom)
        webView.settings.builtInZoomControls = allowZoom
        webView.clearHistory()
        webView.loadUrl(url)
        updateTabBadge()
        updateTimerButtonsUi()
    }

    override fun onResume() {
        super.onResume()
        if (homeChooserContainer.visibility == View.VISIBLE) {
            findViewById<HomeCatView>(R.id.homeCatView)?.startAnimation()
        }
        tabs.forEach {
            it.webView.onResume()
            it.webView.resumeTimers()
            it.webView.evaluateJavascript("window.__meloxInBackground = false;", null)
        }
        val pendingUrl = pendingUpdateApkUrl
        if (pendingUrl != null) {
            val pendingVer = pendingUpdateVersion
            pendingUpdateApkUrl = null
            pendingUpdateVersion = ""
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                window.decorView.post {
                    downloadAndInstallUpdate(pendingUrl, pendingVer)
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        findViewById<HomeCatView>(R.id.homeCatView)?.stopAnimation()
        keepMediaAliveInBackground()
    }

    override fun onStop() {
        super.onStop()
        saveBrowserTabs()
        keepMediaAliveInBackground()
        trimOversizedCacheAsync()
    }

    private fun keepMediaAliveInBackground() {
        (tabs + listOfNotNull(ytMiniTab)).distinct().forEach { tab ->
            tab.webView.onResume()
            tab.webView.resumeTimers()
            if (tab.modeHomeUrl == YOUTUBE_URL || tab.modeHomeUrl == HOME_URL || tab.modeHomeUrl == SPOTIFY_URL || tab.url.contains("youtube.com") || tab.url.contains("spotify.com")) {
                val resumeJs = """
                    (function(){
                      window.__meloxInBackground = true;
                      if (window.__meloxBgTimers) {
                        window.__meloxBgTimers.forEach(function(id) { try { clearTimeout(id); } catch(_) {} });
                      }
                      window.__meloxBgTimers = [];
                      var pausedRecently = (Date.now() - (window.__meloxLastPauseAt || 0)) < 2500;
                      var anyNowPlaying = false;
                      document.querySelectorAll('video, audio').forEach(function(x) {
                        if (!x.paused && !x.ended) anyNowPlaying = true;
                      });
                      if (!anyNowPlaying && location.hostname.indexOf('spotify.com') !== -1) {
                        var sp = document.querySelector('[data-testid="control-button-playpause"]');
                        if (sp && /pause/i.test(sp.getAttribute('aria-label') || '')) anyNowPlaying = true;
                      }
                      window.__meloxWasPlaying = anyNowPlaying;
                      if (!anyNowPlaying || window.__meloxUserPaused || pausedRecently) return;
                      function tryKeepPlay() {
                        if (!window.__meloxInBackground || !window.__meloxWasPlaying || window.__meloxUserPaused) return;
                        if ((Date.now() - (window.__meloxLastPauseAt || 0)) < 2500) return;
                        var mp = document.getElementById('movie_player');
                        if (mp && mp.playVideo) { try { mp.playVideo(); } catch(_) {} }
                        document.querySelectorAll('video, audio').forEach(function(v){
                          if (v.paused && !v.ended) { v.play().catch(function(){}); }
                        });
                      }
                      window.__meloxBgTimers.push(setTimeout(tryKeepPlay, 220));
                    })();
                """.trimIndent()
                tab.webView.evaluateJavascript(resumeJs, null)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.dataString
        if (!url.isNullOrBlank()) {
            openDestination(url, showToolbar = true)
        }
    }

    private fun openNewTabStartPage(isPrivate: Boolean = activeTab.isPrivate) {
        activeTab.modeHomeUrl = null
        activeTab.title = if (isPrivate) "Private Tab" else "New Tab"
        activeTab.url = ""
        homeChooserContainer.visibility = View.GONE
        toolbar.visibility = View.VISIBLE
        urlBar.setText("")
        webView.clearHistory()
        val heading = if (isPrivate) "Melox Private" else "Melox Search"
        val sub = if (isPrivate) "No cookies · Brave Search · No login" else ""
        val accent = if (isPrivate) "#C084FC" else "#10b981"
        val grad = if (isPrivate) "#a855f7, #ec4899" else "#10b981, #14b8a6, #ff6b1a"
        val html = """
            <!doctype html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                body {
                  background: #09090b;
                  color: #f4f4f5;
                  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                  min-height: 100vh;
                  display: flex;
                  flex-direction: column;
                  align-items: center;
                  justify-content: center;
                  padding: 24px;
                }
                .brand {
                  font-size: 26px;
                  font-weight: 800;
                  letter-spacing: -0.02em;
                  margin-bottom: 8px;
                  background: linear-gradient(90deg, $grad);
                  -webkit-background-clip: text;
                  -webkit-text-fill-color: transparent;
                }
                .sub {
                  font-size: 12px;
                  color: #a1a1aa;
                  margin-bottom: 18px;
                }
                form { width: 100%; max-width: 440px; }
                .box {
                  display: flex;
                  align-items: center;
                  background: #14141b;
                  border: 1px solid #272733;
                  border-radius: 999px;
                  padding: 6px 8px 6px 18px;
                }
                input {
                  flex: 1;
                  background: transparent;
                  border: none;
                  outline: none;
                  color: #fff;
                  font-size: 15px;
                }
                button {
                  background: $accent;
                  color: #09090b;
                  border: none;
                  border-radius: 999px;
                  padding: 9px 18px;
                  font-size: 13px;
                  font-weight: 700;
                }
                .chips-wrap {
                  width: 100%;
                  max-width: 440px;
                  margin-top: 22px;
                  display: flex;
                  flex-direction: row;
                  gap: 14px;
                  overflow-x: auto;
                  padding: 10px 4px 8px;
                  -webkit-overflow-scrolling: touch;
                  scrollbar-width: none;
                }
                .chips-wrap::-webkit-scrollbar { display: none; }
                .chip-item {
                  flex: 0 0 auto;
                  display: flex;
                  flex-direction: column;
                  align-items: center;
                  gap: 7px;
                  cursor: pointer;
                  animation: floatY 3.2s ease-in-out infinite;
                }
                @keyframes floatY {
                  0%, 100% { transform: translateY(0px); }
                  50% { transform: translateY(-6px); }
                }
                .chip-circle {
                  width: 58px;
                  height: 58px;
                  border-radius: 50%;
                  background: #14141b;
                  border: 1.5px solid rgba(16, 185, 129, 0.45);
                  box-shadow: 0 6px 18px rgba(16, 185, 129, 0.14);
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  font-size: 20px;
                  font-weight: 800;
                  background-image: linear-gradient(135deg, rgba(16,185,129,0.12), rgba(255,107,26,0.10));
                  color: #ffffff;
                }
                .chip-label {
                  max-width: 68px;
                  font-size: 11px;
                  color: #a1a1aa;
                  white-space: nowrap;
                  overflow: hidden;
                  text-overflow: ellipsis;
                  text-align: center;
                }
              </style>
            </head>
            <body>
              <div class="brand">$heading</div>
              ${if (sub.isNotEmpty()) "<div class=\"sub\">$sub</div>" else "<div style=\"height:12px\"></div>"}
              <form onsubmit="go(event)">
                <div class="box">
                  <input id="q" type="text" placeholder="${if (isPrivate) "Search privately or enter URL..." else "Search Google or enter URL..."}" readonly onclick="if(window.MeloxMedia&&window.MeloxMedia.openSearchOverlay){window.MeloxMedia.openSearchOverlay();}" />
                  <button type="submit">Go</button>
                </div>
              </form>
              ${if (!isPrivate) buildSearchBubblesHtml() else ""}
              <script>
                function goQuery(v) {
                  v = (v || '').trim();
                  if (!v) return;
                  if (window.MeloxMedia && window.MeloxMedia.recordSearch) {
                    window.MeloxMedia.recordSearch(v);
                  }
                  if (/^https?:\/\//i.test(v)) { location.href = v; }
                  else if (v.indexOf('.') !== -1 && v.indexOf(' ') === -1) { location.href = 'https://' + v; }
                  else { location.href = '${if (isPrivate) "https://search.brave.com/search?q=" else "https://www.google.com/search?q="}' + encodeURIComponent(v); }
                }
                function go(e) {
                  e.preventDefault();
                  goQuery(document.getElementById('q').value);
                }
                  function renderFavBubbles() {
                    var wrap = document.querySelector('.chips-wrap');
                    if (!wrap || !window.MeloxMedia || !window.MeloxMedia.getFavoritesJson) return;
                    var arr = [];
                    try { arr = JSON.parse(window.MeloxMedia.getFavoritesJson() || '[]'); } catch(_) { arr = []; }
                    if (!Array.isArray(arr)) arr = [];
                    wrap.innerHTML = '';
                    var count = Math.min(arr.length, 16);
                    for (var i = 0; i < count; i++) {
                      var obj = arr[i] || {};
                      var bUrl = (obj.url || '').trim();
                      if (!bUrl) continue;
                      var bTitle = (obj.title || '').trim() || bUrl.replace(/^https?:\/\/(www\.)?/i, '');
                      var letter = (bTitle.charAt(0) || '★').toUpperCase();
                      var host = '';
                      try { host = new URL(bUrl).hostname.replace(/^www\./i, ''); } catch(_) {}
                      (function(u, t, ltr, h) {
                        var item = document.createElement('div');
                        item.className = 'chip-item';
                        item.style.cssText = 'position:relative;animation:none;user-select:none;-webkit-user-select:none;-webkit-touch-callout:none;';
                        var circle = document.createElement('div');
                        circle.className = 'chip-circle';
                        circle.style.overflow = 'hidden';
                        if (h) {
                          var img = document.createElement('img');
                          img.src = 'https://www.google.com/s2/favicons?sz=128&domain=' + encodeURIComponent(h);
                          img.alt = '';
                          img.style.cssText = 'width:34px;height:34px;border-radius:50%;object-fit:cover;display:block;pointer-events:none;';
                          img.onerror = function() { circle.innerHTML = ''; circle.textContent = ltr; };
                          circle.appendChild(img);
                        } else {
                          circle.textContent = ltr;
                        }
                        var lbl = document.createElement('div');
                        lbl.className = 'chip-label';
                        lbl.textContent = t;
                        item.appendChild(circle);
                        item.appendChild(lbl);
                        var lpTimer = null, lpFired = false, sx = 0, sy = 0;
                        item.addEventListener('touchstart', function(ev) {
                          lpFired = false;
                          if (ev.touches && ev.touches.length === 1) {
                            sx = ev.touches[0].clientX;
                            sy = ev.touches[0].clientY;
                            lpTimer = setTimeout(function() {
                              lpFired = true;
                              try { if (navigator.vibrate) navigator.vibrate(25); } catch(_) {}
                              if (window.MeloxMedia && window.MeloxMedia.favoriteOptions) {
                                window.MeloxMedia.favoriteOptions(u, t);
                              }
                            }, 460);
                          }
                        }, { passive: true });
                        item.addEventListener('touchmove', function(ev) {
                          if (!lpTimer || !ev.touches || !ev.touches.length) return;
                          var dx = ev.touches[0].clientX - sx;
                          var dy = ev.touches[0].clientY - sy;
                          if (dx * dx + dy * dy > 100) { clearTimeout(lpTimer); lpTimer = null; }
                        }, { passive: true });
                        ['touchend', 'touchcancel'].forEach(function(en) {
                          item.addEventListener(en, function() {
                            if (lpTimer) { clearTimeout(lpTimer); lpTimer = null; }
                          }, { passive: true });
                        });
                        item.oncontextmenu = function(ev) {
                          ev.preventDefault();
                          if (window.MeloxMedia && window.MeloxMedia.favoriteOptions) {
                            window.MeloxMedia.favoriteOptions(u, t);
                          }
                          return false;
                        };
                        item.onclick = function() {
                          if (lpFired) { lpFired = false; return; }
                          goQuery(u);
                        };
                        wrap.appendChild(item);
                      })(bUrl, bTitle, letter, host);
                    }
                    var addItem = document.createElement('div');
                    addItem.className = 'chip-item';
                    addItem.style.cssText = 'animation:none;user-select:none;-webkit-user-select:none;';
                    addItem.innerHTML = '<div class="chip-circle" style="border:1px solid rgba(16,185,129,0.45);background:rgba(16,185,129,0.1);color:#10b981;font-size:24px;">+</div><div class="chip-label">Add</div>';
                    addItem.onclick = function() {
                      if (window.MeloxMedia && window.MeloxMedia.addFavorite) window.MeloxMedia.addFavorite();
                    };
                    wrap.appendChild(addItem);
                  }
                  window.addEventListener('pageshow', renderFavBubbles);
                  if (${if (!isPrivate) "true" else "false"}) { renderFavBubbles(); }
              </script>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://melox.local/", html, "text/html", "utf-8", null)
        updateTabBadge()
    }

    private fun recordSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty() || clean == "https://melox.local/") return
        val prefs = getSharedPreferences("melox_searches", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val list = mutableListOf<JSONObject>()
        var found = false
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("q").equals(clean, ignoreCase = true)) {
                obj.put("count", obj.optInt("count", 1) + 1)
                obj.put("ts", now)
                found = true
            }
            list.add(obj)
        }
        if (!found) {
            list.add(JSONObject().apply {
                put("q", clean)
                put("count", 1)
                put("ts", now)
            })
        }
        list.sortWith(compareByDescending<JSONObject> { it.optInt("count", 1) }
            .thenByDescending { it.optLong("ts", 0L) })
        val out = JSONArray()
        for (item in list.take(20)) out.put(item)
        prefs.edit().putString("items", out.toString()).apply()
    }

    private fun removeBookmarkByUrl(targetUrl: String) {
        val normTarget = targetUrl.trim().trimEnd('/').lowercase()
        val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val normItem = obj.optString("url").trim().trimEnd('/').lowercase()
            if (normItem != normTarget) updated.put(obj)
        }
        prefs.edit().putString("items", updated.toString()).commit()
    }

    private fun updateBookmarkEntry(oldUrl: String, newTitle: String, newUrl: String) {
        val normOld = oldUrl.trim().trimEnd('/').lowercase()
        val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val normItem = obj.optString("url").trim().trimEnd('/').lowercase()
            if (normItem == normOld) {
                updated.put(JSONObject().apply {
                    put("title", newTitle.trim())
                    put("url", newUrl.trim())
                })
            } else {
                updated.put(obj)
            }
        }
        prefs.edit().putString("items", updated.toString()).commit()
    }

    private fun showFavoriteOptionsSheet(url: String, title: String) {
        val dp = resources.displayMetrics.density
        val dlg = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (18 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * dp
                setColor(Color.parseColor("#0D1210"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
            alpha = 0f
            translationY = 48 * dp
        }
        card.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        card.addView(TextView(this).apply {
            text = url
            setTextColor(Color.parseColor("#71717A"))
            textSize = 12f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (2 * dp).toInt()
                bottomMargin = (14 * dp).toInt()
            }
        })
        fun makeAction(label: String, textHex: String, bgHex: String, strokeHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 14.5f
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.parseColor(textHex))
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 14 * dp
                    setColor(Color.parseColor(bgHex))
                    setStroke((1 * dp).toInt(), Color.parseColor(strokeHex))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (46 * dp).toInt()
                ).apply { bottomMargin = (10 * dp).toInt() }
                setOnClickListener {
                    dlg.dismiss()
                    onClick()
                }
            }
        }
        card.addView(makeAction("Edit Shortcut", "#10B981", "#111B16", "#3310B981") {
            showEditFavoriteDialog(url, title) {
                if (activeTab.url == "https://melox.local/" || activeTab.url.isBlank()) {
                    openNewTabStartPage(activeTab.isPrivate)
                }
            }
        })
        card.addView(makeAction("Remove Shortcut", "#FCA5A5", "#28171C", "#38FCA5A5") {
            removeBookmarkByUrl(url)
            if (activeTab.url == "https://melox.local/" || activeTab.url.isBlank()) {
                openNewTabStartPage(activeTab.isPrivate)
            }
        })
        card.addView(TextView(this).apply {
            text = "Cancel"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#A1A1AA"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (38 * dp).toInt()
            )
            setOnClickListener { dlg.dismiss() }
        })
        dlg.setContentView(card)
        dlg.window?.apply {
            setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (22 * dp).toInt() }
            setDimAmount(0.6f)
        }
        dlg.show()
        card.animate().alpha(1f).translationY(0f).setDuration(220L)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun showEditFavoriteDialog(oldUrl: String, oldTitle: String, onSaved: () -> Unit) {
        val dp = resources.displayMetrics.density
        val editDlg = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt(), (18 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(Color.parseColor("#0D1210"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2B4036"))
            }
        }
        card.addView(TextView(this).apply {
            text = "Edit Shortcut"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        })
        val nameInput = EditText(this).apply {
            setText(oldTitle)
            hint = "Name"
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            setSingleLine(true)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#18181B"))
                setStroke((1 * dp).toInt(), Color.parseColor("#272733"))
            }
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
        val urlInput = EditText(this).apply {
            setText(oldUrl)
            hint = "https://..."
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            setSingleLine(true)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#18181B"))
                setStroke((1 * dp).toInt(), Color.parseColor("#272733"))
            }
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (16 * dp).toInt() }
        }
        card.addView(nameInput)
        card.addView(urlInput)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 14f
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener { editDlg.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "Save"
            setTextColor(Color.parseColor("#09090B"))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding((20 * dp).toInt(), (10 * dp).toInt(), (20 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener {
                var newUrl = urlInput.text.toString().trim()
                if (newUrl.isEmpty()) return@setOnClickListener
                if (!newUrl.startsWith("http://") && !newUrl.startsWith("https://")) {
                    newUrl = "https://$newUrl"
                }
                val newTitle = nameInput.text.toString().trim().ifEmpty {
                    newUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.")
                }
                updateBookmarkEntry(oldUrl, newTitle, newUrl)
                editDlg.dismiss()
                onSaved()
            }
        })
        card.addView(btnRow)
        editDlg.setContentView(card)
        editDlg.window?.setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        editDlg.show()
    }

    private fun showAddFavoriteDialog(onSaved: () -> Unit) {
        val dp = resources.displayMetrics.density
        val addDlg = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20 * dp
                setColor(Color.parseColor("#13131A"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
            setPadding((20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt(), (18 * dp).toInt())
        }
        card.addView(TextView(this).apply {
            text = "Add Favorite"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        })
        fun themedInput(hintText: String): EditText {
            return EditText(this).apply {
                hint = hintText
                setHintTextColor(Color.parseColor("#71717A"))
                setTextColor(Color.WHITE)
                textSize = 14f
                isSingleLine = true
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 12 * dp
                    setColor(Color.parseColor("#18181B"))
                    setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                }
                setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }
        }
        val nameInput = themedInput("Name (e.g. Google)")
        val urlInput = themedInput("URL (e.g. google.com)").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        card.addView(nameInput)
        card.addView(urlInput)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#D4D4D8"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#1F1F26"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2E2E38"))
            }
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener { addDlg.dismiss() }
        }
        val saveBtn = TextView(this).apply {
            text = "Save"
            setTextColor(Color.parseColor("#04150E"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (6 * dp).toInt()
            }
            setOnClickListener {
                val rawUrl = urlInput.text.toString().trim()
                if (rawUrl.isEmpty()) {
                    Toast.makeText(this@BrowserActivity, "Enter a URL", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else {
                    "https://$rawUrl"
                }
                val name = nameInput.text.toString().trim().ifEmpty {
                    rawUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.")
                }
                recordJsonEntry("melox_bookmarks", name, fullUrl, 50)
                addDlg.dismiss()
                onSaved()
            }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(saveBtn)
        card.addView(btnRow)

        val wrap = FrameLayout(this).apply {
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            addView(card, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        addDlg.setContentView(wrap)
        addDlg.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        addDlg.show()
    }

    private fun buildSearchBubblesHtml(): String {
        val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val sb = StringBuilder("<div class=\"chips-wrap\" style=\"justify-content:center;align-items:flex-start;\">")
        val count = minOf(arr.length(), 16)
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val bUrl = obj.optString("url", "").trim()
            if (bUrl.isEmpty()) continue
            val bTitle = obj.optString("title", "").trim().ifEmpty {
                bUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            }
            val letter = bTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "★"
            val host = try { Uri.parse(bUrl).host?.removePrefix("www.").orEmpty() } catch (_: Exception) { "" }
            val safeHtml = bTitle.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val iconHtml = if (host.isNotEmpty()) {
                val safeHost = Uri.encode(host)
                "<img src=\"https://www.google.com/s2/favicons?sz=128&domain=$safeHost\" alt=\"\" style=\"width:34px;height:34px;border-radius:50%;object-fit:cover;display:block;pointer-events:none;\" onerror=\"this.parentNode.textContent='$letter'\" />"
            } else {
                letter
            }
            sb.append("<div class=\"chip-item\" style=\"position:relative;animation:none;user-select:none;-webkit-user-select:none;-webkit-touch-callout:none;\">")
            sb.append("<div class=\"chip-circle\" style=\"overflow:hidden;\">$iconHtml</div>")
            sb.append("<div class=\"chip-label\">$safeHtml</div>")
            sb.append("</div>")
        }
        sb.append("<div class=\"chip-item\" style=\"animation:none;\">")
        sb.append("<div class=\"chip-circle\" style=\"border:1px solid rgba(16,185,129,0.45);background:rgba(16,185,129,0.1);color:#10b981;font-size:24px;\">+</div>")
        sb.append("<div class=\"chip-label\">Add</div>")
        sb.append("</div>")
        sb.append("</div>")
        return sb.toString()
    }

    private var searchOverlayOpen: Boolean = false
    private var searchOverlayCooldownUntil: Long = 0L

    private fun showBraveSearchOverlay() {
        if (tabs.isEmpty()) return
        val now = System.currentTimeMillis()
        if (searchOverlayOpen || now < searchOverlayCooldownUntil) return
        searchOverlayOpen = true
        val dp = resources.displayMetrics.density
        val dialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialog.setOnDismissListener {
            searchOverlayOpen = false
            searchOverlayCooldownUntil = System.currentTimeMillis() + 500L
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#09090B"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            insets
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
        }
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 26 * dp
                setColor(Color.parseColor("#18181B"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, (46 * dp).toInt(), 1f)
        }
        val backBtn = TextView(this).apply {
            text = "←"
            textSize = 20f
            setTextColor(Color.parseColor("#E4E4E7"))
            setPadding((6 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            setOnClickListener { dialog.dismiss() }
        }
        val currentText = activeTab.url.takeIf { it.isNotBlank() && it != "https://melox.local/" } ?: ""
        val input = EditText(this).apply {
            hint = "Search Melox or type URL"
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            setText(currentText)
            setSelectAllOnFocus(true)
            textSize = 15f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val clearBtn = TextView(this).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.parseColor("#A1A1AA"))
            setPadding((6 * dp).toInt(), (4 * dp).toInt(), (6 * dp).toInt(), (4 * dp).toInt())
            visibility = if (currentText.isNotEmpty()) View.VISIBLE else View.GONE
            setOnClickListener { input.setText("") }
        }
        val goBtn = TextView(this).apply {
            text = "Go"
            textSize = 13f
            setTextColor(Color.parseColor("#04150E"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding((14 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (4 * dp).toInt() }
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                clearBtn.visibility = if (!s.isNullOrEmpty()) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        fun submitQuery(raw: String) {
            val q = raw.trim()
            if (q.isEmpty()) return
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(input.windowToken, 0)
            searchOverlayCooldownUntil = System.currentTimeMillis() + 700L
            dialog.dismiss()
            if (tabs.isNotEmpty()) {
                val curIdx = activeTabIndex.coerceIn(0, tabs.lastIndex)
                tabs.forEachIndexed { idx, t ->
                    t.webView.visibility = if (idx == curIdx) View.VISIBLE else View.GONE
                }
                homeChooserContainer.visibility = View.GONE
                toolbar.visibility = if (activeTab.modeHomeUrl == null) View.VISIBLE else View.GONE
                urlBar.clearFocus()
                webView.bringToFront()
            }
            navigateToInput(q)
        }
        goBtn.setOnClickListener { submitQuery(input.text.toString()) }
        input.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_SEND ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                submitQuery(input.text.toString())
                true
            } else false
        }
        pill.addView(backBtn)
        pill.addView(input)
        pill.addView(clearBtn)
        pill.addView(goBtn)
        topBar.addView(pill)
        root.addView(topBar)

        val hScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt())
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun removeBookmarkByUrl(targetUrl: String) {
            val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
            val raw = prefs.getString("items", "[]") ?: "[]"
            val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
            val updated = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("url") != targetUrl) updated.put(obj)
            }
            prefs.edit().putString("items", updated.toString()).apply()
        }

        lateinit var renderBookmarksRow: () -> Unit

        fun showAddBookmarkDialog() {
            val addDlg = android.app.Dialog(this).apply {
                requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
                window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 20 * dp
                    setColor(Color.parseColor("#13131A"))
                    setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                }
                setPadding((20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt(), (18 * dp).toInt())
            }
            card.addView(TextView(this).apply {
                text = "Add Favorite"
                setTextColor(Color.WHITE)
                textSize = 18f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (14 * dp).toInt() }
            })
            fun themedInput(hintText: String): EditText {
                return EditText(this).apply {
                    hint = hintText
                    setHintTextColor(Color.parseColor("#71717A"))
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    isSingleLine = true
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 12 * dp
                        setColor(Color.parseColor("#18181B"))
                        setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                    }
                    setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (10 * dp).toInt() }
                }
            }
            val nameInput = themedInput("Name (e.g. Google)")
            val urlInput = themedInput("URL (e.g. google.com)").apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            }
            card.addView(nameInput)
            card.addView(urlInput)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * dp).toInt() }
            }
            val cancelBtn = TextView(this).apply {
                text = "Cancel"
                setTextColor(Color.parseColor("#D4D4D8"))
                textSize = 14f
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 12 * dp
                    setColor(Color.parseColor("#1F1F26"))
                    setStroke((1 * dp).toInt(), Color.parseColor("#2E2E38"))
                }
                setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (6 * dp).toInt()
                }
                setOnClickListener { addDlg.dismiss() }
            }
            val saveBtn = TextView(this).apply {
                text = "Save"
                setTextColor(Color.parseColor("#04150E"))
                textSize = 14f
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 12 * dp
                    setColor(Color.parseColor("#10B981"))
                }
                setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (6 * dp).toInt()
                }
                setOnClickListener {
                    val rawUrl = urlInput.text.toString().trim()
                    if (rawUrl.isEmpty()) {
                        Toast.makeText(this@BrowserActivity, "Enter a URL", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    val name = nameInput.text.toString().trim().ifEmpty {
                        rawUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.")
                    }
                    recordJsonEntry("melox_bookmarks", name, fullUrl, 50)
                    addDlg.dismiss()
                    renderBookmarksRow()
                }
            }
            btnRow.addView(cancelBtn)
            btnRow.addView(saveBtn)
            card.addView(btnRow)

            val wrap = FrameLayout(this).apply {
                setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
                addView(card, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ))
            }
            addDlg.setContentView(wrap)
            addDlg.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addDlg.show()
        }

        renderBookmarksRow = {
            row.removeAllViews()
            if (activeTab.isPrivate) {
                hScroll.visibility = View.GONE
            } else {
            hScroll.visibility = View.VISIBLE
            val prefs = getSharedPreferences("melox_bookmarks", MODE_PRIVATE)
            val raw = prefs.getString("items", "[]") ?: "[]"
            val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val bUrl = obj.optString("url").trim()
                if (bUrl.isEmpty()) continue
                val bTitle = obj.optString("title").trim().ifEmpty {
                    bUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.")
                }
                val letter = bTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "★"
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                    setOnClickListener { submitQuery(bUrl) }
                    setOnLongClickListener {
                        AlertDialog.Builder(this@BrowserActivity)
                            .setTitle("Remove Favorite")
                            .setMessage("Remove \"$bTitle\"?")
                            .setPositiveButton("Remove") { _, _ ->
                                removeBookmarkByUrl(bUrl)
                                renderBookmarksRow()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                        true
                    }
                }
                val circle = TextView(this).apply {
                    text = letter
                    textSize = 18f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.parseColor("#18181B"))
                        setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
                    }
                    layoutParams = LinearLayout.LayoutParams((48 * dp).toInt(), (48 * dp).toInt())
                }
                val lbl = TextView(this).apply {
                    text = bTitle
                    textSize = 11f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(Color.parseColor("#A1A1AA"))
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams((64 * dp).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = (6 * dp).toInt()
                    }
                }
                item.addView(circle)
                item.addView(lbl)
                row.addView(item)
            }
            val addItem = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                setOnClickListener { showAddBookmarkDialog() }
            }
            val plusCircle = TextView(this).apply {
                text = "+"
                textSize = 24f
                setTextColor(Color.parseColor("#10B981"))
                gravity = Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.parseColor("#1410B981"))
                    setStroke((1 * dp).toInt(), Color.parseColor("#4410B981"))
                }
                layoutParams = LinearLayout.LayoutParams((48 * dp).toInt(), (48 * dp).toInt())
            }
            val plusLbl = TextView(this).apply {
                text = "Add"
                textSize = 11f
                setTextColor(Color.parseColor("#A1A1AA"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams((64 * dp).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (6 * dp).toInt()
                }
            }
            addItem.addView(plusCircle)
            addItem.addView(plusLbl)
            row.addView(addItem)
            }
        }
        renderBookmarksRow()
        hScroll.addView(row)
        root.addView(hScroll)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(spacer)

        dialog.setContentView(root)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        input.requestFocus()
        input.postDelayed({
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 80L)
    }

    private fun navigateToInput(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        if (!activeTab.isPrivate) {
            recordSearchQuery(trimmed)
        }

        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> if (activeTab.isPrivate) {
                "https://search.brave.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
            } else {
                "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
            }
        }
        webView.loadUrl(ShieldsBlocker.stripTrackingParams(targetUrl))
    }

    private fun injectBackgroundAndAdBlockScripts(targetTab: BrowserTab = activeTab) {
        val shieldsOn = ShieldsBlocker.enabled
        val desktopOn = targetTab.isDesktopMode
        val js = """
            (function() {
              if (${if (desktopOn) "true" else "false"} && document.head) {
                var vp = document.querySelector('meta[name="viewport"]');
                if (!vp) {
                  vp = document.createElement('meta');
                  vp.name = 'viewport';
                  document.head.appendChild(vp);
                }
                vp.setAttribute('content', 'width=1280');
              }
              if (!window.__meloxVisibilitySpoofed) {
                window.__meloxVisibilitySpoofed = true;
                window.__meloxActionHandlers = window.__meloxActionHandlers || {};
                if (navigator.mediaSession && navigator.mediaSession.setActionHandler && !navigator.mediaSession.__meloxWrapped) {
                  navigator.mediaSession.__meloxWrapped = true;
                  var origSetAction = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
                  navigator.mediaSession.setActionHandler = function(action, handler) {
                    if (handler) {
                      window.__meloxActionHandlers[action] = handler;
                    } else {
                      delete window.__meloxActionHandlers[action];
                    }
                    try { return origSetAction(action, handler); } catch (_) {}
                  };
                }
                if (!HTMLMediaElement.prototype.__meloxPlayHooked) {
                  HTMLMediaElement.prototype.__meloxPlayHooked = true;
                  var origHtmlPlay = HTMLMediaElement.prototype.play;
                  HTMLMediaElement.prototype.play = function() {
                    window.__meloxActiveMediaEl = this;
                    window.__meloxWasPlaying = true;
                    window.__meloxUserPaused = false;
                    window.__meloxLastPauseAt = 0;
                    var self = this;
                    try {
                      if (window.__meloxForceNotify) {
                        setTimeout(window.__meloxForceNotify, 150);
                        setTimeout(window.__meloxForceNotify, 600);
                      }
                      self.addEventListener('ended', function() {
                        if (location.hostname.indexOf('spotify.com') !== -1) {
                          setTimeout(function() {
                            var pb = document.querySelector('button[aria-label="Pause" i], [data-testid="control-button-playpause"][aria-label*="Pause" i]');
                            if (!pb) {
                              var nb = document.querySelector('[data-testid="control-button-skip-forward"], button[aria-label="Next" i], button[aria-label*="Skip to next" i]');
                              if (nb && !nb.disabled) nb.click();
                            }
                          }, 700);
                        }
                      }, { once: true });
                    } catch (_) {}
                    return origHtmlPlay.apply(this, arguments);
                  };
                  document.addEventListener('pause', function(ev) {
                    var el = ev.target;
                    if (!el || (el.tagName !== 'AUDIO' && el.tagName !== 'VIDEO')) return;
                    if (el.ended) return;
                    if (window.__meloxMiniLock && !window.__meloxAllowMiniPause) return;
                    var anyOtherPlaying = false;
                    document.querySelectorAll('audio, video').forEach(function(m) {
                      if (m !== el && !m.paused && !m.ended) anyOtherPlaying = true;
                    });
                    if (!anyOtherPlaying) {
                      window.__meloxUserPaused = true;
                      window.__meloxWasPlaying = false;
                      window.__meloxLastPauseAt = Date.now();
                      if (window.__meloxBgTimers) {
                        window.__meloxBgTimers.forEach(function(id) { try { clearTimeout(id); } catch(_) {} });
                        window.__meloxBgTimers = [];
                      }
                    }
                  }, true);
                }
                try {
                  Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                  Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                  Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
                  Object.defineProperty(document, 'webkitVisibilityState', { get: function() { return 'visible'; }, configurable: true });
                  document.hasFocus = function() { return true; };
                } catch (_) {}
                var blockEvt = function(e) { e.stopImmediatePropagation(); };
                ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'].forEach(function(evt) {
                  window.addEventListener(evt, blockEvt, true);
                  document.addEventListener(evt, blockEvt, true);
                });
                window.addEventListener('blur', blockEvt, true);
                if (location.hostname.indexOf('youtube.com') !== -1 && !window.__meloxAntiIdleHooked) {
                  window.__meloxAntiIdleHooked = true;
                  try { window._lact = Date.now(); } catch (_) {}
                  setInterval(function() {
                    try { window._lact = Date.now(); } catch (_) {}
                    try {
                      var dialogs = document.querySelectorAll('ytmusic-you-there-renderer, ytd-you-there-renderer, ytm-you-there-renderer, yt-confirm-dialog-renderer, tp-yt-paper-dialog');
                      for (var i = 0; i < dialogs.length; i++) {
                        var d = dialogs[i];
                        var txt = (d.textContent || '').toLowerCase();
                        if (txt.indexOf('continue watching') !== -1 || txt.indexOf('video paused') !== -1 || txt.indexOf('are you still watching') !== -1) {
                          var yesBtn = d.querySelector('#confirm-button button, #confirm-button, button, yt-button-renderer');
                          if (yesBtn && /yes|ok|continue/i.test((yesBtn.textContent || '').trim())) {
                            try { yesBtn.click(); } catch (_) {}
                          }
                          var paper = d.closest ? (d.closest('tp-yt-paper-dialog') || d) : d;
                          paper.style.setProperty('display', 'none', 'important');
                          var bd = document.querySelector('tp-yt-iron-overlay-backdrop');
                          if (bd) bd.style.setProperty('display', 'none', 'important');
                          document.querySelectorAll('video, audio').forEach(function(m) {
                            try { if (m.paused && !m.ended) m.play(); } catch (_) {}
                          });
                        }
                      }
                    } catch (_) {}
                  }, 1200);
                }
                window.__meloxTouchHeld = false;
                window.__meloxTouchDownAt = 0;
                ['touchstart', 'pointerdown'].forEach(function(ev) {
                  window.addEventListener(ev, function() {
                    window.__meloxTouchHeld = true;
                    window.__meloxTouchDownAt = Date.now();
                  }, true);
                });
                ['touchend', 'touchcancel'].forEach(function(ev) {
                  window.addEventListener(ev, function() {
                    setTimeout(function() { window.__meloxTouchHeld = false; }, 450);
                  }, true);
                });
                var lpPrDesc = null;
                try {
                  lpPrDesc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate');
                } catch (_) {}
                function setVideoRateRaw(v, rate) {
                  if (!v) return;
                  try {
                    if (lpPrDesc && lpPrDesc.set) lpPrDesc.set.call(v, rate);
                    else v.playbackRate = rate;
                  } catch (_) {}
                }
                function isTouchSpeedBlock() {
                  if (Date.now() < (window.__meloxMultiTouchCooldown || 0)) return true;
                  if (window.__meloxLongPress2xActive) return false;
                  return window.__meloxTouchHeld || (Date.now() - (window.__meloxTouchDownAt || 0) < 4000);
                }
                if (location.hostname.indexOf('youtube.com') !== -1 && location.hostname !== 'music.youtube.com' && !window.__meloxYt2xHooked) {
                  window.__meloxYt2xHooked = true;
                  var lpTimer = null, lpX = 0, lpY = 0, lpBadge = null;
                  var lpActivePointers = {};
                  function lpPointerCount() {
                    var c = 0;
                    for (var k in lpActivePointers) { if (lpActivePointers.hasOwnProperty(k)) c++; }
                    return c;
                  }
                  function show2xBadge(show) {
                    if (show) {
                      if (!lpBadge && document.body) {
                        lpBadge = document.createElement('div');
                        lpBadge.textContent = '2× ▸▸';
                        lpBadge.style.cssText = 'position:fixed;top:16px;left:50%;transform:translateX(-50%);background:rgba(15,15,15,0.78);border:1px solid rgba(255,255,255,0.14);color:#fff;font-size:12px;font-weight:700;padding:5px 14px;border-radius:999px;z-index:2147483647;pointer-events:none;font-family:sans-serif;letter-spacing:0.4px;opacity:0;transition:opacity 0.12s ease;';
                        document.body.appendChild(lpBadge);
                      }
                      if (lpBadge) {
                        lpBadge.style.display = 'block';
                        requestAnimationFrame(function() { if (lpBadge) lpBadge.style.opacity = '1'; });
                      }
                    } else if (lpBadge) {
                      lpBadge.style.opacity = '0';
                      setTimeout(function() { if (lpBadge && !window.__meloxLongPress2xActive) lpBadge.style.display = 'none'; }, 120);
                    }
                  }
                  function stop2xHold() {
                    if (lpTimer) { clearTimeout(lpTimer); lpTimer = null; }
                    if (window.__meloxLongPress2xActive) {
                      window.__meloxLongPress2xActive = false;
                      show2xBadge(false);
                    }
                    document.querySelectorAll('video').forEach(function(v) {
                      if (v.playbackRate === 2) setVideoRateRaw(v, v.__meloxPrevRate || 1);
                    });
                  }
                  window.__meloxStop2xHold = stop2xHold;
                  function kill2xMultiTouch() {
                    window.__meloxMultiTouchCooldown = Date.now() + 1200;
                    stop2xHold();
                    document.querySelectorAll('video').forEach(function(v) {
                      if (v.playbackRate === 2) setVideoRateRaw(v, 1);
                    });
                  }
                  window.addEventListener('pointerdown', function(ev) {
                    if (ev && typeof ev.pointerId !== 'undefined') lpActivePointers[ev.pointerId] = true;
                    if (lpPointerCount() > 1) kill2xMultiTouch();
                  }, { capture: true, passive: true });
                  ['pointerup', 'pointercancel'].forEach(function(en) {
                    window.addEventListener(en, function(ev) {
                      if (ev && typeof ev.pointerId !== 'undefined') delete lpActivePointers[ev.pointerId];
                      stop2xHold();
                    }, { capture: true, passive: true });
                  });
                  window.addEventListener('touchstart', function(ev) {
                    if (!ev.touches || ev.touches.length !== 1 || lpPointerCount() > 1) {
                      kill2xMultiTouch();
                      return;
                    }
                    if (Date.now() < (window.__meloxMultiTouchCooldown || 0)) return;
                    if (location.pathname.indexOf('/watch') !== 0 && !document.fullscreenElement) return;
                    var tgt = ev.target;
                    if (!tgt || !tgt.closest || !tgt.closest('#player-container-id, .html5-video-player, video')) return;
                    if (tgt.closest('.ytp-chrome-bottom, .ytp-progress-bar-container, button')) return;
                    lpX = ev.touches[0].clientX;
                    lpY = ev.touches[0].clientY;
                    if (lpTimer) clearTimeout(lpTimer);
                    lpTimer = setTimeout(function() {
                      lpTimer = null;
                      if (lpPointerCount() > 1 || Date.now() < (window.__meloxMultiTouchCooldown || 0)) return;
                      var v = document.querySelector('video');
                      if (!v || v.paused || v.ended) return;
                      v.__meloxPrevRate = (v.playbackRate && v.playbackRate !== 2) ? v.playbackRate : 1;
                      window.__meloxLongPress2xActive = true;
                      setVideoRateRaw(v, 2);
                      try { if (navigator.vibrate) navigator.vibrate(18); } catch (_) {}
                      show2xBadge(true);
                    }, 480);
                  }, { capture: true, passive: true });
                  window.addEventListener('touchmove', function(ev) {
                    if (!ev.touches || ev.touches.length !== 1 || lpPointerCount() > 1) {
                      kill2xMultiTouch();
                      return;
                    }
                    var dx = ev.touches[0].clientX - lpX;
                    var dy = ev.touches[0].clientY - lpY;
                    if (dx * dx + dy * dy > 144) stop2xHold();
                  }, { capture: true, passive: true });
                  ['touchend', 'touchcancel'].forEach(function(en) {
                    window.addEventListener(en, stop2xHold, { capture: true, passive: true });
                  });
                }
                try {
                  var prDesc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate');
                  if (prDesc && prDesc.set && !HTMLMediaElement.prototype.__meloxPrGuarded) {
                    HTMLMediaElement.prototype.__meloxPrGuarded = true;
                    Object.defineProperty(HTMLMediaElement.prototype, 'playbackRate', {
                      get: function() { return prDesc.get.call(this); },
                      set: function(val) {
                        if (val >= 1.9 && !window.__meloxLongPress2xActive && isTouchSpeedBlock()) return;
                        return prDesc.set.call(this, val);
                      },
                      configurable: true
                    });
                  }
                } catch (_) {}
                window.addEventListener('ratechange', function(e) {
                  var v = e.target;
                  if (v && v.tagName === 'VIDEO' && v.playbackRate >= 1.9 && !window.__meloxLongPress2xActive) {
                    setVideoRateRaw(v, 1);
                  }
                }, true);
              }

              if (location.hostname.indexOf('youtube.com') !== -1 && !window.__meloxYtmTouchGuard) {
                window.__meloxYtmTouchGuard = true;
                var isYtmOnly = (location.hostname === 'music.youtube.com');
                var ytmMoveThreshSq = isYtmOnly ? 49 : 196;
                var ytmStartX = 0, ytmStartY = 0, ytmMoved = false, ytmStartAt = 0, ytmWasScrolling = false;
                window.__meloxYtmLastScrollAt = 0;
                window.addEventListener('touchstart', function(ev) {
                  if (ev.touches && ev.touches.length === 1) {
                    ytmStartX = ev.touches[0].clientX;
                    ytmStartY = ev.touches[0].clientY;
                    ytmStartAt = Date.now();
                    ytmMoved = false;
                    ytmWasScrolling = (Date.now() - window.__meloxYtmLastScrollAt) < (isYtmOnly ? 220 : 100);
                  }
                }, { capture: true, passive: true });
                window.addEventListener('touchmove', function(ev) {
                  if (ev.touches && ev.touches.length === 1) {
                    var dx = ev.touches[0].clientX - ytmStartX;
                    var dy = ev.touches[0].clientY - ytmStartY;
                    if (dx * dx + dy * dy > ytmMoveThreshSq) {
                      ytmMoved = true;
                      window.__meloxYtmLastScrollAt = Date.now();
                    }
                  }
                }, { capture: true, passive: true });
                window.addEventListener('touchcancel', function() {
                  ytmMoved = true;
                }, { capture: true, passive: true });
                window.addEventListener('scroll', function() {
                  window.__meloxYtmLastScrollAt = Date.now();
                }, { capture: true, passive: true });
                window.addEventListener('click', function(ev) {
                  var tgt = ev.target;
                  if (tgt && tgt.closest && tgt.closest('ytmusic-nav-bar, ytmusic-player-bar, ytmusic-pivot-bar-renderer, ytm-mobile-topbar-renderer, ytm-pivot-bar-renderer, #player-container-id, .ytp-chrome-bottom')) return;
                  if (isYtmOnly && (!navigator.onLine || (tgt && tgt.closest && tgt.closest('.skeleton, [is-loading]')))) {
                    if (ev.cancelable) ev.preventDefault();
                    ev.stopPropagation();
                    ev.stopImmediatePropagation();
                    return;
                  }
                  var heldMs = ytmStartAt > 0 ? (Date.now() - ytmStartAt) : 100;
                  if (ytmMoved || ytmWasScrolling || heldMs > (isYtmOnly ? 420 : 750)) {
                    if (ev.cancelable) ev.preventDefault();
                    ev.stopPropagation();
                    ev.stopImmediatePropagation();
                  }
                }, true);
              }

              window.__meloxIsPrivate = ${if (targetTab.isPrivate) "true" else "false"};
              window.__meloxShieldsEnabled = ${if (shieldsOn) "true" else "false"};
              if (!window.__meloxBfCacheReady && location.hostname.indexOf('youtube.com') === -1 && location.hostname.indexOf('spotify.com') === -1 && location.hostname.indexOf('melox.local') === -1) {
                window.__meloxBfCacheReady = true;
                try {
                  if (!EventTarget.prototype.__meloxBfAddGuarded) {
                    EventTarget.prototype.__meloxBfAddGuarded = true;
                    var __origBfAdd = EventTarget.prototype.addEventListener;
                    EventTarget.prototype.addEventListener = function(type, fn, opts) {
                      if ((this === window || this === document) && (type === 'unload' || type === 'beforeunload')) return;
                      return __origBfAdd.call(this, type, fn, opts);
                    };
                  }
                  var __scrollKey = '__melox_sy_' + (location.href || '').split('#')[0];
                  var __saveScroll = function() {
                    try {
                      var y = window.scrollY || document.documentElement.scrollTop || 0;
                      if (y > 0) sessionStorage.setItem(__scrollKey, String(Math.round(y)));
                    } catch (_) {}
                  };
                  window.addEventListener('pagehide', __saveScroll, { passive: true });
                  document.addEventListener('visibilitychange', function() {
                    if (document.visibilityState === 'hidden') __saveScroll();
                  }, { passive: true });
                  var __restoreScroll = function() {
                    try {
                      var raw = sessionStorage.getItem(__scrollKey);
                      var y = raw ? parseInt(raw, 10) : 0;
                      if (y > 0) {
                        setTimeout(function() { window.scrollTo(0, y); }, 60);
                        setTimeout(function() { window.scrollTo(0, y); }, 280);
                      }
                    } catch (_) {}
                  };
                  var __navEntries = (window.performance && performance.getEntriesByType) ? performance.getEntriesByType('navigation') : [];
                  if (__navEntries && __navEntries[0] && __navEntries[0].type === 'back_forward') {
                    if (document.readyState === 'loading') {
                      document.addEventListener('DOMContentLoaded', __restoreScroll, { once: true });
                    } else {
                      __restoreScroll();
                    }
                  }
                } catch (_) {}
              }
              if (window.__meloxIsPrivate && !document.getElementById('__melox_private_clean_css') && document.head) {
                var pst = document.createElement('style');
                pst.id = '__melox_private_clean_css';
                pst.textContent = 'a[href*="accounts.google.com/ServiceLogin"], a[href*="accounts.google.com/signin"], a[href*="accounts.google.com/InteractiveLogin"], a[aria-label*="Sign in" i], button[aria-label*="Sign in" i], [aria-label*="Sign in to Google" i], [aria-label*="About this page" i], [aria-label*="About this result" i], [aria-label*="More about this" i], [jsaction*="about_this_result"] { display: none !important; }';
                document.head.appendChild(pst);
              }
              if (window.__meloxShieldsEnabled && !window.__meloxAdBlockHooked) {
                window.__meloxAdBlockHooked = true;
                window.open = function() {
                  return {
                    closed: false,
                    focus: function() {},
                    blur: function() {},
                    close: function() {},
                    postMessage: function() {},
                    location: { href: '', assign: function() {}, replace: function() {} },
                    document: { write: function() {}, writeln: function() {}, open: function() {}, close: function() {} }
                  };
                };
                if (window.Notification && Notification.requestPermission) {
                  try { Notification.requestPermission = function() { return Promise.resolve('denied'); }; } catch (_) {}
                }
                function isMeloxTrustedUrl(u) {
                  return /google\.|youtube\.|youtu\.be|spotify\.|scdn\.co|melox\.local|search\.brave\.com|brave\.com|github\.com|hubcloud|gdflix|filepress|drive\.google|mega\.nz|mediafire\.com|gofile\.io|pixeldrain\.com|telegram\.|t\.me/i.test(u || '');
                }
                function isMeloxBlockedAdUrl(u) {
                  if (!u) return false;
                  var lu = String(u).toLowerCase();
                  if (lu.indexOf('blob:') === 0 || lu.indexOf('data:') === 0 || lu.indexOf('javascript:') === 0 || lu.indexOf('#') === 0) return false;
                  if (isMeloxTrustedUrl(lu)) return false;
                  if (/1xbet|1xgames|betway|melbet|parimatch|fairplay|lotus365|reddyanna|teenpatti|rummy|popads|propeller|adsterra|monetag|clickadu|galaksion|admaven|popcash|popunder|exoclick|trafficjunky|juicyads|adcash|onclickmax|onclickalgo|onclickperf|rollerads|evadav|richads|hilltopads|mostbet|4rabet|1win|linebet|stripchat|chaturbate|bongacams|xhamsterlive|faphouse|xhspot|xhads|\/spots\/|afu\.php|apu\.php|smartlink|directlink|\/adclick|\/pop-under|\/invoke\.js/i.test(lu)) {
                    return true;
                  }
                  return false;
                }
                if (location.hostname.indexOf('youtube.com') === -1 && location.hostname.indexOf('google.') === -1 && location.hostname.indexOf('spotify.com') === -1 && location.hostname.indexOf('melox.local') === -1 && location.hostname.indexOf('brave.com') === -1) {
                  if (!EventTarget.prototype.__meloxAddEvtGuarded) {
                    EventTarget.prototype.__meloxAddEvtGuarded = true;
                    var origAddEvt = EventTarget.prototype.addEventListener;
                    EventTarget.prototype.addEventListener = function(type, listener, opts) {
                      if ((this === window || this === document || this === document.body || this === document.documentElement) &&
                          /^(click|mousedown|mouseup|touchstart|touchend|pointerdown|pointerup)$/i.test(type || '') &&
                          typeof listener === 'function') {
                        var src = '';
                        try { src = Function.prototype.toString.call(listener); } catch (_) {}
                        if (/1xbet|adsterra|propeller|monetag|popads|popunder|afu\.php|apu\.php|smartlink|directlink/i.test(src)) {
                          return;
                        }
                      }
                      return origAddEvt.call(this, type, listener, opts);
                    };
                  }
                  if (!HTMLAnchorElement.prototype.__meloxClickGuarded) {
                    HTMLAnchorElement.prototype.__meloxClickGuarded = true;
                    var origAnchorClick = HTMLAnchorElement.prototype.click;
                    HTMLAnchorElement.prototype.click = function() {
                      var href = this.getAttribute('href') || this.href || '';
                      if (!this.hasAttribute('download') && href.indexOf('blob:') !== 0 && href.indexOf('data:') !== 0) {
                        if (isMeloxBlockedAdUrl(href)) {
                          return;
                        }
                      }
                      return origAnchorClick.apply(this, arguments);
                    };
                  }
                  if (!window.__meloxClickHijackGuarded) {
                    window.__meloxClickHijackGuarded = true;
                    window.__meloxPassThroughDepth = 0;
                    function meloxPeelAndClick(ev, firstEl) {
                      if (window.__meloxPassThroughDepth > 0) return false;
                      window.__meloxPassThroughDepth = 1;
                      try {
                        var x = ev.clientX, y = ev.clientY;
                        var cur = firstEl;
                        var peeled = 0;
                        while (cur && peeled < 4) {
                          if (cur.nodeType !== 1) break;
                          var curA = cur.closest ? cur.closest('a[href]') : null;
                          if (curA) {
                            var ah = curA.getAttribute('href') || curA.href || '';
                            if (!isMeloxBlockedAdUrl(ah)) {
                              if (peeled > 0) {
                                var realUrl = curA.href || ah;
                                if (realUrl && realUrl.indexOf('javascript:') !== 0) {
                                  window.location.href = realUrl;
                                  return true;
                                }
                                try { curA.click(); } catch (_) {}
                                return true;
                              }
                              return false;
                            }
                            curA.style.setProperty('display', 'none', 'important');
                            curA.style.setProperty('pointer-events', 'none', 'important');
                            peeled++;
                            cur = (x || y) ? document.elementFromPoint(x, y) : null;
                            continue;
                          }
                          if (cur.tagName === 'DIV' || cur.tagName === 'SPAN') {
                            if (cur.closest && cur.closest('video, #player, .player, [class*="player"], [id*="player"], button, form')) {
                              if (peeled > 0) {
                                try { cur.click(); } catch (_) {}
                                return true;
                              }
                              return false;
                            }
                            var cs = window.getComputedStyle(cur);
                            var zi = cs ? (parseInt(cs.zIndex, 10) || 0) : 0;
                            var r = cur.getBoundingClientRect();
                            var bg = (cs && cs.backgroundColor) || '';
                            var isTrans = cs && (cs.opacity === '0' || bg === 'transparent' || bg === 'rgba(0, 0, 0, 0)');
                            var hasText = (cur.textContent || '').trim().length > 0;
                            var hasCtrl = !!(cur.querySelector && cur.querySelector('video, iframe, img, input, button, select, textarea, a'));
                            if (cs && cs.position === 'fixed' && zi >= 50 && isTrans && !hasText && !hasCtrl && r.width >= window.innerWidth * 0.7 && r.height >= window.innerHeight * 0.7) {
                              cur.style.setProperty('display', 'none', 'important');
                              cur.style.setProperty('pointer-events', 'none', 'important');
                              peeled++;
                              cur = (x || y) ? document.elementFromPoint(x, y) : null;
                              continue;
                            }
                          }
                          if (peeled > 0) {
                            try { cur.click(); } catch (_) {}
                            return true;
                          }
                          return false;
                        }
                        return peeled > 0;
                      } catch (_) {
                        return false;
                      } finally {
                        window.__meloxPassThroughDepth = 0;
                      }
                    }
                    ['touchend', 'pointerup'].forEach(function(en) {
                      document.addEventListener(en, function(ev) {
                        if (!window.__meloxShieldsEnabled || !ev.isTrusted) return;
                        var tgt = ev.target;
                        var a = tgt && tgt.closest ? tgt.closest('a[href]') : null;
                        if (!a) return;
                        var ah = a.getAttribute('href') || a.href || '';
                        if (isMeloxBlockedAdUrl(ah)) {
                          if (ev.cancelable) ev.preventDefault();
                          ev.stopPropagation();
                          ev.stopImmediatePropagation();
                        }
                      }, true);
                    });
                    document.addEventListener('click', function(ev) {
                      if (!window.__meloxShieldsEnabled || !ev.isTrusted) return;
                      var tgt = ev.target;
                      if (!tgt) return;
                      var a = tgt.closest ? tgt.closest('a[href]') : null;
                      if (a) {
                        var rawHref = (a.getAttribute('href') || '').trim();
                        var fullHref = a.href || rawHref;
                        if (isMeloxBlockedAdUrl(fullHref) || isMeloxBlockedAdUrl(rawHref)) {
                          if (ev.cancelable) ev.preventDefault();
                          ev.stopPropagation();
                          ev.stopImmediatePropagation();
                          meloxPeelAndClick(ev, a);
                          return;
                        }
                        var isUiToggle = a.hasAttribute('data-toggle') || a.hasAttribute('data-bs-toggle') ||
                          a.hasAttribute('aria-expanded') || a.hasAttribute('aria-controls') ||
                          a.hasAttribute('download') || (a.getAttribute('role') || '').toLowerCase() === 'button';
                        var isRealNav = rawHref && rawHref !== '#' &&
                          rawHref.indexOf('#') !== 0 &&
                          rawHref.toLowerCase().indexOf('javascript:') !== 0 &&
                          (fullHref.indexOf('http://') === 0 || fullHref.indexOf('https://') === 0);
                        if (isRealNav && !isUiToggle && !(a.closest && a.closest('video, #player, .player, [class*="player"], [id*="player"]'))) {
                          if ((a.getAttribute('target') || '').toLowerCase() === '_blank') {
                            a.removeAttribute('target');
                          }
                          var curHref = (window.location.href || '').split('#')[0];
                          var targetClean = (fullHref || '').split('#')[0];
                          var nowTs = Date.now();
                          if (targetClean === curHref || (window.__meloxLastNavUrl === targetClean && (nowTs - (window.__meloxLastNavAt || 0)) < 900)) {
                            if (ev.cancelable) ev.preventDefault();
                            ev.stopPropagation();
                            ev.stopImmediatePropagation();
                            return;
                          }
                          window.__meloxLastNavUrl = targetClean;
                          window.__meloxLastNavAt = nowTs;
                          ev.stopPropagation();
                          ev.stopImmediatePropagation();
                          if (ev.cancelable) ev.preventDefault();
                          window.location.assign(fullHref);
                          return;
                        }
                        return;
                      }
                      if (tgt.nodeType === 1 && (tgt.tagName === 'DIV' || tgt.tagName === 'SPAN')) {
                        if (meloxPeelAndClick(ev, tgt)) {
                          if (ev.cancelable) ev.preventDefault();
                          ev.stopPropagation();
                          ev.stopImmediatePropagation();
                        }
                      }
                    }, true);
                  }
                }
                if (window.XMLHttpRequest && !XMLHttpRequest.prototype.__meloxXhrGuarded) {
                  XMLHttpRequest.prototype.__meloxXhrGuarded = true;
                  var origXhrOpen = XMLHttpRequest.prototype.open;
                  XMLHttpRequest.prototype.open = function(method, url) {
                    if (window.__meloxShieldsEnabled && url) {
                      var su = String(url);
                      var lu = su.toLowerCase();
                      var isSpAd = /spotify\.com/i.test(lu) && (
                        lu.indexOf('/ads/') !== -1 || lu.indexOf('/ad-logic/') !== -1 ||
                        lu.indexOf('/adlogic/') !== -1 || lu.indexOf('/esperanto/spotify.ads') !== -1 ||
                        lu.indexOf('/sponsored') !== -1 || lu.indexOf('/hpto') !== -1 ||
                        lu.indexOf('adeventtracker.spotify.com') !== -1
                      );
                      var isVastAd = /\/vast([.?\/]|$)|vast\.xml|\/vmap|imasdk\.googleapis|\/preroll|\/midroll/i.test(lu);
                      if (isSpAd || isVastAd || isMeloxBlockedAdUrl(su)) {
                        var args = Array.prototype.slice.call(arguments);
                        args[1] = isVastAd ? 'data:text/xml,%3CVAST%20version%3D%223.0%22%3E%3C%2FVAST%3E' : 'data:application/json,{}';
                        return origXhrOpen.apply(this, args);
                      }
                    }
                    return origXhrOpen.apply(this, arguments);
                  };
                }
                function stripAdsFromJson(obj) {
                  if (!obj || typeof obj !== 'object') return obj;
                  if (obj.adPlacements) obj.adPlacements = [];
                  if (obj.playerAds) obj.playerAds = [];
                  if (obj.adSlots) obj.adSlots = [];
                  delete obj.adPlacements;
                  delete obj.playerAds;
                  delete obj.adSlots;
                  delete obj.adBreakHeartbeatParams;
                  delete obj.adBreakParams;
                  delete obj.adLayoutParams;
                  if (obj.playerResponse && typeof obj.playerResponse === 'object') {
                    delete obj.playerResponse.adPlacements;
                    delete obj.playerResponse.playerAds;
                    delete obj.playerResponse.adSlots;
                    delete obj.playerResponse.adBreakHeartbeatParams;
                    delete obj.playerResponse.adBreakParams;
                  }
                  return obj;
                }
                if (location.hostname.indexOf('youtube.com') !== -1) {
                  try {
                    if (window.ytInitialPlayerResponse) stripAdsFromJson(window.ytInitialPlayerResponse);
                    if (!window.__meloxYtInitPrHooked) {
                      window.__meloxYtInitPrHooked = true;
                      var __ytInitPrVal = window.ytInitialPlayerResponse;
                      Object.defineProperty(window, 'ytInitialPlayerResponse', {
                        configurable: true,
                        enumerable: true,
                        get: function() { return __ytInitPrVal; },
                        set: function(v) { __ytInitPrVal = stripAdsFromJson(v); }
                      });
                    }
                  } catch (_) {}
                  try {
                    if (!JSON.__meloxParseHooked) {
                      JSON.__meloxParseHooked = true;
                      var __origJsonParse = JSON.parse;
                      JSON.parse = function() {
                        var res = __origJsonParse.apply(this, arguments);
                        if (window.__meloxShieldsEnabled && res && typeof res === 'object' &&
                            (res.adPlacements || res.playerAds || res.adSlots || res.adBreakHeartbeatParams || res.adBreakParams ||
                             (res.playerResponse && (res.playerResponse.adPlacements || res.playerResponse.playerAds)))) {
                          stripAdsFromJson(res);
                        }
                        return res;
                      };
                    }
                  } catch (_) {}
                }
                var origFetch = window.fetch;
                if (origFetch) {
                  window.fetch = function(input, init) {
                    var url = (typeof input === 'string') ? input : (input && input.url) || '';
                    if (window.__meloxShieldsEnabled && url && /\/vast([.?\/]|$)|vast\.xml|\/vmap|imasdk\.googleapis|\/preroll|\/midroll/i.test(url)) {
                      return Promise.resolve(new Response('<VAST version="3.0"></VAST>', {
                        status: 200,
                        headers: { 'content-type': 'text/xml' }
                      }));
                    }
                    if (window.__meloxShieldsEnabled && url && /spotify\.com/i.test(url)) {
                      var lu = url.toLowerCase();
                      if (lu.indexOf('/ads/') !== -1 || lu.indexOf('/ad-logic/') !== -1 ||
                          lu.indexOf('/adlogic/') !== -1 || lu.indexOf('/esperanto/spotify.ads') !== -1 ||
                          lu.indexOf('/sponsored') !== -1 || lu.indexOf('/hpto') !== -1 ||
                          lu.indexOf('adeventtracker.spotify.com') !== -1) {
                        return Promise.resolve(new Response('{}', {
                          status: 200,
                          headers: { 'content-type': 'application/json' }
                        }));
                      }
                    }
                    return origFetch.apply(this, arguments).then(function(res) {
                      if (window.__meloxShieldsEnabled && res.ok && url.indexOf('/youtubei/v1/player') !== -1) {
                        var ct = (res.headers && res.headers.get && res.headers.get('content-type')) || '';
                        if (ct.indexOf('json') === -1) return res;
                        var cloned = res.clone();
                        return cloned.json().then(function(data) {
                          if (!data || (!data.adPlacements && !data.playerAds && !data.adSlots && !data.adBreakHeartbeatParams)) {
                            return res;
                          }
                          stripAdsFromJson(data);
                          var cleanHeaders = new Headers(res.headers);
                          cleanHeaders.delete('content-length');
                          cleanHeaders.delete('content-encoding');
                          return new Response(JSON.stringify(data), {
                            status: res.status,
                            statusText: res.statusText,
                            headers: cleanHeaders
                          });
                        }).catch(function() { return res; });
                      }
                      return res;
                    });
                  };
                }
                var styleId = '__melox_adblock_css';
                if (!document.getElementById(styleId) && document.head) {
                  var st = document.createElement('style');
                  st.id = styleId;
                  st.textContent = '*, *::before, *::after { -webkit-tap-highlight-color: transparent !important; } yt-touch-feedback-shape, .yt-spec-touch-feedback-shape, .yt-spec-touch-feedback-shape__fill, .yt-spec-touch-feedback-shape__stroke, tp-yt-paper-ripple, paper-ripple, yt-interaction, .yt-interaction, [class*="touch-feedback"] { display: none !important; opacity: 0 !important; visibility: hidden !important; background: transparent !important; } ytm-video-with-context-renderer:active, ytm-rich-item-renderer:active, ytm-compact-video-renderer:active, ytm-media-item:active { background: transparent !important; box-shadow: none !important; } [data-testid="upgrade-button"], [data-testid="install-app-link"], [data-testid="ad-slot-container"], [data-testid="hpto-parent-container"], [data-testid="context-item-info-ad"], a[href*="spotify.com/download"], a[href="/download"], ytmusic-mealbar-promo-renderer, ytmusic-chip-cloud-renderer, ytmusic-feed-filter-chip-bar-renderer, ytmusic-av-toggle .video-button, ytmusic-av-toggle [aria-label="Video" i], ytmusic-av-toggle .av-toggle-button:nth-child(2), ytmusic-player-page .fullscreen-button, ytmusic-player .fullscreen-button, tp-yt-paper-icon-button.fullscreen-button, ytmusic-player-bar .fullscreen-button, #player .fullscreen-button, ytmusic-player-page [aria-label*="full screen" i], ytmusic-player-page [aria-label*="fullscreen" i], .ytp-ad-module, .ytp-ad-overlay-container, ytd-ad-slot-renderer, ytm-ad-slot-renderer, ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytd-in-feed-ad-layout-renderer, ytm-promoted-video-renderer, ytd-promoted-video-renderer, ytm-promoted-sparkles-web-renderer, ytd-promoted-sparkles-web-renderer, ytm-promoted-sparkles-text-search-renderer, ytm-compact-promoted-item-renderer, ytm-statement-banner-renderer, ytm-brand-video-shelf-renderer, ytm-brand-video-singleton-renderer, ytm-search-pyv-renderer, ytm-reel-shelf-renderer, ytm-reel-item-renderer, ytm-rich-grid-slim-media, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, shorts-lockup-view-model, shorts-lockup-view-model-v2, ytd-reel-shelf-renderer, ytd-rich-shelf-renderer[is-shorts], ytd-mini-guide-entry-renderer[aria-label="Shorts"], ytm-open-app-button-renderer, .open-app-button, ytm-mobile-topbar-renderer yt-button-view-model, ytm-mobile-topbar-renderer .yt-spec-button-view-model, ytm-mobile-topbar-renderer a[href*="app.goo.gl"], ytm-mobile-topbar-renderer a[href*="intent:"], ytmusic-nav-bar a[href*="app.goo.gl"], ytmusic-nav-bar a[href*="intent:"], ytmusic-nav-bar .open-app-button, [aria-label*="Open App" i], [aria-label*="Get App" i], [aria-label*="Open in app" i], ytm-upsell-dialog-renderer, ytmusic-upsell-dialog-renderer, ytm-interstitial-promo-renderer, ytm-mealbar-promo-renderer, ytm-app-promo-banner-renderer, .upsell-dialog-renderer, .yt-upsell-dialog-renderer, .ytp-speedmaster-overlay, ytm-speedmaster-edu, [class*="speedmaster"], ytmusic-nav-bar a.ytmusic-logo, ytmusic-nav-bar ytmusic-logo, ytmusic-nav-bar .left-content a[href="/"], ytm-home-logo, a#home-icon, ytm-mobile-topbar-renderer ytm-home-logo, ytm-mobile-topbar-renderer a[href="/"], ytm-topbar-logo-renderer, ytd-topbar-logo-renderer, #SIvCob, .uU7dJb, .o3j99.c93Gbe, ins.adsbygoogle, [id*="google_ads"], [id^="div-gpt-ad"], [id^="taboola-"], [id^="outbrain_widget_"], [id*="ad-banner"], [id*="ad_banner"], [class*="ad-banner"], [class*="ad_banner"], [class*="popup-ad"], [class*="popunder"], [class*="interstitial"], [class*="overlay-ad"], [class*="sticky-ad"], [class*="floating-ad"], [class*="adsbox"], [data-ad-slot], [data-ad-client], [data-ad], [data-ad-id], [data-ad-unit], [data-banner], [data-spot], [data-zone], [data-ts], [data-exo], [data-zoneid], [class*="ad-spot"], [class*="adspot"], [class*="ad_spot"], [class*="ad-container"], [class*="ad_container"], [class*="ad-wrapper"], [class*="ad_wrapper"], [class*="ad_block"], [class*="ad-block"], [data-ad-template], [data-native-ad], [data-promo], [class*="native-widget"], [class*="native_widget"], [class*="ad-widget"], [class*="ad_widget"], [class*="ad-template"], [class*="ad-box"], [class*="ad_box"], [class*="ad-card"], [class*="ad_card"], [class*="ad-list"], [class*="ad-grid"], [class*="ad-row"], [class*="ad-strip"], [class*="promo-card"], [class*="promo-box"], [class*="promo-grid"], [class*="promo-list"], [class*="promo-widget"], [class*="sponsored-content"], [class*="sponsored-box"], [class*="sponsored-widget"], [class*="sponsored-grid"], [class*="traffic-widget"], [class*="thumb-ad"], [class*="in-player-ad"], [class*="ad-badge"], [class*="ad-label"], .ima-ad-container, .vjs-ima3-ad-container, [class*="player-ad-overlay"], [class*="preroll-overlay"], [class*="overlay-banner"], [class*="xp-ad"], [class*="xp-preroll"], [class*="xplayer-ad"], [class*="spot-container"], [class*="xh-spot"], [data-spot-id], [data-role="spot"], a[href*="faphouse" i], a[href*="xhamsterlive" i], iframe[src*="ads"], iframe[src*="doubleclick"], iframe[src*="magsrv"], iframe[src*="exoclick"], iframe[src*="tsyndicate"], iframe[src*="realsrv"], iframe[src*="juicyads"], iframe[src*="trafficjunky"], iframe[id*="google_ads"], iframe[name*="google_ads"], a[href*="1xbet" i], a[href*="1xgames" i], a[href*="betway" i], a[href*="melbet" i], a[href*="parimatch" i], a[href*="stripchat" i], a[href*="chaturbate" i], a[href*="bongacams" i], a[href*="livejasmin" i], a[href*="camsoda" i], a[href*="xlovecam" i], a[href*="strpst" i], img[src*="1xbet" i], img[alt*="1xbet" i], div[style*="z-index: 2147483647"], div[style*="z-index:2147483647"] { display: none !important; } @supports selector(:has(*)) { ytd-guide-entry-renderer:has(a[title="Shorts"]), grid-shelf-view-model:has(a[href*="/shorts/"]), ytm-shelf-renderer:has(a[href*="/shorts/"]), ytm-horizontal-card-list-renderer:has(a[href*="/shorts/"]), ytm-rich-section-renderer:has(ytm-reel-shelf-renderer), ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model), ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model-v2), ytm-rich-section-renderer:has(shorts-lockup-view-model), ytm-rich-section-renderer:has(a[href*="/shorts/"]), ytm-video-with-context-renderer:has(a[href*="/shorts/"]), ytm-compact-video-renderer:has(a[href*="/shorts/"]), ytm-rich-item-renderer:has(a[href*="/shorts/"]), ytm-video-with-context-renderer:has([overlay-style="SHORTS"]), ytm-compact-video-renderer:has([overlay-style="SHORTS"]), ytm-pivot-bar-item-renderer:has(.pivot-shorts), ytm-pivot-bar-item-renderer:has([aria-label*="Shorts" i]) { display: none !important; } } ytmusic-nav-bar { background: #09090B !important; background-color: #09090B !important; height: 46px !important; min-height: 46px !important; padding-top: 0 !important; } ytm-mobile-topbar-renderer { height: 48px !important; min-height: 48px !important; padding-top: 0 !important; } html[dark] ytm-mobile-topbar-renderer { background: #09090B !important; background-color: #09090B !important; } html.melox-yt-watch ytm-mobile-topbar-renderer, html.melox-yt-watch #header-bar, html.melox-yt-watch header.mobile-topbar-header, html.melox-yt-watch ytm-header-bar { display: none !important; } html.melox-yt-watch body, html.melox-yt-watch ytm-app, html.melox-yt-watch ytm-app.sticky-player, html.melox-yt-watch #app, html.melox-yt-watch .page-container, html.melox-yt-watch ytm-watch, html.melox-yt-watch .watch-below-the-player, html.melox-yt-watch ytm-single-column-watch-next-results-renderer, html.melox-yt-watch ytm-slim-video-metadata-section-renderer { padding-top: 0px !important; } html.melox-yt-watch #player-container-id, html.melox-yt-watch .player-container.sticky-player { top: 0px !important; margin-top: 0px !important; z-index: 30 !important; } html.melox-yt-watch ytm-related-chip-cloud-renderer, html.melox-yt-watch ytm-watch ytm-feed-filter-chip-bar-renderer { position: static !important; top: auto !important; } ytmusic-app-layout > #nav-bar-background { background: #09090B !important; } ytmusic-app, ytmusic-app-layout { pointer-events: auto !important; }';
                  document.head.appendChild(st);
                }
                if (location.hostname.indexOf('hdplay4u') !== -1 && !document.getElementById('__melox_hdplay_css') && document.head) {
                  var hst = document.createElement('style');
                  hst.id = '__melox_hdplay_css';
                  hst.textContent = 'footer, .footer, #footer, [role="contentinfo"], [class*="site-footer"], [class*="footer-"] { display: none !important; height: 0 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; }';
                  document.head.appendChild(hst);
                }
                function hideYouTubeShorts() {
                  if (location.hostname.indexOf('hdplay4u') !== -1) {
                    document.querySelectorAll('footer, .footer, #footer, [role="contentinfo"], [class*="site-footer"], [class*="footer-"]').forEach(function(el) {
                      el.style.setProperty('display', 'none', 'important');
                    });
                    document.querySelectorAll('a, div, section').forEach(function(el) {
                      var txt = (el.textContent || '').trim();
                      if (txt.length < 280 && (/made with love by hdhub4u/i.test(txt) || /watch movies & series in hd/i.test(txt))) {
                        el.style.setProperty('display', 'none', 'important');
                      }
                    });
                  }
                  if (location.hostname.indexOf('google.') !== -1 && location.pathname === '/') {
                    document.querySelectorAll('#SIvCob, .uU7dJb, .o3j99.c93Gbe, [aria-label*="Trending" i]').forEach(function(el) {
                      el.style.display = 'none';
                    });
                    document.querySelectorAll('div, section').forEach(function(el) {
                      if (el.children.length <= 2 && (el.textContent || '').trim().toLowerCase() === 'trending searches') {
                        var box = el.parentElement;
                        if (box) box.style.display = 'none';
                      }
                    });
                  }
                  if (window.__meloxIsPrivate && location.hostname.indexOf('google.') !== -1) {
                    document.querySelectorAll('a, button').forEach(function(el) {
                      var t = (el.textContent || '').trim().toLowerCase();
                      var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                      if (t === 'sign in' || t === 'about this page' || t === 'about this result' ||
                          lbl === 'sign in' || lbl.indexOf('about this page') !== -1 || lbl.indexOf('about this result') !== -1) {
                        el.style.setProperty('display', 'none', 'important');
                      }
                    });
                  }
                  if (location.hostname.indexOf('youtube.com') === -1 && location.hostname.indexOf('melox.local') === -1 && location.hostname.indexOf('google.') === -1 && location.hostname.indexOf('spotify.com') === -1 && location.hostname.indexOf('brave.com') === -1) {
                    document.querySelectorAll('ins.adsbygoogle, ins, amp-ad, amp-auto-ads, a[href*="1xbet" i], a[href*="1xgames" i], a[href*="betway" i], a[href*="melbet" i], a[href*="parimatch" i], a[href*="fairplay" i], a[href*="lotus365" i], a[href*="casino" i], a[href*="teenpatti" i], a[href*="rummy" i], a[href*="aviator" i], a[href*="stripchat" i], a[href*="chaturbate" i], a[href*="bongacams" i], a[href*="livejasmin" i], a[href*="camsoda" i], a[href*="xlovecam" i], a[href*="strpst" i], a[href*="xhamsterlive" i], a[href*="faphouse" i], a[href*="magsrv" i], a[href*="exoclick" i], a[href*="tsyndicate" i], a[href*="realsrv" i], a[href*="juicyads" i], a[href*="trafficjunky" i], img[src*="1xbet" i], img[alt*="1xbet" i], iframe[src*="ads"], iframe[src*="doubleclick"], iframe[src*="pop"], iframe[src*="magsrv"], iframe[src*="exoclick"], iframe[src*="tsyndicate"], iframe[src*="realsrv"], iframe[src*="juicyads"], iframe[src*="trafficjunky"], iframe[src*="syndicat"], iframe[src*="banner"]').forEach(function(el) {
                      el.style.setProperty('display', 'none', 'important');
                      el.style.setProperty('pointer-events', 'none', 'important');
                    });
                    document.querySelectorAll('.ima-ad-container, .vjs-ima3-ad-container, [class*="player-ad-overlay"], [class*="preroll-overlay"], [class*="overlay-banner"]').forEach(function(ov) {
                      if (!ov.querySelector('video')) {
                        ov.style.setProperty('display', 'none', 'important');
                        ov.style.setProperty('pointer-events', 'none', 'important');
                      }
                    });
                    var hasVideoAdUi = false;
                    document.querySelectorAll('button, a, div, span, .jw-skip, [class*="skip-ad"], [class*="ad-skip"], [class*="vast-skip"]').forEach(function(sb) {
                      if (sb.children.length > 2) return;
                      var r = sb.getBoundingClientRect();
                      if (r.width === 0 || r.height === 0) return;
                      var stx = (sb.textContent || '').trim().toLowerCase();
                      var slbl = (sb.getAttribute('aria-label') || '').trim().toLowerCase();
                      var scls = (typeof sb.className === 'string' ? sb.className : '').toLowerCase();
                      if (stx === 'skip ad' || stx === 'skip video' || stx === 'skip' || stx === 'close ad' ||
                          slbl.indexOf('skip ad') !== -1 || slbl.indexOf('close ad') !== -1 ||
                          scls.indexOf('skip-ad') !== -1 || scls.indexOf('ad-skip') !== -1 || scls.indexOf('vast-skip') !== -1 || scls.indexOf('jw-skip') !== -1) {
                        hasVideoAdUi = true;
                        try {
                          sb.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
                          sb.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
                          sb.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
                          sb.click();
                        } catch (_) {}
                      } else if (stx.indexOf('skip in ') === 0 || stx.indexOf('skip ad in ') === 0 || (stx === 'ad' && sb.closest && sb.closest('#player, .player, [id*="player"], [class*="player"]'))) {
                        hasVideoAdUi = true;
                      }
                    });
                    function meloxHandleVideoAd(v, hasAdUi) {
                      try {
                        var vsrc = (v.currentSrc || v.src || '').toLowerCase();
                        var isAdSrc = /doubleclick|googlesyndication|exoclick|magsrv|tsyndicate|realsrv|juicyads|trafficjunky|adserver|preroll|\/vast|\/ads\/|\/spots\/|xhamsterlive|faphouse|1xbet|betway|stripchat|chaturbate|bongacams/i.test(vsrc);
                        var isShortAd = (hasAdUi && isFinite(v.duration) && v.duration > 0 && v.duration <= 95);
                        if (isAdSrc || isShortAd) {
                          v.__meloxWasAd = true;
                          v.muted = true;
                          v.style.setProperty('opacity', '0', 'important');
                          if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.1) {
                            v.currentTime = Math.max(0, v.duration - 0.05);
                          }
                          if (v.playbackRate < 8) v.playbackRate = 16;
                          if (v.paused) {
                            try { v.play(); } catch (_) {}
                          }
                          if (v.__meloxEndedSrc !== vsrc) {
                            v.__meloxEndedSrc = vsrc;
                            try { v.dispatchEvent(new Event('ended')); } catch (_) {}
                          }
                        } else if (v.__meloxWasAd) {
                          v.__meloxWasAd = false;
                          v.__meloxEndedSrc = '';
                          v.muted = false;
                          v.style.removeProperty('opacity');
                          v.style.removeProperty('visibility');
                          v.playbackRate = 1;
                          if (v.paused) {
                            try { v.play(); } catch (_) {}
                          }
                        }
                      } catch (_) {}
                    }
                    if (!window.__meloxInstantVideoAdGuard) {
                      window.__meloxInstantVideoAdGuard = true;
                      ['loadstart', 'loadedmetadata', 'play', 'playing', 'durationchange'].forEach(function(evName) {
                        document.addEventListener(evName, function(e) {
                          if (!window.__meloxShieldsEnabled) return;
                          var v = e && e.target;
                          if (!v || v.tagName !== 'VIDEO') return;
                          var hasUi = !!document.querySelector('.jw-skip, [class*="skip-ad"], [class*="ad-skip"], [class*="vast-skip"]');
                          meloxHandleVideoAd(v, hasUi);
                        }, true);
                      });
                    }
                    document.querySelectorAll('video').forEach(function(v) {
                      meloxHandleVideoAd(v, hasVideoAdUi);
                    });
                    document.querySelectorAll('span, div, label, b, strong, a').forEach(function(el) {
                      if (el.children.length > 2) return;
                      if (el.closest && el.closest('video, #player, .player, [id*="player"], [class*="player"]')) return;
                      var tx = (el.textContent || '').trim().toLowerCase();
                      if (!tx || tx.length > 52) return;
                      var isAdText = (
                        tx === 'ad' ||
                        tx === 'sponsored' ||
                        tx === 'watch more' ||
                        tx.indexOf('click to watch more') !== -1 ||
                        tx.indexOf('try for free') !== -1 ||
                        tx.indexOf('video call now') !== -1 ||
                        tx.indexOf('start from ₹') !== -1 ||
                        tx.indexOf('full nude call') !== -1 ||
                        tx.indexOf('live sex') !== -1 ||
                        tx.indexOf('nude chat') !== -1 ||
                        tx.indexOf('free cams') !== -1 ||
                        tx.indexOf('live cams') !== -1 ||
                        tx.indexOf('new year sale') !== -1 ||
                        tx.indexOf('desi bhabhi') !== -1 ||
                        tx.indexOf('full length videos you') !== -1 ||
                        (tx.indexOf('premium videos') !== -1 && (tx.indexOf('get ') === 0 || tx.indexOf('-') !== -1))
                      );
                      if (isAdText) {
                        var box = el.closest('section, aside, [class*="ad-spot"], [class*="adspot"], [class*="ad-container"], [class*="ad-wrapper"], [class*="ad-block"], [class*="native-ad"], [class*="banner-ad"], [class*="promo-banner"], [class*="promo-strip"], [class*="ad-widget"], [class*="native-widget"], [class*="ad-template"], [class*="ad-box"], [class*="ad-card"], [class*="ad-grid"], [class*="ad-row"], [class*="ad-strip"], [class*="ts-outstream"], [class*="exo-"], [class*="magsrv"]') || el.parentElement;
                        if (box && box !== document.body && box !== document.documentElement) {
                          var br = box.getBoundingClientRect();
                          if (br.height > 0 && br.height < 680 && !box.querySelector('main, header, nav, video, #player, .player')) {
                            box.style.setProperty('display', 'none', 'important');
                          }
                        }
                        if (tx === 'watch more' || tx.indexOf('click to watch more') !== -1 || tx.indexOf('try for free') !== -1 || tx.indexOf('live sex') !== -1 || tx.indexOf('nude chat') !== -1) {
                          var p = el.parentElement && el.parentElement.parentElement;
                          if (p && p !== document.body && p !== document.documentElement) {
                            var pr = p.getBoundingClientRect();
                            if (pr.height > 0 && pr.height < 220 && !p.querySelector('main, header, nav, video, #player, .player')) {
                              p.style.setProperty('display', 'none', 'important');
                            }
                          }
                        }
                        if (el.tagName === 'A' && (tx.indexOf('premium videos') !== -1 || tx.indexOf('full nude call') !== -1 || tx.indexOf('try for free') !== -1 || tx.indexOf('live sex') !== -1 || tx.indexOf('nude chat') !== -1)) {
                          el.style.setProperty('display', 'none', 'important');
                        }
                      }
                    });
                    document.querySelectorAll('div, section, aside').forEach(function(w) {
                      if (w === document.body || w === document.documentElement) return;
                      if (w.querySelector('video, #player, .player, main, header, nav')) return;
                      var links = w.querySelectorAll('a[href]');
                      if (links.length < 2 || links.length > 12) return;
                      var wr = w.getBoundingClientRect();
                      if (wr.height <= 0 || wr.height > 520) return;
                      var baseHost = (location.hostname || '').toLowerCase().replace(/^www\./, '');
                      var extAdCount = 0;
                      for (var li = 0; li < links.length; li++) {
                        var la = links[li];
                        if (la.style && la.style.display === 'none') { extAdCount++; continue; }
                        var lhref = (la.getAttribute('href') || '').toLowerCase();
                        try {
                          var lu = new URL(la.href, location.href);
                          var lh = (lu.hostname || '').toLowerCase();
                          if (lh && lh !== baseHost && lh.indexOf('.' + baseHost) === -1 && /zoneid|clickid|banner|aff|promo|offer|cam|live|chat|bet|casino|track|utm_|pop|ad/i.test(lhref)) {
                            extAdCount++;
                          }
                        } catch (_) {}
                      }
                      if (extAdCount === links.length) {
                        w.style.setProperty('display', 'none', 'important');
                      }
                    });
                    document.querySelectorAll('div, section, aside').forEach(function(box) {
                      if (box === document.body || box === document.documentElement) return;
                      if (box.children.length === 0) return;
                      if (box.querySelector('video, #player, .player, main, header, nav, input, button')) return;
                      var r = box.getBoundingClientRect();
                      if (r.height < 40 || r.height > 480) return;
                      if ((box.textContent || '').trim().length > 0) return;
                      var hasHiddenAdChild = !!box.querySelector('iframe[style*="none"], ins[style*="none"], a[style*="none"], [class*="ad-"], [class*="banner"]');
                      if (!hasHiddenAdChild) return;
                      var anyVis = false;
                      for (var ci = 0; ci < box.children.length; ci++) {
                        var cs = window.getComputedStyle(box.children[ci]);
                        if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') { anyVis = true; break; }
                      }
                      if (!anyVis) {
                        box.style.setProperty('display', 'none', 'important');
                      }
                    });
                    if (!window.__meloxThirdPartyAdTimer) {
                      window.__meloxThirdPartyAdTimer = setInterval(function() {
                        if (!window.__meloxShieldsEnabled) return;
                        try { hideYouTubeShorts(); } catch (_) {}
                      }, 700);
                    }
                    document.querySelectorAll('a[href]').forEach(function(a) {
                      var img = a.querySelector('img');
                      if (!img) return;
                      var r = img.getBoundingClientRect();
                      var src = (img.src || '').toLowerCase();
                      var alt = (img.alt || '').toLowerCase();
                      var href = (a.getAttribute('href') || '').toLowerCase();
                      if (/1xbet|1xgames|betway|melbet|parimatch|fairplay|lotus365|casino|teenpatti|rummy|aviator|crashgame|adbanner|sponsor/i.test(src + ' ' + alt + ' ' + href)) {
                        a.style.display = 'none';
                        return;
                      }
                      if (r.width >= 240 && r.height >= 35 && r.height <= 165 && (r.width / Math.max(1, r.height)) >= 2.3 && !a.closest('header, nav')) {
                        a.style.display = 'none';
                        return;
                      }
                      try {
                        var u = new URL(a.href, location.href);
                        if (u.hostname && u.hostname !== location.hostname && u.hostname.indexOf(location.hostname) === -1) {
                          if (src.indexOf('.gif') !== -1 || (r.width >= 200 && r.height >= 40 && r.height <= 300)) {
                            a.style.display = 'none';
                          }
                        }
                      } catch (_) {}
                    });
                    document.querySelectorAll('div, section, aside, a, span').forEach(function(el) {
                      var cs = window.getComputedStyle(el);
                      if (!cs || (cs.position !== 'fixed' && cs.position !== 'absolute')) return;
                      var r = el.getBoundingClientRect();
                      var zi = parseInt(cs.zIndex, 10) || 0;
                      if (cs.position === 'fixed' && zi >= 10 && r.height >= 30 && r.height <= 260 && (r.bottom >= window.innerHeight - 80 || r.top <= 80) && el.querySelector('img, iframe, ins')) {
                        el.style.display = 'none';
                        return;
                      }
                      if (zi >= 10 && r.width >= window.innerWidth * 0.65 && r.height >= window.innerHeight * 0.45) {
                        var bg = cs.backgroundColor || '';
                        var isTransparent = (cs.opacity === '0' || bg === 'transparent' || bg === 'rgba(0, 0, 0, 0)');
                        var hasText = (el.textContent || '').trim().length > 0;
                        var hasMedia = !!el.querySelector('video, img, input, button');
                        if (isTransparent && !hasText && !hasMedia) {
                          el.style.display = 'none';
                          el.style.pointerEvents = 'none';
                        }
                      }
                    });
                    document.querySelectorAll('iframe').forEach(function(fr) {
                      var src = (fr.getAttribute('src') || '').toLowerCase();
                      var cs = window.getComputedStyle(fr);
                      var zi = cs ? (parseInt(cs.zIndex, 10) || 0) : 0;
                      if (src === 'about:blank' || (zi >= 100 && !/youtube|vimeo|player|embed|stream|hubcloud|gdflix|filepress|drive/i.test(src))) {
                        fr.style.display = 'none';
                        fr.style.pointerEvents = 'none';
                      }
                    });
                  }
                  if (location.hostname.indexOf('spotify.com') !== -1) {
                    try {
                      var vp = document.querySelector('meta[name="viewport"]');
                      if (vp && (vp.getAttribute('content') || '').indexOf('user-scalable=no') === -1) {
                        vp.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no');
                      }
                      document.documentElement.style.setProperty('overflow-x', 'hidden', 'important');
                      document.documentElement.style.setProperty('max-width', '100vw', 'important');
                      if (document.body) {
                        document.body.style.setProperty('overflow-x', 'hidden', 'important');
                        document.body.style.setProperty('max-width', '100vw', 'important');
                      }
                      document.querySelectorAll('a, button, span').forEach(function(el) {
                        var t = (el.textContent || '').trim().toLowerCase();
                        var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                        var href = (el.getAttribute('href') || '').toLowerCase();
                        if (t === 'not now') {
                          try { el.click(); } catch (_) {}
                          return;
                        }
                        if (t === 'your library' || lbl.indexOf('your library') !== -1) {
                          var libBtn = el.closest('a, button') || el;
                          if (!libBtn.__meloxLibHooked) {
                            libBtn.__meloxLibHooked = true;
                            libBtn.addEventListener('click', function(ev) {
                              ev.preventDefault();
                              ev.stopPropagation();
                              ev.stopImmediatePropagation();
                              if (window.MeloxMedia && window.MeloxMedia.openSpotifyLibrary) {
                                window.MeloxMedia.openSpotifyLibrary();
                              }
                            }, true);
                          }
                          return;
                        }
                        if (t === 'open app' || lbl.indexOf('open app') !== -1 || t === 'get app' || lbl.indexOf('get app') !== -1 ||
                            t === 'premium' || href.indexOf('spotify.link') !== -1 || href.indexOf('app.adjust') !== -1 ||
                            href.indexOf('/download') !== -1 || href.indexOf('/premium') !== -1 ||
                            t === 'view account' || t === 'account' || t === 'help' || t === 'support' ||
                            t === 'privacy' || t === 'privacy center' || t === 'privacy policy' || t === 'cookies' ||
                            t === 'terms' || t === 'legal' || t === 'about' || t === 'for the record' ||
                            t === 'download' || t === 'profile' || t === 'settings') {
                          var target = el.closest('a, button') || el;
                          if (t !== 'log out' && t !== 'logout' && t !== 'log in' && t !== 'sign up') {
                            target.style.setProperty('display', 'none', 'important');
                          }
                        }
                      });
                      document.querySelectorAll('h1, h2, h3').forEach(function(h) {
                        var ht = (h.textContent || '').trim();
                        if (/^good (morning|afternoon|evening)\b/i.test(ht)) {
                          h.style.setProperty('display', 'none', 'important');
                        }
                      });
                      document.querySelectorAll('footer, [data-testid="footer"], nav[aria-label*="Footer" i]').forEach(function(ft) {
                        ft.style.setProperty('display', 'none', 'important');
                      });
                      document.querySelectorAll('div, ul').forEach(function(el) {
                        if (el.querySelector('main, h1, img, [data-testid="play-button"], [data-testid="tracklist-row"], [data-testid="now-playing-bar"]')) return;
                        if (el.querySelectorAll('a[href*="/about"], a[href*="/jobs"], a[href*="artists.spotify"], a[href*="/legal/"], a[href*="/privacy"]').length >= 2) {
                          el.style.setProperty('display', 'none', 'important');
                        }
                      });
                      document.querySelectorAll('div, section, aside').forEach(function(el) {
                        if (el.querySelector('main, h1, [data-testid="home-page"], [data-testid="track-page"], [data-testid="album-page"], [data-testid="playlist-page"], [data-testid="artist-page"], [data-testid="tracklist-row"], [data-testid="now-playing-bar"]')) return;
                        if (el.children.length > 0 && el.children.length <= 12) {
                          var txt = (el.textContent || '').trim();
                          if (txt.indexOf('Trending songs') !== -1 || txt.indexOf('Popular artists') !== -1) return;
                          if (txt.indexOf('Enjoy Your Library') !== -1 || txt.indexOf('Listen without limits') !== -1 || txt.indexOf('View all plans') !== -1) {
                            var closeBtn = el.querySelector('button[aria-label*="Close" i], button[aria-label*="Dismiss" i]');
                            if (closeBtn) { try { closeBtn.click(); } catch (_) {} }
                            el.style.setProperty('display', 'none', 'important');
                          }
                        }
                      });
                    } catch (_) {}
                  }
                  if (location.hostname.indexOf('youtube.com') === -1) return;
                  if (location.hostname === 'music.youtube.com') {
                    document.querySelectorAll('ytmusic-av-toggle button, ytmusic-av-toggle [role="tab"], ytmusic-av-toggle .av-toggle-button, ytmusic-av-toggle > div').forEach(function(el) {
                      var txt = (el.textContent || '').trim().toLowerCase();
                      var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                      if (txt === 'video' || lbl === 'video') {
                        el.style.setProperty('display', 'none', 'important');
                      }
                    });
                    document.querySelectorAll('ytmusic-nav-bar a.ytmusic-logo, ytmusic-nav-bar ytmusic-logo, ytmusic-nav-bar .left-content a[href="/"], ytmusic-nav-bar a[href*="app.goo.gl"], ytmusic-nav-bar a[href*="intent:"], ytmusic-chip-cloud-renderer, ytmusic-feed-filter-chip-bar-renderer').forEach(function(el) {
                      el.style.setProperty('display', 'none', 'important');
                    });
                    document.querySelectorAll('ytmusic-nav-bar a, ytmusic-nav-bar button, ytmusic-nav-bar yt-button-view-model, ytmusic-nav-bar button-view-model, ytmusic-nav-bar ytmusic-button-renderer, ytmusic-nav-bar span').forEach(function(el) {
                      var t = (el.textContent || '').trim().toLowerCase();
                      var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                      var href = (el.getAttribute('href') || '').toLowerCase();
                      if (t === 'open app' || lbl === 'open app' || t === 'get app' || lbl === 'get app' || t === 'open in app' || lbl === 'open in app' || href.indexOf('app.goo.gl') !== -1 || href.indexOf('intent:') === 0) {
                        var wrap = el.closest('ytmusic-button-renderer, yt-button-view-model, button-view-model, .yt-spec-button-view-model, a, button') || el;
                        wrap.style.setProperty('display', 'none', 'important');
                      }
                    });
                    document.querySelectorAll('tp-yt-paper-dialog').forEach(function(d) {
                      if (d.querySelector('ytmusic-upsell-dialog-renderer, ytmusic-mealbar-promo-renderer')) {
                        if (typeof d.close === 'function') { try { d.close(); } catch(_) {} }
                        d.style.display = 'none';
                        var bd = document.querySelector('tp-yt-iron-overlay-backdrop.opened');
                        if (bd) { bd.style.display = 'none'; bd.classList.remove('opened'); }
                      }
                    });
                    return;
                  }
                  var isWatch = location.pathname.indexOf('/watch') === 0 || location.pathname.indexOf('/shorts') === 0;
                  if (document.documentElement) {
                    if (isWatch) {
                      document.documentElement.classList.add('melox-yt-watch');
                    } else {
                      document.documentElement.classList.remove('melox-yt-watch');
                    }
                  }
                  document.querySelectorAll('ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-open-app-button-renderer, .open-app-button, ytm-ad-slot-renderer, ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytm-promoted-video-renderer, ytm-promoted-sparkles-web-renderer').forEach(function(el) {
                    el.style.setProperty('display', 'none', 'important');
                  });
                  document.querySelectorAll('ytm-ad-slot-renderer, ad-slot-renderer, ytm-badge-supported-renderer, .badge-style-type-ad, [aria-label="Sponsored" i], .ad-simple-attributed-string').forEach(function(el) {
                    var txt = (el.textContent || '').trim();
                    if (el.tagName === 'YTM-AD-SLOT-RENDERER' || el.tagName === 'AD-SLOT-RENDERER' || /^sponsored\b/i.test(txt) || /^sponsored\b/i.test(el.getAttribute('aria-label') || '')) {
                      var adCard = el.closest('ytm-rich-item-renderer, ytm-item-section-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-ad-slot-renderer, ad-slot-renderer, ytm-in-feed-ad-layout-renderer');
                      if (adCard) adCard.style.setProperty('display', 'none', 'important');
                    }
                  });
                  document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer').forEach(function(card) {
                    var spans = card.querySelectorAll('span, .yt-core-attributed-string');
                    for (var s = 0; s < spans.length; s++) {
                      var stxt = (spans[s].textContent || '').trim();
                      if (stxt === 'Sponsored' || stxt.indexOf('Sponsored ·') === 0 || stxt.indexOf('Sponsored •') === 0) {
                        card.style.setProperty('display', 'none', 'important');
                        break;
                      }
                    }
                  });
                  document.querySelectorAll('ytm-mobile-topbar-renderer a, ytm-mobile-topbar-renderer button, ytm-mobile-topbar-renderer span').forEach(function(el) {
                    var t = (el.textContent || '').trim().toLowerCase();
                    var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                    if (t === 'open app' || lbl === 'open app' || t === 'get app' || lbl === 'get app') {
                      var wrap = el.closest('ytm-open-app-button-renderer, yt-button-view-model, button-view-model, .yt-spec-button-view-model, ytm-button-renderer, a, button') || el;
                      wrap.style.setProperty('display', 'none', 'important');
                    }
                  });
                  var backdrop = document.querySelector('tp-yt-iron-overlay-backdrop.opened');
                  var visibleDlg = Array.prototype.some.call(document.querySelectorAll('tp-yt-paper-dialog, [role="dialog"], .dialog-container, ytm-upsell-dialog-renderer, ytm-interstitial-promo-renderer, ytm-mealbar-promo-renderer, ytm-app-promo-banner-renderer'), function(d) {
                    var dt = (d.textContent || '').toLowerCase();
                    if (d.querySelector('ytm-upsell-dialog-renderer, ytmusic-upsell-dialog-renderer, ytmusic-mealbar-promo-renderer, ytm-interstitial-promo-renderer, ytm-mealbar-promo-renderer') ||
                        dt.indexOf('get the best experience') !== -1 ||
                        dt.indexOf('watch in youtube app') !== -1 ||
                        dt.indexOf('seamless experience') !== -1) {
                      if (typeof d.close === 'function') { try { d.close(); } catch(_) {} }
                      d.style.setProperty('display', 'none', 'important');
                      d.style.setProperty('pointer-events', 'none', 'important');
                      var ov = d.closest('.dialog-container, .ytm-bottom-sheet-overlay, .modal-container, .overlay-container');
                      if (ov) {
                        ov.style.setProperty('display', 'none', 'important');
                        ov.style.setProperty('pointer-events', 'none', 'important');
                      }
                      return false;
                    }
                    return d.offsetParent !== null;
                  });
                  if (!visibleDlg) {
                    document.querySelectorAll('tp-yt-iron-overlay-backdrop.opened, .ytm-bottom-sheet-overlay, .dialog-backdrop').forEach(function(bd) {
                      bd.style.setProperty('display', 'none', 'important');
                      bd.classList.remove('opened');
                    });
                    if (document.body && document.body.style.overflow === 'hidden') {
                      document.body.style.overflow = '';
                    }
                    if (document.documentElement && document.documentElement.style.overflow === 'hidden') {
                      document.documentElement.style.overflow = '';
                    }
                    var appEl = document.querySelector('ytmusic-app, ytmusic-app-layout');
                    if (appEl) {
                      appEl.removeAttribute('inert');
                      appEl.removeAttribute('aria-hidden');
                    }
                  }
                  try {
                    if (location.hostname !== 'music.youtube.com') {
                    document.querySelectorAll('ytm-pivot-bar-item-renderer, ytm-chip-cloud-chip-renderer, ytm-guide-entry-renderer, ytd-guide-entry-renderer, ytd-mini-guide-entry-renderer').forEach(function(tab) {
                      var txt = (tab.textContent || '').trim().toLowerCase();
                      if (txt === 'shorts' || tab.querySelector('.pivot-shorts, [aria-label*="Shorts" i], [title="Shorts"]')) {
                        tab.style.setProperty('display', 'none', 'important');
                      }
                    });
                    document.querySelectorAll('ytm-reel-item-renderer, ytm-rich-grid-slim-media, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, shorts-lockup-view-model, shorts-lockup-view-model-v2, [overlay-style="SHORTS"], ytm-thumbnail-overlay-time-status-renderer[data-style="SHORTS"], a[href*="/shorts/"]').forEach(function(a) {
                      var card = a.closest('ytm-reel-shelf-renderer, ytm-rich-section-renderer, grid-shelf-view-model, ytm-shelf-renderer, ytm-horizontal-card-list-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-rich-item-renderer, ytm-reel-item-renderer, ytm-rich-grid-slim-media, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, shorts-lockup-view-model, shorts-lockup-view-model-v2, ytd-rich-section-renderer, ytd-reel-shelf-renderer, ytd-rich-shelf-renderer, ytd-rich-item-renderer, ytd-video-renderer');
                      if (card) card.style.setProperty('display', 'none', 'important');
                    });
                    document.querySelectorAll('ytm-reel-shelf-renderer, ytm-rich-section-renderer, grid-shelf-view-model, ytm-shelf-renderer, ytm-horizontal-card-list-renderer').forEach(function(shelf) {
                      var hdr = shelf.querySelector('h2, .reel-shelf-header, .shelf-header, span');
                      if (hdr && (hdr.textContent || '').trim().toLowerCase() === 'shorts') {
                        shelf.style.setProperty('display', 'none', 'important');
                      }
                    });
                    }
                  } catch (_) {}
                }
                hideYouTubeShorts();
                function reportTopBarState() {
                  try {
                    if (!window.MeloxMedia || !window.MeloxMedia.setTopBarVisible) return;
                    var vis = true;
                    var isLight = false;
                    var ae = document.activeElement;
                    var inputFocused = ae && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA' || ae.isContentEditable);
                    if (inputFocused) {
                      window.MeloxMedia.setTopBarVisible(false, false);
                      return;
                    }
                    if (location.hostname === 'music.youtube.com') {
                      var sbox = document.querySelector('ytmusic-search-box');
                      var sboxInput = sbox ? sbox.querySelector('input') : null;
                      var searchOpen = (sbox && (sbox.hasAttribute('opened') || sbox.hasAttribute('is-search-box-focused'))) ||
                                       (sboxInput && sboxInput.offsetParent !== null && sboxInput.getBoundingClientRect().width > 80) ||
                                       location.pathname.indexOf('/search') === 0;
                      vis = !searchOpen;
                    } else if (location.hostname.indexOf('spotify.com') !== -1) {
                      var spPath = location.pathname || '/';
                      var isSpHome = (spPath === '/' || spPath === '' || spPath === '/home');
                      var spScrolled = (window.scrollY || document.documentElement.scrollTop || (document.body ? document.body.scrollTop : 0) || 0) > 25 ||
                                       (window.__meloxSpScrollTop || 0) > 25;
                      if (!isSpHome || spScrolled) {
                        vis = false;
                      } else {
                        var spHdr = document.querySelector('header, [data-testid="topbar"]');
                        if (spHdr) {
                          var sr = spHdr.getBoundingClientRect();
                          vis = sr.height > 15 && sr.top > -15 && sr.bottom > 20;
                        } else {
                          vis = true;
                        }
                      }
                    } else if (location.hostname.indexOf('youtube.com') !== -1) {
                      vis = false;
                    }
                    window.MeloxMedia.setTopBarVisible(!!vis, !!isLight);
                  } catch (_) {}
                }
                if (!window.__meloxTopBarHooked) {
                  window.__meloxTopBarHooked = true;
                  window.addEventListener('scroll', function(e) {
                    try {
                      if (location.hostname.indexOf('spotify.com') !== -1) {
                        var tgt = e && e.target;
                        if (tgt && tgt !== document && tgt !== window && typeof tgt.scrollTop === 'number') {
                          var th = tgt.clientHeight || 0;
                          if (th > 250) {
                            window.__meloxSpScrollTop = tgt.scrollTop;
                          }
                        } else {
                          window.__meloxSpScrollTop = window.scrollY || document.documentElement.scrollTop || 0;
                        }
                      }
                    } catch (_) {}
                    reportTopBarState();
                  }, { passive: true, capture: true });
                  window.addEventListener('focusin', reportTopBarState, true);
                  window.addEventListener('focusout', function() { setTimeout(reportTopBarState, 120); }, true);
                }
                reportTopBarState();
                if (!window.__meloxMutationObs && document.documentElement && location.hostname !== 'music.youtube.com') {
                  window.__meloxMutationObs = true;
                  var obsTimer = null;
                  new MutationObserver(function() {
                    if (!window.__meloxShieldsEnabled || obsTimer) return;
                    obsTimer = setTimeout(function() {
                      obsTimer = null;
                      if ((Date.now() - (window.__meloxYtmLastScrollAt || 0)) < 300) return;
                      hideYouTubeShorts();
                      reportTopBarState();
                    }, 450);
                  }).observe(document.documentElement, { childList: true, subtree: true });
                }
                if (!window.__meloxMainIntervalsStarted) {
                  window.__meloxMainIntervalsStarted = true;
                  setInterval(function() {
                    if (!window.__meloxShieldsEnabled) return;
                    if ((Date.now() - (window.__meloxYtmLastScrollAt || 0)) < 300) return;
                    hideYouTubeShorts();
                    reportTopBarState();
                  }, location.hostname === 'music.youtube.com' ? 4000 : 2000);
                }
                if (!window.__meloxAdIntervalsStarted) {
                  window.__meloxAdIntervalsStarted = true;
                  setInterval(function() {
                  if (!window.__meloxShieldsEnabled) return;
                  var player = document.querySelector('#movie_player');
                  var v = document.querySelector('video');
                  if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
                    if (v) {
                      if (!v.muted) {
                        v.muted = true;
                        window.__meloxMutedAd = true;
                      }
                      v.style.setProperty('opacity', '0', 'important');
                      if (v.playbackRate < 8) {
                        try { v.playbackRate = 16; } catch (_) {}
                      }
                      if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.1) {
                        try { v.currentTime = Math.max(0, v.duration - 0.05); } catch (_) {}
                      }
                      if (v.paused) {
                        try { v.play(); } catch (_) {}
                      }
                      var adSrc = (v.currentSrc || v.src || '');
                      if (window.__meloxYtEndedAdSrc !== adSrc) {
                        window.__meloxYtEndedAdSrc = adSrc;
                        try { v.dispatchEvent(new Event('ended')); } catch (_) {}
                      }
                    }
                    var skip = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-skip-button-slot button, button[aria-label*="Skip Ad" i]');
                    if (skip) {
                      try { skip.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, composed: true })); } catch (_) {}
                      try { skip.click(); } catch (_) {}
                    }
                  } else if (v && window.__meloxMutedAd) {
                    v.muted = false;
                    v.style.removeProperty('opacity');
                    try { v.playbackRate = 1; } catch (_) {}
                    window.__meloxMutedAd = false;
                    window.__meloxYtEndedAdSrc = '';
                    if (v.paused && !v.ended) {
                      try { v.play(); } catch (_) {}
                    }
                  }
                  if (location.hostname.indexOf('spotify.com') !== -1) {
                    var adInfoVis = false;
                    document.querySelectorAll('[data-testid="context-item-info-ad"], [data-testid="context-item-info-ad-subtitle"], [data-testid="ad-title"], [data-testid="ad-badge"]').forEach(function(adEl) {
                      if (adInfoVis) return;
                      var ar = adEl.getBoundingClientRect();
                      var acs = window.getComputedStyle(adEl);
                      if (ar.width > 0 && ar.height > 0 && acs && acs.display !== 'none' && acs.visibility !== 'hidden') {
                        adInfoVis = true;
                      }
                    });
                    var mdAd = navigator.mediaSession && navigator.mediaSession.metadata &&
                      (/^(advertisement|sponsored|spotify ad)\b/i.test((navigator.mediaSession.metadata.title || '').trim()) ||
                       /^(advertisement|sponsored|spotify)\b/i.test((navigator.mediaSession.metadata.artist || '').trim()) &&
                       /advertisement|sponsored/i.test((navigator.mediaSession.metadata.title || '').trim()));
                    var domAd = false;
                    if (!adInfoVis && !mdAd) {
                      var npList = document.querySelectorAll('[data-testid="now-playing-bar"], [data-testid="now-playing-widget"]');
                      npList.forEach(function(np) {
                        if (domAd) return;
                        var npTxt = (np.textContent || '').trim().toLowerCase();
                        if (/^(advertisement|sponsored)\b/.test(npTxt)) domAd = true;
                      });
                    }
                    var spLinkAd = false;
                    if (!adInfoVis && !mdAd && !domAd) {
                      document.querySelectorAll('a[href*="adclick"], a[href*="/redirect/ad"], button[aria-label*="Learn more" i]').forEach(function(la) {
                        if (spLinkAd) return;
                        var lr = la.getBoundingClientRect();
                        if (lr.width > 0 && lr.height > 0 && lr.top > window.innerHeight * 0.45) spLinkAd = true;
                      });
                    }
                    var spAd = Boolean(adInfoVis || mdAd || domAd || spLinkAd || (document.title && /^(advertisement|sponsored)\b/i.test(document.title.trim())));
                    var spMediaArr = [];
                    if (window.__meloxActiveMediaEl) spMediaArr.push(window.__meloxActiveMediaEl);
                    document.querySelectorAll('audio, video').forEach(function(el) {
                      if (spMediaArr.indexOf(el) === -1) spMediaArr.push(el);
                    });
                    var spPrDesc = null;
                    try { spPrDesc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate'); } catch (_) {}
                    if (spAd) {
                      spMediaArr.forEach(function(m) {
                        if (!m.muted) { m.muted = true; window.__meloxMutedSpAd = true; }
                        try {
                          if (spPrDesc && spPrDesc.set) spPrDesc.set.call(m, 16);
                          else m.playbackRate = 16;
                        } catch (_) {}
                        try {
                          if (isFinite(m.duration) && m.duration > 0 && m.currentTime < m.duration - 0.3) {
                            m.currentTime = m.duration;
                          }
                        } catch (_) {}
                      });
                      var spSkipAd = document.querySelector('[data-testid="control-button-skip-forward"], button[aria-label="Next" i], button[aria-label*="Skip to next" i]');
                      if (spSkipAd && !spSkipAd.disabled) { try { spSkipAd.click(); } catch (_) {} }
                    } else if (window.__meloxMutedSpAd) {
                      spMediaArr.forEach(function(m) {
                        m.muted = false;
                        try {
                          if (spPrDesc && spPrDesc.set) spPrDesc.set.call(m, 1);
                          else m.playbackRate = 1;
                        } catch (_) {}
                      });
                      window.__meloxMutedSpAd = false;
                    }
                  }
                  }, 500);
                }
              }
            })();
        """.trimIndent()
        targetTab.webView.evaluateJavascript(js, null)
    }

    private fun injectMediaSessionObserver() {
        val js = """
            (function() {
              if (window.__meloxMediaHooked) return;
              window.__meloxMediaHooked = true;
              var lastSig = '';
              var lastSentPosMs = -1;
              function parseTimeMs(str) {
                if (!str) return -1;
                var m = String(str).trim().match(/^(?:(\d+):)?(\d{1,2}):(\d{2})$/);
                if (!m) return -1;
                var h = m[1] ? parseInt(m[1], 10) : 0;
                var min = parseInt(m[2], 10);
                var sec = parseInt(m[3], 10);
                return ((h * 3600) + (min * 60) + sec) * 1000;
              }
              function readDomTimes() {
                var pos = -1, dur = -1;
                var posEl = document.querySelector('[data-testid="playback-position"]');
                var durEl = document.querySelector('[data-testid="playback-duration"]');
                if (posEl) pos = parseTimeMs(posEl.textContent);
                if (durEl) dur = parseTimeMs(durEl.textContent);
                if (location.hostname === 'music.youtube.com' && (pos < 0 || dur <= 0)) {
                  var ti = document.querySelector('ytmusic-player-bar .time-info');
                  if (ti && ti.textContent) {
                    var parts = ti.textContent.split('/');
                    if (parts.length === 2) {
                      if (pos < 0) pos = parseTimeMs(parts[0]);
                      if (dur <= 0) dur = parseTimeMs(parts[1]);
                    }
                  }
                }
                if (location.hostname.indexOf('spotify.com') !== -1 && (pos < 0 || dur <= 0)) {
                  var timeRx = /^\d{1,2}:\d{2}(:\d{2})?$/;
                  var times = [];
                  document.querySelectorAll('span, div, p').forEach(function(el) {
                    if (el.children.length === 0 && el.offsetParent !== null) {
                      var t = (el.textContent || '').trim();
                      if (timeRx.test(t)) {
                        var r = el.getBoundingClientRect();
                        if (r.top > window.innerHeight * 0.5) {
                          times.push({ ms: parseTimeMs(t), x: r.left, y: r.top });
                        }
                      }
                    }
                  });
                  if (times.length >= 2) {
                    times.sort(function(a, b) { return a.x - b.x; });
                    var p = times[0].ms;
                    var d = times[times.length - 1].ms;
                    if (d > 0 && p >= 0 && p <= d) {
                      if (pos < 0) pos = p;
                      if (dur <= 0) dur = d;
                    }
                  }
                }
                if (pos < 0 || dur <= 0) {
                  var slider = document.querySelector('input[type="range"][aria-label*="progress" i], input[type="range"][aria-label*="seek" i], [data-testid="playback-progressbar"] input[type="range"]');
                  if (slider) {
                    var sMax = parseFloat(slider.max);
                    var sVal = parseFloat(slider.value);
                    if (dur <= 0 && isFinite(sMax) && sMax > 0) dur = sMax > 10000 ? Math.round(sMax) : Math.round(sMax * 1000);
                    if (pos < 0 && isFinite(sVal) && sVal >= 0) pos = sMax > 10000 ? Math.round(sVal) : Math.round(sVal * 1000);
                  }
                }
                return { pos: pos, dur: dur };
              }
              function isVis(el) {
                if (!el) return false;
                var cs = window.getComputedStyle(el);
                if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') < 0.15) return false;
                var r = el.getBoundingClientRect();
                return r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < window.innerHeight;
              }
              function isSpPlayingNow() {
                var btns = document.querySelectorAll('button[aria-label="Pause" i], [data-testid="control-button-playpause"][aria-label*="Pause" i], button[aria-label^="Pause " i]');
                for (var i = 0; i < btns.length; i++) {
                  if (isVis(btns[i])) return btns[i];
                }
                return null;
              }
              function findSpMiniBar(pauseOrPlayBtn) {
                if (pauseOrPlayBtn) {
                  var cur = pauseOrPlayBtn;
                  while (cur && cur !== document.body) {
                    var r = cur.getBoundingClientRect();
                    if (r.height >= 44 && r.height <= 120 && r.width >= window.innerWidth * 0.75 && r.top > window.innerHeight * 0.65) {
                      return cur;
                    }
                    cur = cur.parentElement;
                  }
                }
                var found = null;
                document.querySelectorAll('div, section, aside, footer').forEach(function(el) {
                  if (found || !isVis(el)) return;
                  var r = el.getBoundingClientRect();
                  if (r.height >= 48 && r.height <= 96 && r.width >= window.innerWidth * 0.78 && r.top > window.innerHeight * 0.68 && r.bottom < window.innerHeight - 25) {
                    var im = el.querySelector('img[src*="i.scdn.co/image/"]');
                    var btn = el.querySelector('button');
                    if (im && btn) {
                      found = el;
                    }
                  }
                });
                return found;
              }
              function getMeta(playingOverride) {
                var isSp = location.hostname.indexOf('spotify.com') !== -1;
                var md = (navigator.mediaSession && navigator.mediaSession.metadata) || null;
                var titleEl = document.querySelector('ytmusic-player-bar .title, h2.slim-video-information-title, ytm-slim-video-metadata-section-renderer h2');
                var imgEl = document.querySelector('ytmusic-player-bar img.image, ytmusic-player-bar .thumbnail img, ytmusic-player img#img');
                var spPauseBtn = isSp ? isSpPlayingNow() : null;
                var spCtrlBtn = spPauseBtn || (isSp ? document.querySelector('button[aria-label="Play" i], [data-testid="control-button-playpause"]') : null);
                var spMiniBar = isSp ? findSpMiniBar(spCtrlBtn) : null;
                var spCoverArt = '';
                var spCoverRect = null;
                var spCoverAlt = '';
                var spMiniTitle = '';
                var spMiniArt = '';
                if (isSp && spMiniBar) {
                  var mImg = spMiniBar.querySelector('img[src*="i.scdn.co/image/"], img');
                  if (mImg && (mImg.currentSrc || mImg.src)) spMiniArt = mImg.currentSrc || mImg.src;
                  var bestMinTop = 99999;
                  spMiniBar.querySelectorAll('a, span, p, div').forEach(function(el) {
                    if (el.children.length > 0 || !isVis(el)) return;
                    var t = (el.textContent || '').trim();
                    if (!t || t.length > 100 || /^\d{1,2}:\d{2}$/.test(t)) return;
                    if (/^(play|pause|like|heart|next|previous)$/i.test(t)) return;
                    var r = el.getBoundingClientRect();
                    if (r.width >= 20 && r.height >= 10 && r.left < window.innerWidth * 0.72) {
                      if (r.top < bestMinTop) {
                        bestMinTop = r.top;
                        spMiniTitle = t;
                      }
                    }
                  });
                }
                if (isSp) {
                  var bestScore = -999999;
                  var midX = window.innerWidth / 2;
                  document.querySelectorAll('img[src*="i.scdn.co/image/"]').forEach(function(im) {
                    var src = im.currentSrc || im.src || '';
                    if (!src || !isVis(im)) return;
                    var r = im.getBoundingClientRect();
                    if (r.width < 160 || r.height < 160) return;
                    if (r.right <= 20 || r.left >= window.innerWidth - 20) return;
                    var cx = (r.left + r.right) / 2;
                    var distFromCenter = Math.abs(cx - midX);
                    var inViewport = (r.left >= -20 && r.right <= window.innerWidth + 20) ? 5000 : 0;
                    var score = inViewport + (r.width * r.height) / 1000 - distFromCenter * 20;
                    if (score > bestScore) {
                      bestScore = score;
                      spCoverArt = src;
                      spCoverRect = r;
                      spCoverAlt = (im.getAttribute('alt') || '').trim();
                    }
                  });
                }
                var mdTitle = (md && md.title) ? String(md.title).trim() : '';
                if (/web player:\s*listen to music/i.test(mdTitle) || /^spotify$/i.test(mdTitle)) mdTitle = '';
                var mdArtist = (md && md.artist) ? String(md.artist).trim() : '';
                if (/web player|spotify/i.test(mdArtist)) mdArtist = '';
                var domTitle = '';
                var domArtist = '';
                if (isSp) {
                  if (spMiniTitle && !spCoverRect) {
                    domTitle = spMiniTitle;
                  }
                  if (!domTitle) {
                    var npLblEl = document.querySelector('[aria-label^="Now playing:" i]');
                    if (npLblEl) {
                      var npLbl = (npLblEl.getAttribute('aria-label') || '').replace(/^now playing:\s*/i, '').trim();
                      var byM = npLbl.match(/^(.+?)\s+by\s+(.+)$/i);
                      if (byM) {
                        domTitle = byM[1].trim();
                        domArtist = byM[2].trim();
                      } else if (npLbl) {
                        domTitle = npLbl;
                      }
                    }
                  }
                  if (!domTitle) {
                    var spTitleSelectors = '[data-testid="context-item-info-title"], a[data-testid="context-item-link"], [data-testid="now-playing-widget"] a[href*="/track/"], [data-testid="now-playing-bar"] a[href*="/track/"], [data-testid="now-playing-widget"] a, [data-testid="now-playing-bar"] a[href*="/album/"]';
                    document.querySelectorAll(spTitleSelectors).forEach(function(el) {
                      if (domTitle || !isVis(el)) return;
                      var txt = (el.textContent || '').trim();
                      if (txt && txt.length <= 100 && !/^\d{1,2}:\d{2}$/.test(txt) && !/^(spotify|shuffle|repeat|play|pause|next|previous|share|like|home|search|library)$/i.test(txt)) {
                        domTitle = txt;
                      }
                    });
                  }
                  if (!domTitle && spCoverRect) {
                    var bestScoreT = -99999;
                    document.querySelectorAll('h1, h2, h3, a, p, span, div').forEach(function(el) {
                      if (el.children.length > 2 || !isVis(el)) return;
                      var txt = (el.textContent || '').trim();
                      if (!txt || txt.length > 100 || /^\d{1,2}:\d{2}(:\d{2})?$/.test(txt)) return;
                      if (/^(spotify|shuffle|repeat|play|pause|next|previous|share|like|heart|add|follow|lyrics|queue|devices|connect|home|search|your library)$/i.test(txt)) return;
                      var r = el.getBoundingClientRect();
                      if (r.width < 20 || r.height < 12 || r.height > 80) return;
                      if (r.top >= spCoverRect.bottom - 10 && r.top <= window.innerHeight - 100 && r.left < window.innerWidth * 0.8) {
                        var cs = window.getComputedStyle(el);
                        var fs = parseFloat((cs && cs.fontSize) || '14') || 14;
                        var score = fs * 10 - (r.top - spCoverRect.bottom) * 0.4;
                        if (score > bestScoreT) {
                          bestScoreT = score;
                          domTitle = txt;
                        }
                      }
                    });
                  }
                  if (!domTitle && spMiniTitle) {
                    domTitle = spMiniTitle;
                  }
                  if (!domTitle && spCoverAlt && !/^(cover art|album|spotify|image)$/i.test(spCoverAlt)) {
                    domTitle = spCoverAlt;
                  }
                } else if (titleEl && titleEl.textContent) {
                  domTitle = titleEl.textContent.trim();
                }
                var docTitle = (document.title || '').trim();
                if (/web player:\s*listen to music/i.test(docTitle) || /^spotify$/i.test(docTitle)) {
                  docTitle = '';
                } else {
                  docTitle = docTitle.replace(/\s*[-•|–]\s*(YouTube Music|YouTube|Spotify).*$/i, '').replace(/^(YouTube Music|YouTube|Spotify)\s*[-•|–]\s*/i, '').trim();
                }
                var title = (isSp ? (domTitle || mdTitle || docTitle) : (mdTitle || domTitle || docTitle)) || 'Melox Player';
                var artist = (isSp ? (domArtist || mdArtist || title) : (mdArtist || title)) || title;
                var art = '';
                if (isSp && spCoverArt) {
                  art = spCoverArt;
                } else if (isSp && spMiniArt) {
                  art = spMiniArt;
                }
                if (!art && isSp) {
                  document.querySelectorAll('div, figure').forEach(function(d) {
                    if (art) return;
                    var r = d.getBoundingClientRect();
                    if (r.width < 160 || r.height < 160 || r.right <= 20 || r.left >= window.innerWidth - 20 || r.bottom <= 0 || r.top >= window.innerHeight) return;
                    var bg = window.getComputedStyle(d).backgroundImage || '';
                    var bm = bg.match(/url\(["']?(https:\/\/i\.scdn\.co\/image\/[^"')]+)["']?\)/i);
                    if (bm && bm[1]) art = bm[1];
                  });
                }
                if (!art && md && md.artwork && md.artwork.length && !isSp) {
                  var bestW = -1;
                  for (var i = 0; i < md.artwork.length; i++) {
                    var item = md.artwork[i];
                    var w = 0;
                    if (item && item.sizes) {
                      w = parseInt(String(item.sizes).split('x')[0], 10) || 0;
                    }
                    if (item && item.src && w >= bestW) {
                      bestW = w;
                      art = item.src;
                    }
                  }
                }
                if (!art && imgEl && imgEl.offsetParent !== null && (imgEl.currentSrc || imgEl.src)) {
                  art = imgEl.currentSrc || imgEl.src;
                }
                if (!art && isSp && md && md.artwork && md.artwork.length) {
                  var lastItem = md.artwork[md.artwork.length - 1];
                  if (lastItem && lastItem.src) art = lastItem.src;
                }
                if (!art && isSp) {
                  var bestArea = 0;
                  document.querySelectorAll('img[src*="i.scdn.co/image/"]').forEach(function(im) {
                    var r = im.getBoundingClientRect();
                    if (r.width >= 40 && r.height >= 40 && r.right > 0 && r.left < window.innerWidth && r.bottom > 0 && r.top < window.innerHeight) {
                      var area = r.width * r.height;
                      if (area > bestArea && (im.currentSrc || im.src)) {
                        bestArea = area;
                        art = im.currentSrc || im.src;
                      }
                    }
                  });
                }
                if (!art && location.hostname.indexOf('youtube.com') !== -1) {
                  var vid = new URLSearchParams(location.search).get('v');
                  if (vid) art = 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
                }
                if (!art) {
                  var og = document.querySelector('meta[property="og:image"]');
                  if (og && og.content) art = og.content;
                }
                if (art) {
                  art = art.replace(/=w\d+-h\d+/g, '=w544-h544').replace(/=s\d+-/g, '=s544-').replace(/\/(default|mqdefault)\.jpg/i, '/hqdefault.jpg');
                }
                var media = (window.__meloxActiveMediaEl && !window.__meloxActiveMediaEl.ended) ? window.__meloxActiveMediaEl : document.querySelector('video, audio');
                var spPlaying = Boolean(spPauseBtn);
                var isPlaying = (typeof playingOverride === 'boolean') ? playingOverride : (Boolean(media && !media.paused && !media.ended) || spPlaying);
                var durMs = (media && isFinite(media.duration) && media.duration > 0) ? Math.round(media.duration * 1000) : -1;
                var posMs = (media && isFinite(media.currentTime) && media.currentTime >= 0) ? Math.round(media.currentTime * 1000) : -1;
                if (durMs <= 0 || posMs < 0) {
                  var dt = readDomTimes();
                  if (durMs <= 0 && dt.dur > 0) durMs = dt.dur;
                  if (posMs < 0 && dt.pos >= 0) posMs = dt.pos;
                }
                return { playing: isPlaying, title: title, artist: artist, art: art, durMs: durMs, posMs: posMs };
              }
              function notify(playingOverride, force) {
                var info = getMeta(playingOverride);
                if (location.hostname.indexOf('youtube.com') !== -1 && location.hostname !== 'music.youtube.com') {
                  var isYtWatch = location.pathname.indexOf('/watch') === 0 || location.pathname.indexOf('/shorts/') === 0;
                  if (!isYtWatch && !window.__meloxMiniLock) return;
                }
                var sig = info.playing + '|' + info.title + '|' + info.artist + '|' + info.art + '|' + info.durMs;
                var posJump = (info.posMs >= 0 && lastSentPosMs >= 0) ? Math.abs(info.posMs - lastSentPosMs) > 4000 : (info.posMs >= 0 && lastSentPosMs < 0);
                if (!force && sig === lastSig && !posJump) return;
                lastSig = sig;
                if (info.posMs >= 0) lastSentPosMs = info.posMs;
                if (window.MeloxMedia && window.MeloxMedia.onMediaStateChanged) {
                  window.MeloxMedia.onMediaStateChanged(Boolean(info.playing), String(info.title), String(info.artist), String(info.art), Number(info.durMs), Number(info.posMs));
                }
              }
              window.__meloxForceNotify = function() { notify(undefined, true); };
              ['play', 'loadedmetadata', 'durationchange', 'seeked'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                  if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) {
                    window.__meloxWasPlaying = !e.target.paused;
                    if (!e.target.paused) window.__meloxUserPaused = false;
                    notify(!e.target.paused, true);
                  }
                }, true);
              });
              ['pause', 'ended'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                  if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) {
                    if (!window.__meloxInBackground) {
                      window.__meloxUserPaused = true;
                      window.__meloxWasPlaying = false;
                    }
                    notify(false, true);
                    if (evt === 'ended' && location.hostname.indexOf('spotify.com') !== -1) {
                      setTimeout(function() {
                        var pb = document.querySelector('button[aria-label="Pause" i], [data-testid="control-button-playpause"][aria-label*="Pause" i]');
                        if (!pb || pb.offsetParent === null) {
                          var nb = document.querySelector('[data-testid="control-button-skip-forward"], button[aria-label="Next" i], button[aria-label*="Skip to next" i]');
                          if (nb && !nb.disabled) nb.click();
                        }
                      }, 700);
                    }
                  }
                }, true);
              });
              setInterval(function() {
                var media = (window.__meloxActiveMediaEl && !window.__meloxActiveMediaEl.ended) ? window.__meloxActiveMediaEl : document.querySelector('video, audio');
                var msPlaying = navigator.mediaSession && navigator.mediaSession.playbackState === 'playing';
                var spPlaying = (location.hostname.indexOf('spotify.com') !== -1) && Boolean(isSpPlayingNow());
                if ((media && !media.paused && !media.ended) || msPlaying || spPlaying) {
                  notify(true, false);
                }
              }, 1000);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    @Volatile
    private var lastCacheTrimMs: Long = 0L

    private fun trimOversizedCacheAsync() {
        val now = System.currentTimeMillis()
        if (now - lastCacheTrimMs < 3L * 60L * 1000L) return
        lastCacheTrimMs = now
        Thread {
            try {
                val maxBytes = 25L * 1024L * 1024L // 25 MB cache cap for faster repeat loads
                val dataDir = File(applicationInfo.dataDir)
                val cacheDirs = listOf(
                    cacheDir,
                    File(dataDir, "app_webview/Default/Cache"),
                    File(dataDir, "app_webview/Default/Code Cache"),
                    File(dataDir, "app_webview/Default/GPUCache"),
                    File(dataDir, "app_webview/Default/Service Worker/CacheStorage")
                ).filter { it.exists() }

                fun dirSize(f: File): Long {
                    if (!f.exists()) return 0L
                    if (f.isFile) return f.length()
                    return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
                }

                val total = cacheDirs.sumOf { dirSize(it) }
                if (total > maxBytes) {
                    cacheDirs.forEach { dir ->
                        dir.listFiles()?.forEach { child ->
                            try { child.deleteRecursively() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIF
                )
            }
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlBar.windowToken, 0)
        urlBar.clearFocus()
    }

    private fun showLegalDialog() {
        val dp = resources.displayMetrics.density
        val padH = (18 * dp).toInt()
        val bgColor = Color.parseColor("#09090B")
        val cardBg = Color.parseColor("#13131A")
        val borderColor = Color.parseColor("#27272A")

        val dialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            insets
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, (14 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt())
        }
        topBar.addView(TextView(this).apply {
            text = "Terms & Disclaimer"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(this).apply {
            text = "✕"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(topBar)
        root.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#1F2028"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt())
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, (16 * dp).toInt(), padH, (28 * dp).toInt())
        }
        scroll.addView(body)
        root.addView(scroll)

        fun addLegalCard(badge: String, title: String, points: List<Pair<String, String>>) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 16 * dp
                    setColor(cardBg)
                    setStroke((1 * dp).toInt(), borderColor)
                }
                setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (14 * dp).toInt() }
            }
            card.addView(TextView(this).apply {
                text = badge
                setTextColor(Color.parseColor("#10B981"))
                textSize = 11f
                letterSpacing = 0.08f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 17f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, (4 * dp).toInt(), 0, (10 * dp).toInt())
            })
            for ((idx, item) in points.withIndex()) {
                val (heading, desc) = item
                val spannable = android.text.SpannableStringBuilder().apply {
                    append("• ")
                    val start = length
                    append(heading)
                    append(": ")
                    setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        start,
                        length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    setSpan(
                        android.text.style.ForegroundColorSpan(Color.WHITE),
                        start,
                        length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    append(desc)
                }
                card.addView(TextView(this).apply {
                    text = spannable
                    setTextColor(Color.parseColor("#A1A1AA"))
                    textSize = 13.5f
                    setLineSpacing(4f * dp, 1.0f)
                    if (idx < points.lastIndex) {
                        setPadding(0, 0, 0, (10 * dp).toInt())
                    }
                })
            }
            body.addView(card)
        }

        addLegalCard(
            "DISCLAIMER",
            "Important Notice",
            listOf(
                "No Affiliation" to "Melox Player is an independent Android app and is not affiliated with, endorsed by, or sponsored by Google LLC, YouTube, YouTube Music, or any third-party website accessed through the browser.",
                "No Content Hosting" to "Melox Player does not host, upload, store, or distribute any audio, video, or media files. It renders publicly accessible web pages via Android's system WebView.",
                "Zero Data Collection" to "Your privacy comes first. Melox Player does not collect, track, or upload personal data to any external server. History, bookmarks, and downloads stay locally on your phone."
            )
        )

        addLegalCard(
            "TERMS & CONDITIONS",
            "Usage Terms",
            listOf(
                "Responsible Use" to "By using Melox Player, you agree to comply with applicable local laws and the terms of any third-party websites you visit.",
                "Downloads & Copyright" to "Users are solely responsible for any files they download and must respect copyright and intellectual property rights.",
                "As-Is Software" to "Melox Player is provided \"as is\" without warranties of any kind. The developer (Yuvraj Singh) is not liable for damages, data loss, or third-party site changes.",
                "Voluntary Support" to "Any UPI donations made to support Melox Player are completely voluntary and non-refundable."
            )
        )

        val contactCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), borderColor)
            }
            setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        contactCard.addView(TextView(this).apply {
            text = "CONTACT & LICENSE"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 11f
            letterSpacing = 0.08f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        contactCard.addView(TextView(this).apply {
            text = "Get in Touch"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (4 * dp).toInt(), 0, (6 * dp).toInt())
        })
        contactCard.addView(TextView(this).apply {
            text = "Developer: Yuvraj Singh · MIT License\nQuestions, bug reports, or takedown requests:"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 13.5f
            setLineSpacing(4f * dp, 1.0f)
        })
        contactCard.addView(TextView(this).apply {
            text = "✉  yuvraj001@zohomail.in"
            setTextColor(Color.parseColor("#8AB4F8"))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:yuvraj001@zohomail.in")))
                } catch (_: Exception) {
                    Toast.makeText(this@BrowserActivity, "Email: yuvraj001@zohomail.in", Toast.LENGTH_LONG).show()
                }
            }
        })
        body.addView(contactCard)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(bgColor))
            statusBarColor = bgColor
            navigationBarColor = bgColor
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        dialog.show()
    }

    private fun checkForAppUpdate() {
        thread {
            try {
                val conn = (URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    useCaches = false
                }
                if (conn.responseCode != 200) return@thread
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val remoteVersion = json.optString("version", "").trim()
                val apkUrl = json.optString("apkUrl", "").trim()
                val notes = json.optString("notes", "").trim()
                val localVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.3.0"

                if (remoteVersion.isNotEmpty() && isNewerVersion(remoteVersion, localVersion) && apkUrl.isNotEmpty()) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            showThemedUpdateDialog(remoteVersion, localVersion, notes, apkUrl)
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore offline/update check failures
            }
        }
    }

    private fun showThemedUpdateDialog(
        remoteVersion: String,
        localVersion: String,
        notes: String,
        apkUrl: String
    ) {
        val dp = resources.displayMetrics.density
        val dialog = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(Color.parseColor("#13131A"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
            setPadding((22 * dp).toInt(), (24 * dp).toInt(), (22 * dp).toInt(), (20 * dp).toInt())
        }
        card.addView(android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams((54 * dp).toInt(), (54 * dp).toInt()).apply {
                bottomMargin = (12 * dp).toInt()
            }
        })
        card.addView(TextView(this).apply {
            text = "Update Available"
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "v$localVersion  →  v$remoteVersion"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999 * dp
                setColor(Color.parseColor("#1410B981"))
                setStroke((1 * dp).toInt(), Color.parseColor("#4410B981"))
            }
            setPadding((12 * dp).toInt(), (4 * dp).toInt(), (12 * dp).toInt(), (4 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * dp).toInt()
                bottomMargin = (14 * dp).toInt()
            }
        })
        card.addView(TextView(this).apply {
            text = notes.ifBlank { "New improvements, bug fixes, and a smoother Melox Player experience." }
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 13f
            gravity = Gravity.CENTER
            setLineSpacing(3f * dp, 1f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (20 * dp).toInt() }
        })
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val laterBtn = TextView(this).apply {
            text = "Later"
            setTextColor(Color.parseColor("#D4D4D8"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#1F1F26"))
                setStroke((1 * dp).toInt(), Color.parseColor("#2E2E38"))
            }
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            setOnClickListener { dialog.dismiss() }
        }
        val updateBtn = TextView(this).apply {
            text = "Update Now"
            setTextColor(Color.parseColor("#04150E"))
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(Color.parseColor("#10B981"))
            }
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (8 * dp).toInt()
            }
            setOnClickListener {
                dialog.dismiss()
                downloadAndInstallUpdate(apkUrl, remoteVersion)
            }
        }
        btnRow.addView(laterBtn)
        btnRow.addView(updateBtn)
        card.addView(btnRow)

        val wrap = FrameLayout(this).apply {
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            addView(card, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        dialog.setContentView(wrap)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private var pendingUpdateApkUrl: String? = null
    private var pendingUpdateVersion: String = ""

    private fun downloadAndInstallUpdate(apkUrl: String, remoteVersion: String = "") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingUpdateApkUrl = apkUrl
            pendingUpdateVersion = remoteVersion
            Toast.makeText(this, "Turn on \"Allow from this source\", then press Back to continue updating.", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }

        val dp = resources.displayMetrics.density
        val progressDialog = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setCancelable(false)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(Color.parseColor("#13131A"))
                setStroke((1 * dp).toInt(), Color.parseColor("#27272A"))
            }
            setPadding((22 * dp).toInt(), (24 * dp).toInt(), (22 * dp).toInt(), (22 * dp).toInt())
        }
        card.addView(android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams((46 * dp).toInt(), (46 * dp).toInt()).apply {
                bottomMargin = (10 * dp).toInt()
            }
        })
        val titleTv = TextView(this).apply {
            text = if (remoteVersion.isNotBlank()) "Updating to v$remoteVersion" else "Downloading Update"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val statusTv = TextView(this).apply {
            text = "Connecting..."
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (6 * dp).toInt()
                bottomMargin = (14 * dp).toInt()
            }
        }
        val pBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#27272A"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (8 * dp).toInt()
            )
        }
        val pctTv = TextView(this).apply {
            text = "0%"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        card.addView(titleTv)
        card.addView(statusTv)
        card.addView(pBar)
        card.addView(pctTv)
        val wrap = FrameLayout(this).apply {
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            addView(card, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        progressDialog.setContentView(wrap)
        progressDialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        progressDialog.show()

        thread {
            try {
                var currentUrl = apkUrl
                var conn: HttpURLConnection
                var redirects = 0
                while (true) {
                    conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val next = conn.getHeaderField("Location") ?: break
                        conn.disconnect()
                        currentUrl = next
                        if (++redirects > 6) break
                    } else {
                        break
                    }
                }

                if (conn.responseCode !in 200..299) {
                    throw RuntimeException("HTTP ${conn.responseCode}")
                }

                val totalBytes = conn.contentLengthLong
                val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "MELOX.apk")

                conn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8192)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                val dlKb = downloaded / 1024L
                                val totKb = totalBytes / 1024L
                                runOnUiThread {
                                    if (progressDialog.isShowing) {
                                        pBar.progress = pct
                                        pctTv.text = "$pct%"
                                        statusTv.text = "Downloading... $dlKb KB / $totKb KB"
                                    }
                                }
                            }
                        }
                    }
                }

                runOnUiThread {
                    if (progressDialog.isShowing) {
                        pBar.progress = 100
                        pctTv.text = "100%"
                        statusTv.text = "Opening installer..."
                        progressDialog.dismiss()
                    }
                    val contentUri = FileProvider.getUriForFile(
                        this,
                        "${packageName}.fileprovider",
                        apkFile
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(contentUri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(installIntent)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    Toast.makeText(
                        this,
                        "Update download failed: ${e.message ?: "Unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}
