# MELOX --- Music App Project Plan

## 1. Project Overview

**Working name:** MELOX\
**Goal:** Build a modern music-discovery and playback application that
lets users search for songs on YouTube, play them through supported
YouTube playback, and organize their listening experience with
favourites and playlists.

**Initial target:** Windows desktop application\
**Proposed design:** Spotify-inspired premium dark interface\
**Proposed stack:** Electron, React, Tailwind CSS, Node.js, SQLite

These are recommended starting defaults, not final decisions. The
platform and design can be changed before implementation.

## 2. Product Goals

-   Provide a clean, responsive music-app interface.
-   Search YouTube for songs, artists, and videos.
-   Play eligible results using the official YouTube player.
-   Let users save favourites and create personal playlists.
-   Keep a listening history and recently played list.
-   Offer convenient playback controls and keyboard shortcuts.
-   Optionally open supported playback in the Brave browser.

## 3. Important Playback and Policy Constraints

-   Use the official YouTube embedded/player experience and supported
    YouTube APIs.
-   Do not download, extract, or separate audio from YouTube videos.
-   Do not bypass YouTube ads, player restrictions, or access controls.
-   Brave Shields may block some ads and trackers when browsing, but
    ad-free YouTube playback is not guaranteed.
-   Do not assume Brave's browser protections automatically apply to an
    embedded Electron player.
-   Follow YouTube API Services Terms, Developer Policies, branding
    requirements, and applicable copyright rules.
-   Check current YouTube API and player requirements before
    implementation and release.

## 4. Core Features

### 4.1 Home

-   Recently played songs
-   Popular or recommended discovery sections, where supported by
    available data
-   Quick links to playlists and favourites

### 4.2 Search

-   Search songs, artists, and videos through the YouTube Data API
-   Display title, channel/artist information, thumbnail, and duration
    when available
-   Show clear loading, empty, and error states

### 4.3 Playback

-   Official YouTube player and built-in sandboxed YouTube / YT Music web view (no API key required for browsing)
-   Play and pause
-   Seek, volume, and mute controls where supported
-   Next and previous controls for the app's queue
-   Current song information and thumbnail
-   Handle unavailable, restricted, or region-blocked videos gracefully

### 4.4 Library

-   Favourite songs
-   Create, rename, and delete playlists
-   Add and remove songs from playlists
-   Recently played history
-   Store app-owned library metadata locally

### 4.5 Settings

-   Theme selection (dark/light)
-   Playback preferences supported by the official player
-   Clear local history and library data
-   Configure optional Brave browser integration

## 5. Proposed Technology Stack

  Layer             Technology                Purpose
  ----------------- ------------------------- ------------------------------------
  Desktop shell     Electron                  Windows desktop application
  UI                React                     Component-based interface
  Styling           Tailwind CSS              Responsive visual design
  Backend/runtime   Node.js                   App services and API integration
  Music discovery   YouTube Data API          Search and video metadata
  Playback          Official YouTube player   Supported video playback
  Local storage     SQLite                    Playlists, favourites, and history
  Icons             Lucide React              Consistent interface icons

## 6. Application Screens

1.  **Home:** discovery sections and recently played items.
2.  **Search:** search field, filters, and result list.
3.  **Now Playing:** official player and playback controls.
4.  **YouTube Web:** built-in sandboxed YouTube / YT Music view.
5.  **Your Library:** playlists and favourites.
6.  **Playlist Details:** playlist contents and management.
7.  **History:** recently played items.
8.  **Settings:** appearance, storage, and browser options.

## 7. Suggested Project Structure

``` text
melox/
├── electron/
│   ├── main.js
│   └── preload.js
├── src/
│   ├── components/
│   │   ├── Sidebar.jsx
│   │   ├── Topbar.jsx
│   │   ├── SongCard.jsx
│   │   ├── SongRow.jsx
│   │   ├── PlayerBar.jsx
│   │   └── SearchBar.jsx
│   ├── pages/
│   │   ├── Home.jsx
│   │   ├── Search.jsx
│   │   ├── Library.jsx
│   │   ├── Playlist.jsx
│   │   ├── History.jsx
│   │   └── Settings.jsx
│   ├── services/
│   │   ├── youtube.js
│   │   └── storage.js
│   ├── hooks/
│   ├── context/
│   ├── styles/
│   └── App.jsx
├── public/
├── database/
├── .env.example
├── package.json
└── README.md
```

This is a proposed structure; adjust it to the chosen Electron and React
build setup.

