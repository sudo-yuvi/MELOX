# MELOX Browser

A minimal, single-tab Android browser built natively in Kotlin (`com.melox.browser`) with network/tracker Shields and a media playback foreground service.

## Features

- **Single-Tab Interface:** Clean dark toolbar with Back, Forward, Reload, URL/Search bar, and loading progress bar.
- **Shields Ad & Tracker Blocking:** Blocks known ad/tracker domains in `shouldInterceptRequest`, strips tracking query parameters (`utm_*`, `fbclid`, `gclid`), and shows a live blocked-request counter with an on/off toggle.
- **Media Playback Service:** Runs a `mediaPlayback` Foreground Service with `MediaSession` lock-screen/notification controls, `PARTIAL_WAKE_LOCK`, `WifiLock`, and audio focus handling (`stopWithTask="false"`).

## Project Structure

```text
MELOX/
├── android/
│   └── app/src/main/java/com/melox/browser/
│       ├── BrowserActivity.kt
│       ├── shields/
│       │   └── ShieldsBlocker.kt
│       └── media/
│           ├── PlaybackService.kt
│           └── MediaNotification.kt
├── .github/workflows/build-apk.yml
├── plan.md
└── README.md
```
