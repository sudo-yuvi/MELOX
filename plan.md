# MELOX Browser — Plan (v2: minimal, single-tab)

> MELOX music player ko poora hata kar ek **minimal single-tab browser** banana: **Brave jaisa ad/tracker blocking** + **background playback** (YouTube me song chal raha ho toh app switch / screen lock pe bhi chalta rahe).

---

## 1. Scope (final)

**Rahega**
1. Ek hi tab (tab switcher nahi)
2. Address bar (URL ya search) + back / forward / refresh
3. Ad + tracker blocking (Shields jaisa ek on/off toggle)
4. Background playback (foreground service + notification controls)

**Nahi banega**
Multiple tabs, bookmarks, history, downloads manager, incognito, extensions, sync, login, new-tab page, koi bhi music player UI.

---

## 2. Repo me abhi kya hai

- React 19 + Vite + Tailwind (`src/`), Capacitor Android shell (`android/`, `com.melox.app`) jo remote Vercel URL load karta hai
- Electron desktop shell (`electron/`), Supabase schema, YouTube Data API service
- `MainActivity.onPause()` me background audio ka hack (`webView.onResume()` + `resumeTimers()`)
- CI: `.github/workflows/build-apk.yml` (APK build + GitHub Release)

---

## 3. Cleanup — music player poora hatana

| Path | Action |
|---|---|
| `src/` (saari pages, components, `PlayerContext`, `youtube.js`, `supabase.js`, `storage.js`) | ❌ Delete |
| `index.html`, `vite.config.js`, `package.json`, `package-lock.json`, `public/` (icon chhodke) | ❌ Delete |
| `capacitor.config.json`, `@capacitor/*`, Vite/React/Tailwind deps | ❌ Delete |
| `electron/` | ❌ Delete (sirf Android target hai; desktop baad me alag decide) |
| `supabase/` | ❌ Delete |
| `android/` | ♻️ Naya native Kotlin project (Capacitor hata ke) |
| `.github/workflows/build-apk.yml` | ✅ Keep, Node/`npm` steps hata do, sirf Gradle build rakho |
| Launcher icons | ✅ Keep / rebrand |
| `README.md` | ♻️ Rewrite (ab "music player" nahi, "browser") |

**Git steps**
```bash
git tag v0.2.0-music          # purana player safe rahe
git checkout -b browser-rewrite
```
Package id: `com.melox.browser` recommended (purani app se alag).

---

## 4. Engine choice

Single tab hone se kaam kaafi aasan ho jaata hai. Phase 0 me dono try karo:

| | **A. GeckoView** | **B. Android WebView** |
|---|---|---|
| Ad block | uBlock Origin extension install ho sakta hai (lists + YouTube scriptlets maintained) | Khud banana: `shouldInterceptRequest` + filter lists + JS inject |
| Background audio | `MediaSession.Delegate` se metadata/controls clean | JS bridge + visibility spoof chahiye |
| Google login | Aksar chalta hai | Aksar "browser not secure" error |
| APK size | Bada | Chhota |
| Effort | Kam (ad block), Gecko seekhna | Zyada (ad block + YouTube fixes) |

**Recommendation:** GeckoView + uBO. Agar APK size ya setup dikkat de toh WebView (B) fallback. Phase 0 me YouTube ad block + screen-off audio dono pe test karke final karo.

---

## 5. Architecture (chhoti)

```
app/src/main/java/com/melox/browser/
├── BrowserActivity.kt      # toolbar (URL bar, back/fwd/reload, shield icon) + ek engine view
├── shields/                # ad-block logic ya uBO setup, on/off toggle
└── media/
    ├── PlaybackService.kt  # foreground service (mediaPlayback)
    └── MediaNotification.kt# MediaStyle notification + MediaSession
```
UI: Jetpack Compose ya simple XML — dono chalega. Ek screen hi hai.

---

## 6. Ad blocking

**Layers**
1. Network blocking (ad/tracker domains + URL patterns)
2. Cosmetic filtering (bache hue ad boxes CSS se hide)
3. YouTube ke liye scriptlets (ads first-party stream me aate hain, sirf domain block kaafi nahi)
4. Optional: HTTPS upgrade, tracking params strip (`utm_*`, `fbclid`)

