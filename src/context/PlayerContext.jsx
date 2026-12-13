import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { SAMPLE_TRACKS } from '../data/mockTracks';
import { storage } from '../services/storage';

const PlayerContext = createContext(null);

export function PlayerProvider({ children }) {
  const [activePage, setActivePage] = useState('home');
  const [selectedPlaylistId, setSelectedPlaylistId] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');

  const [queue, setQueue] = useState(SAMPLE_TRACKS);
  const [currentTrack, setCurrentTrack] = useState(SAMPLE_TRACKS[0]);
  const [isPlaying, setIsPlaying] = useState(false);
  const [volume, setVolume] = useState(80);
  const [isMuted, setIsMuted] = useState(false);
  const [progress, setProgress] = useState(28);

  const [favourites, setFavourites] = useState(() => storage.getFavourites());
  const [playlists, setPlaylists] = useState(() => storage.getPlaylists());
  const [history, setHistory] = useState(() => storage.getHistory());
  const [settings, setSettings] = useState(() => storage.getSettings());

  useEffect(() => {
    storage.saveFavourites(favourites);
  }, [favourites]);

  useEffect(() => {
    storage.savePlaylists(playlists);
  }, [playlists]);

  useEffect(() => {
    storage.saveHistory(history);
  }, [history]);

  useEffect(() => {
    storage.saveSettings(settings);
  }, [settings]);

  const navigate = (page, playlistId = null) => {
    setActivePage(page);
    setSelectedPlaylistId(playlistId);
  };

  const recordHistory = (track) => {
    const entry = { ...track, played_at: new Date().toISOString() };
    setHistory((prev) => {
      const filtered = prev.filter((item) => item.youtube_video_id !== track.youtube_video_id);
      return [entry, ...filtered].slice(0, 50);
    });
  };

  const playTrack = (track, newQueue = null) => {
    if (!track) return;
    if (Array.isArray(newQueue) && newQueue.length > 0) {
      setQueue(newQueue);
    }
    setCurrentTrack(track);
    setProgress(0);
    recordHistory(track);
    if (settings.preferBraveHandoff && window.melox?.openInBrave) {
      setIsPlaying(false);
      window.melox.openInBrave(track.youtube_video_id, settings.bravePath);
      return;
    }
    setIsPlaying(true);
  };

  const togglePlay = () => {
    if (!currentTrack) return;
    setIsPlaying((prev) => !prev);
  };

  const playNext = () => {
    if (!queue.length || !currentTrack) return;
    const idx = queue.findIndex((t) => t.youtube_video_id === currentTrack.youtube_video_id);
    const nextTrack = queue[(idx + 1) % queue.length];
    playTrack(nextTrack);
  };

  const playPrevious = () => {
    if (!queue.length || !currentTrack) return;
    const idx = queue.findIndex((t) => t.youtube_video_id === currentTrack.youtube_video_id);
    const prevIdx = idx <= 0 ? queue.length - 1 : idx - 1;
    playTrack(queue[prevIdx]);
  };

  const isFavourite = (videoId) => favourites.some((t) => t.youtube_video_id === videoId);

  const toggleFavourite = (track) => {
    if (!track) return;
    setFavourites((prev) => {
      const exists = prev.some((t) => t.youtube_video_id === track.youtube_video_id);
      if (exists) {
        return prev.filter((t) => t.youtube_video_id !== track.youtube_video_id);
      }
      return [{ ...track, added_at: new Date().toISOString() }, ...prev];
    });
  };

  const createPlaylist = (name) => {
    const trimmed = name.trim();
    if (!trimmed) return null;
    const now = new Date().toISOString();
    const newPlaylist = {
      id: `pl-${Date.now()}`,
      name: trimmed,
      created_at: now,
      updated_at: now,
      items: [],
    };
    setPlaylists((prev) => [newPlaylist, ...prev]);
    return newPlaylist;
  };

  const renamePlaylist = (playlistId, name) => {
    const trimmed = name.trim();
    if (!trimmed) return;
    setPlaylists((prev) =>
      prev.map((pl) =>
        pl.id === playlistId ? { ...pl, name: trimmed, updated_at: new Date().toISOString() } : pl
      )
    );
  };

  const deletePlaylist = (playlistId) => {
    setPlaylists((prev) => prev.filter((pl) => pl.id !== playlistId));
    if (selectedPlaylistId === playlistId) {
      navigate('library');
    }
  };

  const addToPlaylist = (playlistId, track) => {
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        const exists = pl.items.some((t) => t.youtube_video_id === track.youtube_video_id);
        if (exists) return pl;
        return {
          ...pl,
          updated_at: new Date().toISOString(),
          items: [...pl.items, { ...track, added_at: new Date().toISOString() }],
        };
      })
    );
  };

  const removeFromPlaylist = (playlistId, videoId) => {
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        return {
          ...pl,
          updated_at: new Date().toISOString(),
          items: pl.items.filter((t) => t.youtube_video_id !== videoId),
        };
      })
    );
  };

  const clearHistory = () => setHistory([]);

  const clearLibraryData = () => {
    storage.clearAll();
    setFavourites([]);
    setPlaylists([]);
    setHistory([]);
  };

  const updateSettings = (patch) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  };

  const value = useMemo(
    () => ({
      activePage,
      selectedPlaylistId,
      navigate,
      searchQuery,
      setSearchQuery,
      queue,
      currentTrack,
      isPlaying,
      volume,
      setVolume,
      isMuted,
      setIsMuted,
      progress,
      setProgress,
      favourites,
      playlists,
      history,
      settings,
      playTrack,
      togglePlay,
      playNext,
      playPrevious,
      isFavourite,
      toggleFavourite,
      createPlaylist,
      renamePlaylist,
      deletePlaylist,
      addToPlaylist,
      removeFromPlaylist,
      clearHistory,
      clearLibraryData,
      updateSettings,
    }),
    [
      activePage,
      selectedPlaylistId,
      searchQuery,
      queue,
      currentTrack,
      isPlaying,
      volume,
      isMuted,
      progress,
      favourites,
      playlists,
      history,
      settings,
    ]
  );

  return <PlayerContext.Provider value={value}>{children}</PlayerContext.Provider>;
}

export function usePlayer() {
  const ctx = useContext(PlayerContext);
  if (!ctx) throw new Error('usePlayer must be used inside PlayerProvider');
  return ctx;
}
