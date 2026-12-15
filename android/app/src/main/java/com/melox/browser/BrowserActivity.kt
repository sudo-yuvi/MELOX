package com.melox.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.melox.browser.media.PlaybackService
import com.melox.browser.shields.ShieldsBlocker
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class BrowserActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var urlBar: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var btnShield: Button

    companion object {
        private const val HOME_URL = "https://music.youtube.com/"
        private const val UPDATE_JSON_URL =
            "https://raw.githubusercontent.com/sudo-yuvi/MELOX/main/version.json"
        private const val REQ_NOTIF = 101
    }

    inner class MediaBridge {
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
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)

        val rootLayout: View = findViewById(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        webView = findViewById(R.id.webView)
        urlBar = findViewById(R.id.urlBar)
        progressBar = findViewById(R.id.progressBar)
        btnShield = findViewById(R.id.btnShield)

        val btnBack: ImageButton = findViewById(R.id.btnBack)
        val btnForward: ImageButton = findViewById(R.id.btnForward)
        val btnRefresh: ImageButton = findViewById(R.id.btnRefresh)

        requestNotificationPermissionIfNeeded()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = userAgentString.replace("; wv", "")
        }
        webView.addJavascriptInterface(MediaBridge(), "MeloxMedia")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (ShieldsBlocker.shouldBlock(request?.url)) {
                    runOnUiThread { updateShieldButton() }
                    return ShieldsBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val raw = request?.url?.toString() ?: return false
                val cleaned = ShieldsBlocker.stripTrackingParams(raw)
                if (cleaned != raw) {
                    view?.loadUrl(cleaned)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                ShieldsBlocker.resetCount()
                updateShieldButton()
                if (!url.isNullOrBlank()) {
                    urlBar.setText(url)
                }
                injectBackgroundAndAdBlockScripts()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    urlBar.setText(url)
                }
                injectBackgroundAndAdBlockScripts()
                injectMediaSessionObserver()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }

        PlaybackService.onCommandFromNotification = { cmd ->
            runOnUiThread {
                val js = when {
                    cmd == "play" -> "(function(){ if (window.__meloxActionHandlers && window.__meloxActionHandlers.play) { window.__meloxActionHandlers.play(); } else { document.querySelectorAll('audio,video').forEach(function(m){ m.play().catch(function(){}); }); } })();"
                    cmd == "pause" -> "(function(){ if (window.__meloxActionHandlers && window.__meloxActionHandlers.pause) { window.__meloxActionHandlers.pause(); } else { document.querySelectorAll('audio,video').forEach(function(m){ m.pause(); }); } })();"
                    cmd == "next" -> "(function(){ if (window.__meloxActionHandlers && window.__meloxActionHandlers.nexttrack) { window.__meloxActionHandlers.nexttrack(); return; } var mp = document.getElementById('movie_player'); if (mp && typeof mp.nextVideo === 'function') { mp.nextVideo(); return; } var b = document.querySelector('ytmusic-player-bar .next-button button, ytmusic-player-bar .next-button, .next-button button, .next-button, [aria-label*=\"Next\" i]'); if (b) b.click(); })();"
                    cmd == "previous" -> "(function(){ if (window.__meloxActionHandlers && window.__meloxActionHandlers.previoustrack) { window.__meloxActionHandlers.previoustrack(); return; } var mp = document.getElementById('movie_player'); if (mp && typeof mp.previousVideo === 'function') { mp.previousVideo(); return; } var b = document.querySelector('ytmusic-player-bar .previous-button button, ytmusic-player-bar .previous-button, .previous-button button, .previous-button, [aria-label*=\"Previous\" i]'); if (b) b.click(); })();"
                    cmd.startsWith("seek:") -> {
                        val ms = cmd.removePrefix("seek:").toLongOrNull() ?: 0L
                        val sec = ms / 1000.0
                        "(function(){ var t = $sec; if (window.__meloxActionHandlers && window.__meloxActionHandlers.seekto) { window.__meloxActionHandlers.seekto({ seekTime: t }); } document.querySelectorAll('video,audio').forEach(function(m){ if (isFinite(m.duration)) m.currentTime = t; }); })();"
                    }
                    else -> ""
                }
                if (js.isNotEmpty()) {
                    webView.evaluateJavascript(js, null)
                }
            }
        }

        btnBack.setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        btnForward.setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        btnRefresh.setOnClickListener { webView.reload() }

        btnShield.setOnClickListener {
            ShieldsBlocker.enabled = !ShieldsBlocker.enabled
            updateShieldButton()
            webView.reload()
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
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    moveTaskToBack(true)
                }
            }
        })

        updateShieldButton()
        checkForAppUpdate()
        webView.postDelayed({ DonationDialogHelper.maybeShow(this) }, 2500L)

        val initialUrl = intent?.dataString ?: HOME_URL
        webView.loadUrl(initialUrl)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
    }

    override fun onPause() {
        super.onPause()
        // Keep WebView timers and media playback alive when minimized or screen-locked.
        webView.resumeTimers()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.dataString
        if (!url.isNullOrBlank()) {
            webView.loadUrl(url)
        }
    }

    private fun navigateToInput(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        webView.loadUrl(ShieldsBlocker.stripTrackingParams(targetUrl))
    }

    private fun updateShieldButton() {
        val count = ShieldsBlocker.getBlockedCount()
        if (ShieldsBlocker.enabled) {
            btnShield.text = "Shield $count"
            btnShield.setBackgroundColor(Color.parseColor("#10B981"))
            btnShield.setTextColor(Color.parseColor("#09090B"))
        } else {
            btnShield.text = "Off"
            btnShield.setBackgroundColor(Color.parseColor("#27272A"))
            btnShield.setTextColor(Color.parseColor("#A1A1AA"))
        }
    }

    private fun injectBackgroundAndAdBlockScripts() {
        val shieldsOn = ShieldsBlocker.enabled
        val js = """
            (function() {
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
              }

              window.__meloxShieldsEnabled = ${if (shieldsOn) "true" else "false"};
              if (window.__meloxShieldsEnabled && !window.__meloxAdBlockHooked) {
                window.__meloxAdBlockHooked = true;
                function stripAdsFromJson(obj) {
                  if (!obj || typeof obj !== 'object') return obj;
                  delete obj.adPlacements;
                  delete obj.playerAds;
                  delete obj.adSlots;
                  delete obj.adBreakHeartbeatParams;
                  return obj;
                }
                var origFetch = window.fetch;
                if (origFetch) {
                  window.fetch = function(input, init) {
                    var url = (typeof input === 'string') ? input : (input && input.url) || '';
                    return origFetch.apply(this, arguments).then(function(res) {
                      if (window.__meloxShieldsEnabled && url.indexOf('/youtubei/v1/player') !== -1) {
                        var cloned = res.clone();
                        return cloned.json().then(function(data) {
                          stripAdsFromJson(data);
                          return new Response(JSON.stringify(data), {
                            status: res.status,
                            statusText: res.statusText,
                            headers: res.headers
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
                  st.textContent = 'ytmusic-mealbar-promo-renderer, .ytp-ad-module, .ytp-ad-overlay-container, ytd-ad-slot-renderer { display: none !important; }';
                  document.head.appendChild(st);
                }
                setInterval(function() {
                  if (!window.__meloxShieldsEnabled) return;
                  var player = document.querySelector('#movie_player');
                  var v = document.querySelector('video');
                  if (player && player.classList.contains('ad-showing')) {
                    if (v) {
                      if (!v.muted) {
                        v.muted = true;
                        window.__meloxMutedAd = true;
                      }
                      if (isFinite(v.duration) && v.duration > 0) {
                        v.currentTime = v.duration;
                      }
                    }
                    var skip = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern');
                    if (skip) skip.click();
                  } else if (v && window.__meloxMutedAd) {
                    v.muted = false;
                    window.__meloxMutedAd = false;
                  }
                }, 400);
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectMediaSessionObserver() {
        val js = """
            (function() {
              if (window.__meloxMediaHooked) return;
              window.__meloxMediaHooked = true;
              var lastSig = '';
              function getMeta(playingOverride) {
                var md = (navigator.mediaSession && navigator.mediaSession.metadata) || null;
                var titleEl = document.querySelector('ytmusic-player-bar .title');
                var bylineEl = document.querySelector('ytmusic-player-bar .byline');
                var imgEl = document.querySelector('ytmusic-player-bar img.image, ytmusic-player-bar .thumbnail img, ytmusic-player img#img');
                var title = (md && md.title) || (titleEl && titleEl.textContent && titleEl.textContent.trim()) || document.title || 'Melox Player';
                var artist = (md && md.artist) || (bylineEl && bylineEl.textContent && bylineEl.textContent.trim()) || location.hostname;
                var art = '';
                if (md && md.artwork && md.artwork.length) {
                  art = md.artwork[md.artwork.length - 1].src || md.artwork[0].src || '';
                }
                if (!art && imgEl && imgEl.src) {
                  art = imgEl.src;
                }
                var media = document.querySelector('video, audio');
                var isPlaying = (typeof playingOverride === 'boolean') ? playingOverride : Boolean(media && !media.paused && !media.ended);
                var durMs = (media && isFinite(media.duration) && media.duration > 0) ? Math.round(media.duration * 1000) : -1;
                var posMs = (media && isFinite(media.currentTime) && media.currentTime >= 0) ? Math.round(media.currentTime * 1000) : -1;
                return { playing: isPlaying, title: title, artist: artist, art: art, durMs: durMs, posMs: posMs };
              }
              function notify(playingOverride, force) {
                var info = getMeta(playingOverride);
                var sig = info.playing + '|' + info.title + '|' + info.artist + '|' + info.art + '|' + info.durMs;
                if (!force && sig === lastSig) return;
                lastSig = sig;
                if (window.MeloxMedia && window.MeloxMedia.onMediaStateChanged) {
                  window.MeloxMedia.onMediaStateChanged(Boolean(info.playing), String(info.title), String(info.artist), String(info.art), Number(info.durMs), Number(info.posMs));
                }
              }
              ['play', 'loadedmetadata', 'durationchange', 'seeked'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                  if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) notify(!e.target.paused, true);
                }, true);
              });
              ['pause', 'ended'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                  if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) notify(false, true);
                }, true);
              });
              setInterval(function() {
                var media = document.querySelector('video, audio');
                if (media && !media.paused && !media.ended) {
                  notify(true, false);
                }
              }, 1500);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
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
                val localVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.3.0"

                if (remoteVersion.isNotEmpty() && isNewerVersion(remoteVersion, localVersion) && apkUrl.isNotEmpty()) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            AlertDialog.Builder(this)
                                .setTitle("Update Available (v$remoteVersion)")
                                .setMessage("A newer version of Melox Player is available.")
                                .setPositiveButton("Update Now") { _, _ ->
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
                                }
                                .setNegativeButton("Later", null)
                                .show()
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore offline/update check failures
            }
        }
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

    private fun downloadAndInstallUpdate(apkUrl: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow MELOX to install updates, then try again.", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("Downloading Update")
            .setMessage("Starting download...")
            .setCancelable(false)
            .create()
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
                                val pct = ((downloaded * 100) / totalBytes).toInt()
                                runOnUiThread {
                                    if (progressDialog.isShowing) {
                                        progressDialog.setMessage("Downloading... $pct%")
                                    }
                                }
                            }
                        }
                    }
                }

                runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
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
