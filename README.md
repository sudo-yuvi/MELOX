<p align="center">
  <img src="./logo.svg" alt="Melox Player Logo" width="88" height="88" />
</p>

<h1 align="center">Melox Player</h1>

<p align="center">
  Ad-free YouTube Music, YouTube (no Shorts), &amp; private multi-tab browsing in a lightweight <strong>0.83 MB</strong> native Kotlin APK.
</p>

<p align="center">
  <a href="https://melox-gules.vercel.app/">Website</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk">Download APK (v0.3.6)</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases">Releases</a>
</p>

---

## Features

- **Ad-Free Music Streaming:** Built-in **Shields** block YouTube ad endpoints, ad-break requests, and tracking domains, while stripping `utm_*`, `fbclid`, and `gclid` parameters.
- **Background & Screen-Off Playback:** Keeps music playing uninterrupted when you minimize the app, switch apps, or lock your phone screen.
- **Lock-Screen & Notification Controls:** Dedicated `mediaPlayback` foreground service with **Previous**, **Play/Pause**, **Next**, and **Stop** controls plus live song title, artist, and album artwork.
- **YT Music, YouTube & Private Tabs:** Round Home chooser for **YT Music**, **YouTube** (with Shorts &amp; Open App hidden, edge-to-edge fullscreen &amp; video-only pinch zoom), and **New Tab** / **Private Tab** (cookies &amp; account logins disabled) with a live tab-count switcher.
- **Ultra-Light Native APK (0.83 MB):** Built in native Kotlin using Android's system `WebView` with R8 release minification and resource shrinking.
- **In-App Update Alerts:** Checks [`version.json`](./version.json) on launch and prompts when a newer release is available.

---

## APK Phone View &amp; Media Controls

<table align="center">
  <tr>
    <td rowspan="2" align="center" valign="middle">
      <img src="./screenshots/apk-player-view.jpg" alt="Melox Player APK View" width="240" />
    </td>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-artists-banner.jpg" alt="Melox Player Personalized Music Experience" width="320" />
    </td>
  </tr>
  <tr>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-media-controls.jpg" alt="Notification Media Controls with Song Artwork" width="320" />
    </td>
  </tr>
</table>

## Landing Page ([melox-gules.vercel.app](https://melox-gules.vercel.app/))

<p align="center">
  <img src="./screenshots/melox-landing.jpg" alt="Melox Player Landing Page" width="760" />
</p>

---

## How to Install

1. Download **`MELOX.apk`** from the [Landing Page](https://melox-gules.vercel.app/) or [Latest GitHub Release](https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk).
2. Open the downloaded APK on your Android 8+ device and allow **Install unknown apps** for your browser if prompted.
3. If Google Play Protect shows an unrecognized-app prompt for the sideloaded APK, tap **Install anyway** to complete installation.

---

## Project Structure

```text
MELOX/
├── android/
│   └── app/src/main/
│       ├── java/com/melox/browser/
│       │   ├── BrowserActivity.kt
│       │   ├── shields/
│       │   │   └── ShieldsBlocker.kt
│       │   └── media/
│       │       ├── PlaybackService.kt
│       │       └── MediaNotification.kt
│       └── res/
├── screenshots/
│   ├── apk-artists-banner.jpg
│   ├── apk-player-view.jpg
│   ├── apk-media-controls.jpg
│   └── melox-landing.jpg
├── index.html
├── logo.svg
├── version.json
└── README.md
```
