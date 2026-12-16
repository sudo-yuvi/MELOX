package com.melox.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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

    private data class BrowserTab(
        val id: Int,
        val webView: WebView,
        val isPrivate: Boolean,
        var title: String = if (isPrivate) "Private Tab" else "New Tab",
        var url: String = "",
        var modeHomeUrl: String? = null
    )

    private lateinit var webContainer: FrameLayout
    private lateinit var urlBar: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var toolbar: View
    private lateinit var homeChooserContainer: View
    private lateinit var btnTabs: TextView
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenContainer: FrameLayout? = null

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1

    private val webView: WebView
        get() = tabs[activeTabIndex].webView

    private val activeTab: BrowserTab
        get() = tabs[activeTabIndex]

    companion object {
        private const val HOME_URL = "https://music.youtube.com/"
        private const val YOUTUBE_URL = "https://m.youtube.com/"
        private const val NEW_TAB_URL = "https://www.google.com/"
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
        btnTabs = findViewById(R.id.btnTabs)

        val btnBack: ImageButton = findViewById(R.id.btnBack)
        val btnRefresh: ImageButton = findViewById(R.id.btnRefresh)
        val btnNewTab: ImageButton = findViewById(R.id.btnNewTab)

        requestNotificationPermissionIfNeeded()

        val initialTab = createTab(isPrivate = false)
        tabs.add(initialTab)
        webContainer.addView(
            initialTab.webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        updateTabBadge()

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
        btnRefresh.setOnClickListener { webView.reload() }
        btnNewTab.setOnClickListener { openNewTab(isPrivate = false) }
        btnTabs.setOnClickListener { showTabsDialog() }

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
                } else if (homeChooserContainer.visibility != View.VISIBLE) {
                    val modeHome = activeTab.modeHomeUrl
                    if (modeHome != null) {
                        val cur = webView.url?.let { Uri.parse(it) }
                        val isAtHome = cur != null &&
                            (cur.path.isNullOrEmpty() || cur.path == "/") &&
                            cur.query.isNullOrEmpty()
                        if (isAtHome) {
                            showHomeChooser()
                        } else {
                            webView.clearHistory()
                            webView.loadUrl(modeHome)
                        }
                    } else if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        showHomeChooser()
                    }
                } else {
                    moveTaskToBack(true)
                }
            }
        })

        findViewById<View>(R.id.cardYtMusic).setOnClickListener {
            openDestination(HOME_URL, showToolbar = false, modeHomeUrl = HOME_URL)
        }
        findViewById<View>(R.id.cardYouTube).setOnClickListener {
            openDestination(YOUTUBE_URL, showToolbar = false, modeHomeUrl = YOUTUBE_URL)
        }
        findViewById<View>(R.id.cardNewTab).setOnClickListener {
            openNewTabStartPage(activeTab.isPrivate)
        }

        checkForAppUpdate()
        rootLayout.postDelayed({ DonationDialogHelper.maybeShow(this) }, 2500L)

        val externalUrl = intent?.dataString
        if (!externalUrl.isNullOrBlank()) {
            openDestination(externalUrl, showToolbar = true)
        } else {
            homeChooserContainer.visibility = View.VISIBLE
        }
    }

    private fun exitFullscreen() {
        val container = fullscreenContainer ?: return
        webView.evaluateJavascript(
            "document.querySelectorAll('video').forEach(function(v){ v.style.objectFit=''; v.style.transform=''; });",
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

    private fun showHomeChooser() {
        toolbar.visibility = View.GONE
        homeChooserContainer.visibility = View.VISIBLE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createTab(isPrivate: Boolean): BrowserTab {
        val tabId = nextTabId++
        val wv = WebView(this)
        val tab = BrowserTab(id = tabId, webView = wv, isPrivate = isPrivate)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !isPrivate
            databaseEnabled = !isPrivate
            cacheMode = if (isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = userAgentString.replace("; wv", "")
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(!isPrivate)
            setAcceptThirdPartyCookies(wv, !isPrivate)
        }
        wv.addJavascriptInterface(MediaBridge(), "MeloxMedia")

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (ShieldsBlocker.shouldBlock(request?.url)) {
                    return ShieldsBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val raw = request?.url?.toString() ?: return false
                if (tab.isPrivate && isLoginUrl(raw)) {
                    Toast.makeText(
                        this@BrowserActivity,
                        "Private Tab: Account login is disabled",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }
                val cleaned = ShieldsBlocker.stripTrackingParams(raw)
                if (cleaned != raw) {
                    view?.loadUrl(cleaned)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                ShieldsBlocker.resetCount()
                tab.url = url ?: ""
                if (tab == activeTab) {
                    if (!url.isNullOrBlank() && url != "https://melox.local/") {
                        urlBar.setText(url)
                    } else {
                        urlBar.setText("")
                    }
                    injectBackgroundAndAdBlockScripts()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                tab.url = url ?: ""
                if (tab == activeTab) {
                    if (!url.isNullOrBlank() && url != "https://melox.local/") {
                        urlBar.setText(url)
                    }
                    injectBackgroundAndAdBlockScripts()
                    injectMediaSessionObserver()
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (tab != activeTab) return
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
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
                var videoScale = 1.0f
                val container = object : FrameLayout(this@BrowserActivity) {
                    private val scaleDetector = ScaleGestureDetector(
                        context,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                videoScale = (videoScale * detector.scaleFactor).coerceIn(1.0f, 1.8f)
                                val fit = if (videoScale > 1.05f) "cover" else "contain"
                                val tf = if (videoScale > 1.05f) "scale($videoScale)" else ""
                                webView.evaluateJavascript(
                                    "document.querySelectorAll('video').forEach(function(v){ v.style.objectFit='$fit'; v.style.transform='$tf'; v.style.transformOrigin='center center'; });",
                                    null
                                )
                                return true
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

    private fun isLoginUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("accounts.google.") ||
            lower.contains("accounts.youtube.") ||
            lower.contains("/servicelogin") ||
            lower.contains("/signin") ||
            lower.contains("login.")
    }

    private fun updateTabBadge() {
        btnTabs.text = tabs.size.toString()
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
        activeTabIndex = index
        tabs.forEachIndexed { i, tab ->
            tab.webView.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        val tab = activeTab
        CookieManager.getInstance().apply {
            setAcceptCookie(!tab.isPrivate)
            setAcceptThirdPartyCookies(tab.webView, !tab.isPrivate)
        }
        homeChooserContainer.visibility = View.GONE
        toolbar.visibility = if (tab.modeHomeUrl == null) View.VISIBLE else View.GONE
        val u = tab.url
        urlBar.setText(if (u.isNotBlank() && u != "https://melox.local/") u else "")
        updateTabBadge()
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

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        removed.webView.stopLoading()
        webContainer.removeView(removed.webView)
        removed.webView.destroy()
        if (removed.isPrivate) {
            CookieManager.getInstance().removeSessionCookies(null)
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
            updateTabBadge()
            showHomeChooser()
        } else {
            val nextIdx = minOf(activeTabIndex, tabs.lastIndex)
            switchToTab(nextIdx)
        }
    }

    private fun showTabsDialog() {
        val dp = resources.displayMetrics.density
        val pad = (18 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.bg_donation_dialog)
        }

        val header = TextView(this).apply {
            text = "Open Tabs (${tabs.size})"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        root.addView(header)

        val listScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * dp).toInt()
            }
        }
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listScroll.addView(listLayout)
        root.addView(listScroll)

        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        tabs.forEachIndexed { idx, tab ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
                setBackgroundResource(
                    if (idx == activeTabIndex) R.drawable.bg_chooser_card else R.drawable.bg_chip_default
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * dp).toInt()
                }
                setOnClickListener {
                    switchToTab(idx)
                    dialog.dismiss()
                }
            }

            val titleCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleLabel = TextView(this).apply {
                val prefix = if (tab.isPrivate) "🕶 Private · " else ""
                text = prefix + tab.title.ifBlank { if (tab.isPrivate) "Private Tab" else "New Tab" }
                setTextColor(if (tab.isPrivate) Color.parseColor("#E9D5FF") else Color.WHITE)
                textSize = 13.5f
                maxLines = 1
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val urlLabel = TextView(this).apply {
                text = if (tab.url.isBlank() || tab.url == "https://melox.local/") {
                    if (tab.isPrivate) "No cookies · Login disabled" else "Melox Search"
                } else {
                    tab.url
                }
                setTextColor(Color.parseColor("#71717A"))
                textSize = 11f
                maxLines = 1
            }
            titleCol.addView(titleLabel)
            titleCol.addView(urlLabel)

            val closeBtn = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#A1A1AA"))
                textSize = 15f
                setPadding((12 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
                setOnClickListener {
                    dialog.dismiss()
                    closeTab(idx)
                }
            }

            row.addView(titleCol)
            row.addView(closeBtn)
            listLayout.addView(row)
        }

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * dp).toInt()
            }
        }

        val btnAddNormal = Button(this).apply {
            text = "+ New Tab"
            isAllCaps = false
            setTextColor(Color.parseColor("#09090B"))
            setBackgroundResource(R.drawable.bg_chip_selected)
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener {
                dialog.dismiss()
                openNewTab(isPrivate = false)
            }
        }

        val btnAddPrivate = Button(this).apply {
            text = "🕶 Private Tab"
            isAllCaps = false
            setTextColor(Color.parseColor("#E9D5FF"))
            setBackgroundResource(R.drawable.bg_tab_count_private)
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener {
                dialog.dismiss()
                openNewTab(isPrivate = true)
            }
        }

        val btnGoHome = Button(this).apply {
            text = "Home"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_chip_default)
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (40 * dp).toInt())
            setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
            setOnClickListener {
                dialog.dismiss()
                showHomeChooser()
            }
        }

        actionsRow.addView(btnAddNormal)
        actionsRow.addView(btnAddPrivate)
        actionsRow.addView(btnGoHome)
        root.addView(actionsRow)

        dialog.show()
    }

    private fun openDestination(url: String, showToolbar: Boolean, modeHomeUrl: String? = null) {
        if (activeTab.isPrivate && isLoginUrl(url)) {
            Toast.makeText(this, "Private Tab: Account login is disabled", Toast.LENGTH_SHORT).show()
            return
        }
        activeTab.modeHomeUrl = modeHomeUrl
        homeChooserContainer.visibility = View.GONE
        toolbar.visibility = if (showToolbar) View.VISIBLE else View.GONE
        webView.clearHistory()
        webView.loadUrl(url)
        updateTabBadge()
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
        val sub = if (isPrivate) "No cookies · No account login allowed" else ""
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
              </style>
            </head>
            <body>
              <div class="brand">$heading</div>
              ${if (sub.isNotEmpty()) "<div class=\"sub\">$sub</div>" else "<div style=\"height:12px\"></div>"}
              <form onsubmit="go(event)">
                <div class="box">
                  <input id="q" type="text" placeholder="Search Google or enter URL..." autofocus />
                  <button type="submit">Go</button>
                </div>
              </form>
              <script>
                function go(e) {
                  e.preventDefault();
                  var v = document.getElementById('q').value.trim();
                  if (!v) return;
                  if (/^https?:\/\//i.test(v)) { location.href = v; }
                  else if (v.indexOf('.') !== -1 && v.indexOf(' ') === -1) { location.href = 'https://' + v; }
                  else { location.href = 'https://www.google.com/search?q=' + encodeURIComponent(v); }
                }
              </script>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://melox.local/", html, "text/html", "utf-8", null)
        updateTabBadge()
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
                  st.textContent = 'ytmusic-mealbar-promo-renderer, .ytp-ad-module, .ytp-ad-overlay-container, ytd-ad-slot-renderer, ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-rich-section-renderer:has(ytm-reel-shelf-renderer), ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model), ytm-pivot-bar-item-renderer:has(.pivot-shorts), ytm-pivot-bar-item-renderer:has([aria-label*="Shorts" i]), ytm-open-app-button-renderer, .open-app-button, ytm-upsell-dialog-renderer, ytmusic-nav-bar a.ytmusic-logo, ytmusic-nav-bar ytmusic-logo, ytmusic-nav-bar .left-content a[href="/"], #SIvCob, .uU7dJb, .o3j99.c93Gbe { display: none !important; } ytmusic-nav-bar, ytm-mobile-topbar-renderer { background: #09090B !important; background-color: #09090B !important; height: 46px !important; min-height: 46px !important; padding-top: 0 !important; } ytmusic-app-layout > #nav-bar-background { background: #09090B !important; }';
                  document.head.appendChild(st);
                }
                function hideYouTubeShorts() {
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
                  if (location.hostname.indexOf('youtube.com') === -1) return;
                  document.querySelectorAll('ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-open-app-button-renderer, .open-app-button, ytmusic-nav-bar a.ytmusic-logo, ytmusic-nav-bar ytmusic-logo, ytmusic-nav-bar .left-content a[href="/"]').forEach(function(el) {
                    el.style.display = 'none';
                  });
                  document.querySelectorAll('ytm-mobile-topbar-renderer a, ytm-mobile-topbar-renderer button, ytm-app a, ytm-app button').forEach(function(el) {
                    var t = (el.textContent || '').trim().toLowerCase();
                    var lbl = (el.getAttribute('aria-label') || '').trim().toLowerCase();
                    if (t === 'open app' || lbl === 'open app') {
                      var wrap = el.closest('ytm-open-app-button-renderer, .yt-spec-button-view-model') || el;
                      wrap.style.display = 'none';
                    }
                  });
                  document.querySelectorAll('ytm-pivot-bar-item-renderer').forEach(function(tab) {
                    var txt = (tab.textContent || '').trim().toLowerCase();
                    if (txt === 'shorts' || tab.querySelector('.pivot-shorts, [aria-label*="Shorts" i]')) {
                      tab.style.display = 'none';
                    }
                  });
                  document.querySelectorAll('a[href*="/shorts/"]').forEach(function(a) {
                    var card = a.closest('ytm-rich-section-renderer, ytm-reel-shelf-renderer, grid-shelf-view-model, ytm-video-with-context-renderer, ytm-rich-item-renderer, ytd-rich-section-renderer, ytd-reel-shelf-renderer');
                    if (card) card.style.display = 'none';
                  });
                }
                hideYouTubeShorts();
                setInterval(function() {
                  if (!window.__meloxShieldsEnabled) return;
                  hideYouTubeShorts();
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
