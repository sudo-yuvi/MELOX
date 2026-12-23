<p align="center">
  <img src="./logo.svg" alt="Melox Player Logo" width="88" height="88" />
</p>

<h1 align="center">Melox Player</h1>

<p align="center">
  Ad-free <strong>YT Music</strong>, <strong>YouTube</strong> (no Shorts + floating mini-player), <strong>Spotify</strong>, &amp; private multi-tab browsing for <strong>Android (Less than 1 MB APK)</strong>.
</p>

<p align="center">
  <a href="https://melox-gules.vercel.app/">Website</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk">Android APK (v0.4.1)</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases">Releases</a>
</p>

---

## Features

- **YT Music, YouTube &amp; Spotify in One App:** Clean round Home chooser ordered **YT Music &rarr; YouTube &rarr; Spotify &rarr; New Tab** with zero startup loading flash.
- **Ad-Free Streaming &amp; Heavy Popunder Blocker:** Built-in **Shields** block YouTube video/Sponsored feed ads &amp; Shorts, Spotify ad endpoints/audio ads, popunders, click-hijack listeners, third-party spam TLDs/scripts, invisible overlays, and banner ads, while stripping `utm_*`, `fbclid`, and `gclid` tracking parameters.
- **Spotify Experience Upgrades:** Widevine DRM support, background &amp; screen-off playback, auto-next song advance, clean promo/footer-free UI, and **Melox Local Library** stored right on your device.
- **Background &amp; Screen-Off Playback:** Keeps music and video playing uninterrupted when you minimize the app, switch apps, or lock your phone screen.
- **Unified Lock-Screen &amp; Notification Controls:** Dedicated `mediaPlayback` foreground service showing **`Melox Player`** + live song name (no URLs), live album artwork, **Previous**, **Play/Pause**, **Next**, **Seek Bar**, and **Stop** controls across YT Music, YouTube (including floating mini-player), and Spotify.
- **Built-in Sleep Timer:** Set a timer on **YT Music** and **Spotify** to automatically stop playback when time runs out.
- **YouTube Floating Mini-Player &amp; Long-Press 2&times;:** Swipe down with 1 finger on the video player (closes open Mix/Playlist panels first) to drop into a 4-corner draggable snap mini-player. Hold 1 finger for **2&times; speed** with haptic feedback and two-finger zoom protection.
- **Fresh Top Search &amp; Persistent Tabs:** Tapping the address bar or search box opens a clean top search overlay with quick/recent shortcuts. Regular open browser tabs stay saved across app restarts until you close them, plus **Private Tabs** (cookies &amp; account logins disabled) and `1280px` Desktop Site mode.
- **Full-Screen History, Downloads &amp; Bookmarks:** Dark full-screen view with search, date grouping, History delete options (**Last 1 Hour**, **Last 24 Hours**, **Delete All**), and live download stats (`%`, `MB/GB`, `KB/s`–`MB/s`).
- **Auto 15 MB Safe Cache Cap:** Automatically trims oversized temporary WebView cache while keeping your **logins, cookies, history, bookmarks, local library, and downloads 100% safe**.
- **100% Privacy-First:** Zero personal data is collected, tracked, or stored on any server; all browsing data stays locally on your device.
- **Ultra-Light Native APK (~0.80 MB / Less than 1 MB):** Built in native Kotlin using Android's system `WebView` with R8 release minification and resource shrinking.
- **Themed 1-Click In-App Update:** Checks [`version.json`](./version.json) on launch, shows a Melox dark-themed update card with release notes and live download progress (`%`, `KB / Total KB`), and launches the Android installer directly.

---

## APK Phone View &amp; Media Controls

<table align="center">
  <tr>
    <td align="center" valign="middle">
      <img src="./screenshots/apk-home.png" alt="Melox Player Home Chooser (YT Music, YouTube, Spotify, New Tab)" width="160" />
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

### Android (`MELOX.apk` — Less than 1 MB / ~0.80 MB)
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
│   ├── apk-home.png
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
