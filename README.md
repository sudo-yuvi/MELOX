<p align="center">
  <img src="./logo.svg" alt="Melox Player Logo" width="88" height="88" />
</p>

<h1 align="center">Melox Player</h1>

<p align="center">
  Ad-free <strong>YT Music</strong>, <strong>YouTube</strong> (no Shorts + floating mini-player), <strong>Spotify</strong>, &amp; private multi-tab browsing for <strong>Android (Less than 1 MB APK)</strong>.
</p>

<p align="center">
  <a href="https://melox-gules.vercel.app/">Website</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk">Android APK (v0.4.2)</a> &bull;
  <a href="https://github.com/sudo-yuvi/MELOX/releases">Releases</a>
</p>

---

## Features

- **YT Music, YouTube, Spotify &amp; HDHUB in One App:** Clean round Home chooser ordered **YT Music &rarr; YouTube &rarr; Spotify &rarr; HDHUB** (footer-free `hdplay4u.net` with auto HD logo), plus a lower **`+ Add`** custom shortcuts row (auto HD logo + long-press **Edit / Remove** sheet) and a dedicated **`Browser`** button.
- **Home Live Pill &amp; Scroll-Wheel Sleep Timer:** ColorOS-style Melox-themed single-row Live Pill on the Home screen showing live song title &amp; artwork, **Play/Pause**, a large timer icon opening an animated **hours/minutes scroll wheel** with a bold mechanical dial click sound (`SoundPool` + haptic), and **Stop/Remove**. Tapping the pill jumps straight back to the active media source.
- **Ad-Free Streaming &amp; Brave-Style Popunder Blocker:** Built-in **Shields** block YouTube video/Sponsored feed ads &amp; Shorts, Spotify ad endpoints/audio ads, VAST/VMAP/IMA pre-rolls, popunders, redirect wrappers, click-hijack listeners, invisible overlays, and native popups, while stripping `utm_*`, `fbclid`, and `gclid` tracking parameters.
- **Spotify &amp; YT Music Upgrades:** Widevine DRM support, background &amp; screen-off playback, auto-next song advance, clean promo/footer-free UI, **Melox Local Library**, slow-network scroll-tap protection on YT Music, strict pause-state respect (never auto-plays after pausing), and smart Back navigation (collapses full-screen player to Home).
- **Background &amp; Screen-Off Playback:** Keeps music and video playing uninterrupted across YT Music, YouTube, Spotify, and browser media tabs when you minimize the app, switch apps, or lock your phone screen.
- **Unified Lock-Screen &amp; Notification Controls:** Dedicated `mediaPlayback` foreground service showing **`Melox Player`** + live song name (no URLs), live album artwork, **Previous**, **Play/Pause**, **Next**, **Seek Bar**, and **Stop** controls across YT Music, YouTube (including floating mini-player), Spotify, and browser media.
- **YouTube Floating Mini-Player &amp; Long-Press 2&times;:** Swipe down with 1 finger on the video player (closes open Mix/Playlist panels first) to drop into a 4-corner draggable snap mini-player. Hold 1 finger for **2&times; speed** with haptic feedback and two-finger zoom protection.
- **Fresh Top Search, HD Shortcuts &amp; Private Tabs:** Tapping the address bar opens a clean top search overlay. Melox Search shortcuts display circular **HD site logos** with a long-press **Edit / Remove** sheet (no corner `×` clutter, stays removed on Back). Regular tabs persist across restarts, **Private Tabs** use **Brave Search** with cookies/logins disabled and auto-wipe on exit, plus `1280px` Desktop Site mode.
- **Long-Range Pull-to-Refresh &amp; Dark Error Page:** Pull-to-refresh works across browser tabs, media home screens, and custom shortcuts with an accidental-drag-proof long pull threshold (`115dp` show / `42%` screen height trigger) and an emerald ready glow. Failed loads show a dark Melox error card with a **`Refresh`** button.
- **Full-Screen History, Downloads &amp; Bookmarks:** Dark full-screen view with search, date grouping, History delete options (**Last 1 Hour**, **Last 24 Hours**, **Delete All**), and live download stats (`%`, `MB/GB`, `KB/s`–`MB/s`).
- **Auto 25 MB Safe Cache Cap:** Automatically trims oversized temporary WebView cache for faster repeat loads while keeping your **logins, cookies, history, bookmarks, local library, and downloads 100% safe**.
- **100% Privacy-First:** Zero personal data is collected, tracked, or stored on any server; all browsing data stays locally on your device.
- **Ultra-Light Native APK (~0.82 MB / Less than 1 MB):** Built in native Kotlin using Android's system `WebView` with R8 release minification and resource shrinking.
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

### Android (`MELOX.apk` — Less than 1 MB / ~0.82 MB)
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
