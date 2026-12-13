# MELOX

A modern Windows desktop music-discovery and playback application built with **Electron**, **React**, **Vite**, and **Tailwind CSS**, powered by official YouTube search and playback.

## Features

- **Home & Discovery:** Quick access to recently played tracks, favourites, playlists, and recommended tracks.
- **Live YouTube Search:** Search songs, artists, and videos via the YouTube Data API v3 (`src/services/youtube.js`), with a sample catalog fallback when no API key is configured.
- **Official YouTube Player:** Embedded YouTube IFrame Player (`src/components/YouTubePlayer.jsx`) synced with play/pause, next/previous queue controls, volume/mute, and auto-advance.
- **Playlists, Favourites & History:** Create, rename, and delete playlists, like tracks, and browse your recently played history (persisted locally).
- **Optional Brave Browser Handoff:** Auto-detects Brave on Windows (`electron/main.js`) and provides an **Open in Brave** action (plus an optional auto-handoff toggle in Settings) to open tracks directly in Brave.

> **Policy & Playback Note:** MELOX uses the official YouTube embedded player and supported YouTube APIs. It does not download audio or bypass YouTube ads or platform restrictions. Brave Shields only operates inside the Brave browser itself—not inside Electron's embedded player—and ad-free playback is not guaranteed.

## Tech Stack

- **Desktop Shell:** Electron (`contextIsolation: true`, `nodeIntegration: false`, `sandbox: true`)
- **Frontend:** React 19, Vite, Tailwind CSS v4, Lucide React
- **Music Discovery & Playback:** YouTube Data API v3 & Official YouTube IFrame Player API

## Getting Started

### 1. Install Dependencies

```bash
npm install
```

### 2. Configure YouTube API Key (for Live Search)

Copy `.env.example` to `.env` and add your YouTube Data API v3 key:

```env
VITE_YOUTUBE_API_KEY=your_youtube_data_api_key_here
```

### 3. Run the App

- **Development mode (Vite hot reload + Electron):**
  ```bash
  npm run dev
  ```
- **Production build + Electron launch:**
  ```bash
  npm start
  ```
- **Build web bundle only:**
  ```bash
  npm run build
  ```

## Project Structure

```text
MELOX/
├── electron/
│   ├── main.js          # Electron main process & Brave IPC handlers
│   └── preload.js       # Scoped contextBridge API (window.melox)
├── src/
│   ├── components/      # Sidebar, Topbar, SearchBar, SongCard, SongRow, PlayerBar, YouTubePlayer
│   ├── context/         # PlayerContext (queue, playback, library, settings)
│   ├── data/            # Sample tracks & initial playlists
│   ├── pages/           # Home, Search, Library, Playlist, History, Settings
│   ├── services/        # YouTube Data API v3 & local storage persistence
│   ├── styles/          # Tailwind CSS entry
│   ├── App.jsx
│   └── main.jsx
├── .env.example
├── index.html
├── package.json
├── plan.md              # Project blueprint & roadmap
└── vite.config.js
```