## 8. Development Phases

### Phase 1 --- Project Setup

-   Create the React + Electron project.
-   Configure development and production scripts.
-   Add Tailwind CSS and Lucide icons.
-   Create the initial app window and navigation layout.

**Deliverable:** A working desktop shell with navigation.

### Phase 2 --- UI Foundation

-   Build the sidebar, top bar, home page, search page, and player
    layout.
-   Add responsive layouts, loading states, and empty states.
-   Establish reusable song cards and list components.

**Deliverable:** A complete static UI with sample data.

### Phase 3 --- YouTube Search

-   Set up a YouTube Data API project and API key.
-   Keep secrets out of source control; use environment configuration
    and appropriate key restrictions.
-   Implement search requests, result mapping, and error handling.
-   Respect API quotas and applicable policies.

**Deliverable:** Search results backed by YouTube metadata.

### Phase 4 --- Official Playback

-   Integrate the supported YouTube player.
-   Connect selected search results to playback.
-   Implement queue controls and player state handling where supported.
-   Test unavailable and restricted videos.

**Deliverable:** Working compliant playback.

### Phase 5 --- Local Music Library

-   Design SQLite tables for favourites, playlists, playlist items, and
    history.
-   Implement create, read, update, and delete operations.
-   Add playlist and favourite actions to the UI.

**Deliverable:** Persistent personal library.

### Phase 6 --- Brave Integration

-   Detect or allow configuration of the Brave executable path.
-   Provide an option to open a selected YouTube page in Brave.
-   Explain that Brave Shields behavior is controlled by the browser and
    does not guarantee ad-free playback.
-   Do not inject scripts, alter YouTube player behavior, or circumvent
    ads or access controls.

**Deliverable:** Optional browser handoff to Brave.

### Phase 7 --- Testing and Packaging

-   Test search, playback, playlists, history, and settings.
-   Test error handling and unavailable videos.
-   Review security: Electron context isolation, preload boundaries, and
    safe IPC.
-   Build and test a Windows installer.
-   Prepare documentation and release notes.

**Deliverable:** A tested Windows installer.

## 9. Data Model (Initial)

### Playlist

-   `id`
-   `name`
-   `created_at`
-   `updated_at`

### PlaylistItem

-   `id`
-   `playlist_id`
-   `youtube_video_id`
-   `title`
-   `channel_title`
-   `thumbnail_url`
-   `position`
-   `added_at`

### Favourite

-   `id`
-   `youtube_video_id`
-   `title`
-   `channel_title`
-   `thumbnail_url`
-   `added_at`

### PlayHistory

-   `id`
-   `youtube_video_id`
-   `title`
-   `channel_title`
-   `thumbnail_url`
-   `played_at`

Store only the metadata needed for the app's features and ensure its use
complies with applicable API terms.

## 10. Security and Quality Checklist

-   Keep API keys out of Git and packaged client code where required by
    the API provider's guidance.
-   Add `.env` to `.gitignore`; commit only `.env.example`.
-   Use Electron `contextIsolation: true` and `nodeIntegration: false`.
-   Expose only narrowly scoped functions through the preload script.
-   Validate IPC inputs.
-   Do not load arbitrary remote pages with privileged Electron access.
-   Handle network errors, API quota limits, and unavailable videos.
-   Provide clear privacy and data-storage information.

## 11. MVP Acceptance Criteria

The first usable version is complete when:

-   The Windows app launches successfully.
-   Users can search YouTube and see useful result metadata.
-   Users can start playback through the official YouTube player.
-   Users can play/pause and use supported queue controls.
-   Users can favourite songs and create/manage playlists.
-   Favourites and playlists remain available after restarting the app.
-   The app handles unavailable videos and network failures clearly.
-   The app does not claim to remove YouTube ads or bypass platform
    restrictions.

## 12. Open Decisions

Confirm these before implementation:

-   **Platform:** Windows desktop, Android, web, or more than one.
-   **Design:** Spotify-inspired, YouTube Music-inspired, or custom.
-   **Playback:** official YouTube player only, or also a separate
    library of music files the user owns.
-   **Brave integration:** open YouTube in Brave, or simply provide
    browser setup guidance.
-   **Distribution:** personal use, private sharing, or public release.

## 13. Recommended First Milestone

Start with a Windows Electron + React application using a
Spotify-inspired dark interface. Build the navigation and static screens
first, then add YouTube search, official playback, and local playlists
in separate phases. Keep Brave integration optional and do not make
ad-free YouTube playback a product promise.
