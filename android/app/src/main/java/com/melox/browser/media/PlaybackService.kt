package com.melox.browser.media

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class PlaybackService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.melox.browser.action.UPDATE"
        const val ACTION_PLAY = "com.melox.browser.action.PLAY"
        const val ACTION_PAUSE = "com.melox.browser.action.PAUSE"
        const val ACTION_NEXT = "com.melox.browser.action.NEXT"
        const val ACTION_PREVIOUS = "com.melox.browser.action.PREVIOUS"
        const val ACTION_STOP = "com.melox.browser.action.STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_ARTWORK_URL = "extra_artwork_url"
        const val EXTRA_DURATION_MS = "extra_duration_ms"
        const val EXTRA_POSITION_MS = "extra_position_ms"

        @Volatile
        var onCommandFromNotification: ((String) -> Unit)? = null
    }

    private lateinit var mediaSession: MediaSessionCompat
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioManager: AudioManager? = null
    private var pausedByCall = false

    private val callMonitorRunnable = object : Runnable {
        override fun run() {
            val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
            val inCall = mode == AudioManager.MODE_RINGTONE ||
                mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION
            if (inCall && isPlaying) {
                pausedByCall = true
                onCommandFromNotification?.invoke("pause")
            } else if (!inCall && pausedByCall) {
                pausedByCall = false
                onCommandFromNotification?.invoke("play")
            }
            if (isPlaying || pausedByCall) {
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private var currentTitle = "Melox Player"
    private var currentSubtitle = "Playing media"
    private var lastSongName = ""
    private var isPlaying = false
    private var currentArtworkUrl = ""
    private var currentArtwork: Bitmap? = null
    private var currentDurationMs = -1L
    private var currentPositionMs = PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        mediaSession = MediaSessionCompat(this, "MeloxPlayerMedia").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    isPlaying = true
                    updateSessionAndNotification()
                    onCommandFromNotification?.invoke("play")
                }

                override fun onPause() {
                    isPlaying = false
                    updateSessionAndNotification()
                    onCommandFromNotification?.invoke("pause")
                }

                override fun onSkipToNext() {
                    onCommandFromNotification?.invoke("next")
                }

                override fun onSkipToPrevious() {
                    onCommandFromNotification?.invoke("previous")
                }

                override fun onSeekTo(pos: Long) {
                    currentPositionMs = pos.coerceAtLeast(0L)
                    updateSessionAndNotification()
                    onCommandFromNotification?.invoke("seek:$currentPositionMs")
                }

                override fun onStop() {
                    stopPlaybackService()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val rawTitle = intent.getStringExtra(EXTRA_TITLE)?.trim().orEmpty()
                val cleanSong = rawTitle
                    .replace(Regex("""\s*[-•|–]\s*(YouTube Music|YouTube|Spotify).*$""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""^(YouTube Music|YouTube|Spotify)\s*[-•|–]\s*""", RegexOption.IGNORE_CASE), "")
                    .trim()
                val isUrlLike = cleanSong.contains(".com", ignoreCase = true) ||
                    cleanSong.contains(".org", ignoreCase = true) ||
                    cleanSong.contains(".net", ignoreCase = true) ||
                    cleanSong.contains("http", ignoreCase = true) ||
                    cleanSong.contains("www.", ignoreCase = true)
                val newSong = if (cleanSong.isNotBlank() && !isUrlLike) cleanSong else lastSongName.ifBlank { "Melox Player" }
                val titleChanged = newSong != lastSongName
                lastSongName = newSong
                currentTitle = "Melox Player"
                currentSubtitle = newSong
                isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val dur = intent.getLongExtra(EXTRA_DURATION_MS, -1L)
                if (dur > 0L) {
                    currentDurationMs = dur
                } else if (titleChanged) {
                    currentDurationMs = -1L
                }
                val pos = intent.getLongExtra(EXTRA_POSITION_MS, -1L)
                currentPositionMs = if (pos >= 0L) pos else if (titleChanged) 0L else currentPositionMs

                val newArtUrl = intent.getStringExtra(EXTRA_ARTWORK_URL)?.trim() ?: ""
                if (newArtUrl.isNotEmpty() && newArtUrl != currentArtworkUrl) {
                    currentArtworkUrl = newArtUrl
                    currentArtwork = null
                    fetchArtworkAsync(newArtUrl)
                } else if (newArtUrl.isEmpty() && titleChanged) {
                    currentArtworkUrl = ""
                    currentArtwork = null
                }
                updateSessionAndNotification()
            }
            ACTION_PLAY -> {
                isPlaying = true
                updateSessionAndNotification()
                onCommandFromNotification?.invoke("play")
            }
            ACTION_PAUSE -> {
                isPlaying = false
                updateSessionAndNotification()
                onCommandFromNotification?.invoke("pause")
            }
            ACTION_NEXT -> onCommandFromNotification?.invoke("next")
            ACTION_PREVIOUS -> onCommandFromNotification?.invoke("previous")
            ACTION_STOP -> stopPlaybackService()
        }
        return START_NOT_STICKY
    }

    private fun fetchArtworkAsync(urlStr: String) {
        thread {
            try {
                val rawBmp: Bitmap? = if (urlStr.startsWith("data:image", ignoreCase = true)) {
                    val commaIdx = urlStr.indexOf(',')
                    if (commaIdx > 0) {
                        val bytes = android.util.Base64.decode(urlStr.substring(commaIdx + 1), android.util.Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null
                } else {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                        instanceFollowRedirects = true
                        setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                        )
                        setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/*;q=0.8")
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { BitmapFactory.decodeStream(it) }
                        } else null
                    } finally {
                        conn.disconnect()
                    }
                }
                if (rawBmp != null && urlStr == currentArtworkUrl) {
                    val maxDim = 512
                    val bmp = if (rawBmp.width > maxDim || rawBmp.height > maxDim) {
                        val scale = maxDim.toFloat() / maxOf(rawBmp.width, rawBmp.height).toFloat()
                        val w = (rawBmp.width * scale).toInt().coerceAtLeast(1)
                        val h = (rawBmp.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(rawBmp, w, h, true).also {
                            if (it != rawBmp) rawBmp.recycle()
                        }
                    } else rawBmp
                    mainHandler.post {
                        if (urlStr == currentArtworkUrl) {
                            currentArtwork = bmp
                            updateSessionAndNotification()
                        }
                    }
                } else if (urlStr == currentArtworkUrl) {
                    // Allow retry on the next media state update
                    currentArtworkUrl = ""
                }
            } catch (_: Exception) {
                if (urlStr == currentArtworkUrl) {
                    currentArtworkUrl = ""
                }
            }
        }
    }

    private fun updateSessionAndNotification() {
        if (isPlaying) {
            pausedByCall = false
            acquireLocks()
            mainHandler.removeCallbacks(callMonitorRunnable)
            mainHandler.postDelayed(callMonitorRunnable, 1000L)
        } else {
            releaseLocks()
            if (!pausedByCall) {
                mainHandler.removeCallbacks(callMonitorRunnable)
            }
        }

        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_STOP
                )
                .setState(state, currentPositionMs, if (isPlaying) 1f else 0f)
                .build()
        )

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentSubtitle)
        if (currentDurationMs > 0L) {
            metaBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, currentDurationMs)
        }
        metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, currentArtwork)
        metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, currentArtwork)
        mediaSession.setMetadata(metaBuilder.build())

        val notification = MediaNotification.build(
            this,
            mediaSession,
            currentTitle,
            currentSubtitle,
            isPlaying,
            currentArtwork
        )
        startForeground(MediaNotification.NOTIFICATION_ID, notification)
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MELOX:PlaybackWakeLock").apply {
                setReferenceCounted(false)
            }
        }
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(60 * 60 * 1000L)
        }

        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MELOX:WifiLock").apply {
                setReferenceCounted(false)
            }
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
        }
    }

    private fun releaseLocks() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        if (wifiLock?.isHeld == true) wifiLock?.release()
    }

    private fun stopPlaybackService() {
        pausedByCall = false
        mainHandler.removeCallbacks(callMonitorRunnable)
        onCommandFromNotification?.invoke("pause")
        releaseLocks()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopPlaybackService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        pausedByCall = false
        mainHandler.removeCallbacks(callMonitorRunnable)
        releaseLocks()
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