**[GeckoView]** uBO bundle/install karo, `WebExtensionController` se enable. Filter lists uBO khud update karta hai.

**[WebView]**
- MVP: hosts blocklist (HashSet) → `shouldInterceptRequest` me empty response
- V2: full Adblock-Plus syntax engine (jaise Brave ka `adblock-rust` JNI ke through)
- Cosmetic CSS: `WebViewCompat.addDocumentStartJavaScript()`

**YouTube**
- Player response se ad fields (`adPlacements`, `playerAds`, `adSlots`) prune karne wale scriptlets
- Fallback: ad skip button auto-click / mute / speed-up
- Rules **remote JSON** se update ho (GitHub raw), taaki YouTube kuch badle toh APK na banana pade

**Shields toggle:** toolbar me ek shield icon → site ke liye block on/off + "N blocked" counter.

**Test:** adblock test page pe score, 10 popular sites, YouTube pre-roll/mid-roll/banner/Shorts.

---

## 7. Background playback

1. **Foreground Service** (`foregroundServiceType="mediaPlayback"`)
   - Permissions: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` (Android 13+ runtime), `WAKE_LOCK`
   - Service tab start karo jab page me audio/video play shuru ho (app foreground me hote hue, Android 12+ restrictions ki wajah se). Playback ruke ya user dismiss kare toh stop.
2. **Notification + MediaSession**: title, artwork, play/pause. Lock-screen aur Bluetooth buttons yahin se.
   - GeckoView: `GeckoSession.MediaSession.Delegate`
   - WebView: JS inject karke `navigator.mediaSession` + `<video>` events native ko bhejo; notification se `evaluateJavascript` se pause/play
3. **[WebView only] Visibility spoof**: document-start script me `document.hidden=false`, `visibilityState='visible'`, `visibilitychange` block. Media chalte waqt `webView.onPause()` mat call karo (purana `onPause` hack isi se replace).
4. **Power**: `PARTIAL_WAKE_LOCK` + `WifiLock`, audio focus (call pe pause), headphone nikalne pe pause, aggressive OEMs (Xiaomi/Oppo/Vivo) ke liye battery-optimisation exemption prompt.

**Test matrix**
| Test | Expected |
|---|---|
| YouTube song → Home button | Chalta rahe |
| Screen lock 30+ min | Chalta rahe |
| Doosri app kholo | Chalta rahe |
| Notification play/pause | Kaam kare |
| Incoming call | Pause, baad me resume |
| Recents se swipe-away | Behaviour decide karo (stop recommended) |
| Android 12 / 13 / 14 / 15 + ek OEM phone | Pass |

---

## 8. Roadmap (~3–4 hafte)

**Phase 0 — Spike (2–3 din)**
- [ ] Naya Kotlin project, GeckoView me YouTube load
- [ ] uBO se ad test; wahi WebView me quick try
- [ ] Foreground service + screen-off audio test
- [ ] Engine final karo

**Phase 1 — Skeleton (3–4 din)**
- [ ] `browser-rewrite` branch, cleanup (Section 3)
- [ ] URL bar, back/forward/reload, progress bar, search-vs-URL detect
- [ ] CI se APK build

**Phase 2 — Ad block (1 hafta)**
- [ ] Network + cosmetic blocking
- [ ] YouTube scriptlets + remote rules
- [ ] Shields toggle + counter

**Phase 3 — Background playback (1 hafta)**
- [ ] `PlaybackService`, notification, MediaSession
- [ ] Audio focus, wake lock, OEM prompt
- [ ] Poori test matrix

**Phase 4 — Release (2–3 din)**
- [ ] Icon/branding, README, `v0.3.0` GitHub Release

---

## 9. Risk / policy

- Ad blocker apne browser me normal hai (Brave, Firefox sab karte hain).
- Par YouTube-specific ad stripping aur bina Premium background playback YouTube ke ToS ke against maana jaata hai → breakage aur Play Store rejection ka risk. Isliye **GitHub APK sideload** hi rakho.
- uBlock Origin GPL-3.0 hai; bundle karne se pehle license obligations check karo.

---

## 10. Open questions

1. Engine: GeckoView try karna theek hai, ya APK chhota rakhna priority hai (WebView)?
2. Package id `com.melox.browser` (naya) theek hai?
3. Recents se swipe karne pe music band ho ya chalta rahe?
