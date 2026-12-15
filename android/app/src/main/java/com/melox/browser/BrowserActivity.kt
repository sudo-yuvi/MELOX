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
        fun onMediaStateChanged(isPlaying: Boolean, title: String, subtitle: String) {
            runOnUiThread {
                val intent = Intent(this@BrowserActivity, PlaybackService::class.java).apply {
                    action = PlaybackService.ACTION_UPDATE
                    putExtra(PlaybackService.EXTRA_IS_PLAYING, isPlaying)
                    putExtra(PlaybackService.EXTRA_TITLE, title)
                    putExtra(PlaybackService.EXTRA_SUBTITLE, subtitle)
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
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    urlBar.setText(url)
                }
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
                val js = when (cmd) {
                    "play" -> "document.querySelectorAll('audio,video').forEach(m => m.play().catch(()=>{}));"
                    "pause" -> "document.querySelectorAll('audio,video').forEach(m => m.pause());"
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

        val initialUrl = intent?.dataString ?: HOME_URL
        webView.loadUrl(initialUrl)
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

    private fun injectMediaSessionObserver() {
        val js = """
            (function() {
              if (window.__meloxMediaHooked) return;
              window.__meloxMediaHooked = true;
              function notify(playing) {
                var title = (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.title) || document.title || 'MELOX Browser';
                var artist = (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.artist) || location.hostname;
                if (window.MeloxMedia && window.MeloxMedia.onMediaStateChanged) {
                  window.MeloxMedia.onMediaStateChanged(Boolean(playing), String(title), String(artist));
                }
              }
              document.addEventListener('play', function(e) {
                if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) notify(true);
              }, true);
              document.addEventListener('pause', function(e) {
                if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) notify(false);
              }, true);
              document.addEventListener('ended', function(e) {
                if (e.target && (e.target.tagName === 'AUDIO' || e.target.tagName === 'VIDEO')) notify(false);
              }, true);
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
                                .setMessage("A newer version of MELOX Browser is available.")
                                .setPositiveButton("Update Now") { _, _ ->
                                    downloadAndInstallUpdate(apkUrl)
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
