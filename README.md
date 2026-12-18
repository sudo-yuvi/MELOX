<p align="center">
  <img src="./logo.svg" alt="Melox Player Logo" width="88" height="88" />
</p>

<h1 align="center">Melox Player</h1>

<p align="center">
  Ad-free YouTube Music, YouTube (no Shorts + floating mini-player), &amp; private multi-tab browsing for <strong>Android (0.86 MB APK)</strong> and <strong>Windows (Setup .exe)</strong>.
</p>

<p align="center">
  <a href="https://melox-gules.vercel.app/">Website</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk">Android APK (v0.3.8)</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/Melox-Player-Setup.exe">Windows Setup (.exe)</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases">Releases</a>
</p>

---

## Features

- **Ad-Free Streaming &amp; Heavy Popunder Blocker:** Built-in **Shields** block YouTube ads/Shorts, popunders, click-hijack listeners, third-party spam TLDs/scripts, invisible overlays, and banner ads, while stripping `utm_*`, `fbclid`, and `gclid` tracking parameters.
- **Background &amp; Screen-Off Playback:** Keeps music and video playing uninterrupted when you minimize the app, switch apps, or lock your phone screen.
- **Lock-Screen &amp; Notification Controls:** Dedicated `mediaPlayback` foreground service with **Previous**, **Play/Pause**, **Next**, **Seek Bar**, and **Stop** controls plus live song title, artist, and album artwork.
- **YouTube Floating Mini-Player:** Swipe down with 1 finger on the video player or press **Back** to drop into a 4-corner draggable &amp; snap mini-player (tap to expand, Pause/Play &amp; Close controls), with a clean Watch UI.
- **Full-Screen History, Downloads &amp; Bookmarks:** Dark full-screen view with search, date grouping, History delete options (**Last 1 Hour**, **Last 24 Hours**, **Delete All**), and live download stats (`%`, `MB/GB`, `KB/s`–`MB/s`).
- **YT Music, YouTube, Desktop Mode &amp; Private Tabs:** Round Home chooser for **YT Music**, **YouTube**, and **New Tab** / **Private Tab** (cookies &amp; account logins disabled) with a live tab-count switcher and `1280px` Desktop Site mode.
- **100% Privacy-First:** Zero personal data is collected, tracked, or stored on any server; all browsing data stays locally on your device.
- **Ultra-Light Native APK (0.86 MB):** Built in native Kotlin using Android's system `WebView` with R8 release minification and resource shrinking.
- **1-Click In-App Update:** Checks [`version.json`](./version.json) on launch, downloads `MELOX.apk` directly inside the app with live progress, and opens the Android installer prompt.

---

## APK Phone View &amp; Media Controls

<table align="center">
  <tr>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-home.jpg" alt="Melox Player Home Chooser" width="160" />
    </td>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-youtube.jpg" alt="Ad-Free YouTube (No Shorts)" width="160" />
    </td>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-ytmusic.jpg" alt="Ad-Free YT Music" width="160" />
    </td>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-search.jpg" alt="Melox Search &amp; Shortcuts" width="160" />
    </td>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-tabs.jpg" alt="Multi-Tab &amp; Private Tabs" width="160" />
    </td>
  </tr>
  <tr>
    <td colspan="5" align="center" valign="middle">
      <img src="./screenshots/apk-media-controls.jpg" alt="Notification Media Controls with Song Artwork" width="360" />
    </td>
  </tr>
</table>

## Landing Page ([melox-gules.vercel.app](https://melox-gules.vercel.app/))

<p align="center">
  <img src="./screenshots/melox-landing.jpg" alt="Melox Player Landing Page" width="760" />
</p>

---

## How to Install

### Android (`MELOX.apk` — 0.86 MB)
1. Download **`MELOX.apk`** from the [Landing Page](https://melox-gules.vercel.app/) or [Latest GitHub Release](https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk).
2. Open the downloaded APK on your Android 8+ device and allow **Install unknown apps** for your browser if prompted.
3. If Google Play Protect shows an unrecognized-app prompt for the sideloaded APK, tap **Install anyway** to complete installation.

### Windows (`Melox-Player-Setup.exe` — 78.25 MB)
1. Download **`Melox-Player-Setup.exe`** from the [Landing Page](https://melox-gules.vercel.app/) or [Latest GitHub Release](https://github.com/sudo-yuvi/MELOX/releases/latest/download/Melox-Player-Setup.exe).
2. Run the setup installer (if Windows SmartScreen appears, click **More info &rarr; Run anyway**) and follow the **Next &rarr; Install** wizard.
3. Launch **Melox Player** from your Desktop or Start Menu — closing the window minimizes it to the System Tray so music keeps playing in the background.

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
├── windows/
│   ├── main.js
│   ├── preload.js
│   ├── shields.js
│   ├── home.html
│   └── package.json
├── screenshots/
│   ├── apk-home.jpg
│   ├── apk-youtube.jpg
│   ├── apk-ytmusic.jpg
│   ├── apk-search.jpg
│   ├── apk-tabs.jpg
│   ├── apk-media-controls.jpg
│   └── melox-landing.jpg
├── index.html
├── logo.svg
├── version.json
└── README.md
```
