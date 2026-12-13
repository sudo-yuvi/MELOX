import React, { createContext, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { storage } from '../services/storage';
import { detectLanguagesFromText } from '../services/youtube';
import { isSupabaseConfigured, supabase } from '../services/supabase';

const PlayerContext = createContext(null);

function mapSupabaseUser(authUser) {
  if (!authUser) return null;
  const meta = authUser.user_metadata || {};
  return {
    id: authUser.id,
    name: meta.full_name || meta.name || authUser.email || 'MELOX User',
    email: authUser.email || '',
    picture: meta.avatar_url || meta.picture || '',
  };
}

export function PlayerProvider({ children }) {
  const [user, setUser] = useState(() => storage.getUser());
  const [authLoading, setAuthLoading] = useState(isSupabaseConfigured);
  const [activePage, setActivePage] = useState('home');
  const [selectedPlaylistId, setSelectedPlaylistId] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');

  const [queue, setQueue] = useState([]);
  const [currentTrack, setCurrentTrack] = useState(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [volume, setVolume] = useState(80);
  const [isMuted, setIsMuted] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [playerError, setPlayerError] = useState('');
  const [isShuffled, setIsShuffled] = useState(false);
  const [repeatMode, setRepeatMode] = useState('off');

  const playerInstanceRef = useRef(null);

  const [favourites, setFavourites] = useState(() => storage.getFavourites());
  const [playlists, setPlaylists] = useState(() => storage.getPlaylists());
  const [history, setHistory] = useState(() => storage.getHistory());
  const [settings, setSettings] = useState(() => storage.getSettings());

  useEffect(() => {
    storage.saveUser(user);
  }, [user]);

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

  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return;
    if (!currentTrack) {
      navigator.mediaSession.metadata = null;
      return;
    }

    if (typeof window.MediaMetadata === 'function') {
      navigator.mediaSession.metadata = new window.MediaMetadata({
        title: currentTrack.title || 'MELOX',
        artist: currentTrack.channel_title || 'YouTube',
        album: 'MELOX',
        artwork: currentTrack.thumbnail_url
          ? [{ src: currentTrack.thumbnail_url, sizes: '480x360', type: 'image/jpeg' }]
          : [],
      });
    }

    navigator.mediaSession.playbackState = isPlaying ? 'playing' : 'paused';

    const handlers = {
      play: () => setIsPlaying(true),
      pause: () => setIsPlaying(false),
      previoustrack: () => playPrevious(),
      nexttrack: () => playNext(),
      seekto: (details) => {
        if (typeof details?.seekTime === 'number') {
          seekTo(details.seekTime);
        }
      },
    };

    for (const [action, handler] of Object.entries(handlers)) {
      try {
        navigator.mediaSession.setActionHandler(action, handler);
      } catch {
        // Ignore unsupported MediaSession actions
      }
    }
  }, [currentTrack, isPlaying, queue, isShuffled]);

  const loadCloudData = async (authUser) => {
    if (!supabase || !authUser) return;
    const uid = authUser.id;

    const [profileRes, playlistsRes, favRes, histRes] = await Promise.all([
      supabase.from('profiles').select('*').eq('id', uid).maybeSingle(),
      supabase.from('playlists').select('*').eq('user_id', uid).order('created_at', { ascending: false }),
      supabase.from('favourites').select('*').eq('user_id', uid).order('added_at', { ascending: false }),
      supabase.from('play_history').select('*').eq('user_id', uid).order('played_at', { ascending: false }).limit(50),
    ]);

    if (profileRes.data) {
      const p = profileRes.data;
      setSettings((prev) => ({
        ...prev,
        displayName: p.display_name || prev.displayName || authUser.user_metadata?.full_name || '',
        age: p.age || '',
        preferredLanguages: Array.isArray(p.preferred_languages) && p.preferred_languages.length
          ? p.preferred_languages
          : ['Hindi'],
        learnedLanguages: Array.isArray(p.learned_languages) ? p.learned_languages : [],
        recentQueries: Array.isArray(p.recent_queries) ? p.recent_queries : [],
        onboardingComplete: Boolean(p.onboarding_complete),
      }));
    } else {
      await supabase.from('profiles').upsert({
        id: uid,
        display_name: authUser.user_metadata?.full_name || '',
      });
    }

    if (Array.isArray(playlistsRes.data)) {
      setPlaylists(
        playlistsRes.data.map((pl) => ({
          id: pl.id,
          name: pl.name,
          created_at: pl.created_at,
          updated_at: pl.updated_at,
          items: Array.isArray(pl.items) ? pl.items : [],
        }))
      );
    }

    if (Array.isArray(favRes.data)) {
      setFavourites(favRes.data);
    }

    if (Array.isArray(histRes.data)) {
      setHistory(histRes.data);
    }
  };

  useEffect(() => {
    if (!supabase) {
      setAuthLoading(false);
      return;
    }

    let mounted = true;
    supabase.auth.getSession().then(({ data }) => {
      if (!mounted) return;
      const sessionUser = data?.session?.user || null;
      if (sessionUser) {
        setUser(mapSupabaseUser(sessionUser));
        loadCloudData(sessionUser).catch(() => {});
      } else {
        setUser(null);
      }
      setAuthLoading(false);
    });

    const { data: sub } = supabase.auth.onAuthStateChange((_event, session) => {
      const sessionUser = session?.user || null;
      if (sessionUser) {
        setUser(mapSupabaseUser(sessionUser));
        loadCloudData(sessionUser).catch(() => {});
      } else {
        setUser(null);
      }
    });

    return () => {
      mounted = false;
      sub?.subscription?.unsubscribe();
    };
  }, []);

  useEffect(() => {
    if (!supabase) return;

    window.handleMeloxOAuthUrl = async (rawUrl) => {
      if (!rawUrl || typeof rawUrl !== 'string') return;
      try {
        const parsed = new URL(rawUrl);
        const hashParams = new URLSearchParams(parsed.hash.replace(/^#/, ''));
        const accessToken = hashParams.get('access_token');
        const refreshToken = hashParams.get('refresh_token');
        const code = parsed.searchParams.get('code');

        if (accessToken && refreshToken) {
          await supabase.auth.setSession({
            access_token: accessToken,
            refresh_token: refreshToken,
          });
        } else if (code) {
          await supabase.auth.exchangeCodeForSession(code);
        }
      } catch {
        // Ignore malformed callback URLs
      }
    };

    return () => {
      delete window.handleMeloxOAuthUrl;
    };
  }, []);

  const syncProfileToCloud = (nextSettings, uid) => {
    if (!supabase || !uid) return;
    supabase
      .from('profiles')
      .upsert({
        id: uid,
        display_name: nextSettings.displayName || '',
        age: nextSettings.age || '',
        preferred_languages: nextSettings.preferredLanguages || ['Hindi'],
        learned_languages: nextSettings.learnedLanguages || [],
        recent_queries: nextSettings.recentQueries || [],
        onboarding_complete: Boolean(nextSettings.onboardingComplete),
        updated_at: new Date().toISOString(),
      })
      .then(() => {});
  };

  const loginWithGoogle = async () => {
    if (supabase) {
      const isCapacitorNative = Boolean(window.Capacitor?.isNativePlatform?.());
      const redirectTo = isCapacitorNative
        ? 'com.melox.app://auth-callback'
        : window.location.origin.startsWith('http')
          ? window.location.origin
          : undefined;
      const { error } = await supabase.auth.signInWithOAuth({
        provider: 'google',
        options: {
          redirectTo,
          queryParams: { prompt: 'select_account' },
        },
      });
      if (error) {
        return { ok: false, error: error.message };
      }
      return { ok: true };
    }

    if (!window.melox?.loginWithGoogle) {
      return { ok: false, error: 'Configure Supabase in .env to enable Google Sign-In.' };
    }
    const res = await window.melox.loginWithGoogle();
    if (res?.ok && res.user) {
      setUser(res.user);
      setSettings((prev) => ({
        ...prev,
        displayName: prev.displayName || res.user.name || '',
      }));
    }
    return res;
  };

  const logout = async () => {
    setIsPlaying(false);
    setCurrentTrack(null);
    if (supabase) {
      await supabase.auth.signOut().catch(() => {});
    }
    setUser(null);
  };

  const navigate = (page, playlistId = null) => {
    setActivePage(page);
    setSelectedPlaylistId(playlistId);
  };

  const recordHistory = (track) => {
    const playedAt = new Date().toISOString();
    const entry = { ...track, played_at: playedAt };
    setHistory((prev) => {
      const filtered = prev.filter((item) => item.youtube_video_id !== track.youtube_video_id);
      return [entry, ...filtered].slice(0, 50);
    });
    if (supabase && user?.id) {
      supabase
        .from('play_history')
        .upsert(
          {
            user_id: user.id,
            youtube_video_id: track.youtube_video_id,
            title: track.title,
            channel_title: track.channel_title || '',
            thumbnail_url: track.thumbnail_url || '',
            duration: track.duration || '',
            played_at: playedAt,
          },
          { onConflict: 'user_id,youtube_video_id' }
        )
        .then(() => {});
    }
  };

  const learnFromText = (text) => {
    if (!text || typeof text !== 'string') return;
    const detected = detectLanguagesFromText(text);
    const trimmed = text.trim();
    setSettings((prev) => {
      const existingLearned = Array.isArray(prev.learnedLanguages) ? prev.learnedLanguages : [];
      const mergedLearned = Array.from(new Set([...existingLearned, ...detected])).slice(0, 6);
      const existingQueries = Array.isArray(prev.recentQueries) ? prev.recentQueries : [];
      const nextQueries =
        trimmed.length >= 3
          ? [trimmed, ...existingQueries.filter((q) => q.toLowerCase() !== trimmed.toLowerCase())].slice(0, 5)
          : existingQueries;
      const next = {
        ...prev,
        learnedLanguages: mergedLearned,
        recentQueries: nextQueries,
      };
      syncProfileToCloud(next, user?.id);
      return next;
    });
  };

  const playTrack = (track, newQueue = null) => {
    if (!track) return;
    if (Array.isArray(newQueue) && newQueue.length > 0) {
      setQueue(newQueue);
    }
    setCurrentTrack(track);
    setCurrentTime(0);
    setDuration(0);
    setPlayerError('');
    recordHistory(track);
    learnFromText(`${track.title || ''} ${track.channel_title || ''}`);
    setIsPlaying(true);
  };

  const togglePlay = () => {
    if (!currentTrack) return;
    setIsPlaying((prev) => !prev);
  };

  const seekTo = (seconds) => {
    const clamped = Math.max(0, Number(seconds) || 0);
    setCurrentTime(clamped);
    const player = playerInstanceRef.current;
    if (player && typeof player.seekTo === 'function') {
      player.seekTo(clamped, true);
    }
  };

  const toggleShuffle = () => setIsShuffled((prev) => !prev);

  const cycleRepeatMode = () => {
    setRepeatMode((prev) => (prev === 'off' ? 'all' : prev === 'all' ? 'one' : 'off'));
  };

  const playNext = () => {
    if (!queue.length || !currentTrack) return;
    if (isShuffled && queue.length > 1) {
      const others = queue.filter((t) => t.youtube_video_id !== currentTrack.youtube_video_id);
      const randomTrack = others[Math.floor(Math.random() * others.length)];
      playTrack(randomTrack);
      return;
    }
    const idx = queue.findIndex((t) => t.youtube_video_id === currentTrack.youtube_video_id);
    const nextTrack = queue[(idx + 1) % queue.length];
    playTrack(nextTrack);
  };

  const handleTrackEnded = () => {
    if (!currentTrack) return;
    if (repeatMode === 'one') {
      seekTo(0);
      const player = playerInstanceRef.current;
      if (player && typeof player.playVideo === 'function') {
        player.playVideo();
      }
      setIsPlaying(true);
      return;
    }
    if (isShuffled && queue.length > 1) {
      playNext();
      return;
    }
    const idx = queue.findIndex((t) => t.youtube_video_id === currentTrack.youtube_video_id);
    if (idx >= 0 && idx + 1 < queue.length) {
      playTrack(queue[idx + 1]);
    } else if (repeatMode === 'all' && queue.length > 0) {
      playTrack(queue[0]);
    } else {
      setIsPlaying(false);
    }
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
    const exists = favourites.some((t) => t.youtube_video_id === track.youtube_video_id);
    if (exists) {
      setFavourites((prev) => prev.filter((t) => t.youtube_video_id !== track.youtube_video_id));
      if (supabase && user?.id) {
        supabase
          .from('favourites')
          .delete()
          .eq('user_id', user.id)
          .eq('youtube_video_id', track.youtube_video_id)
          .then(() => {});
      }
    } else {
      const addedAt = new Date().toISOString();
      setFavourites((prev) => [{ ...track, added_at: addedAt }, ...prev]);
      if (supabase && user?.id) {
        supabase
          .from('favourites')
          .upsert(
            {
              user_id: user.id,
              youtube_video_id: track.youtube_video_id,
              title: track.title,
              channel_title: track.channel_title || '',
              thumbnail_url: track.thumbnail_url || '',
              duration: track.duration || '',
              added_at: addedAt,
            },
            { onConflict: 'user_id,youtube_video_id' }
          )
          .then(() => {});
      }
    }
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
    if (supabase && user?.id) {
      supabase
        .from('playlists')
        .insert({
          id: newPlaylist.id,
          user_id: user.id,
          name: newPlaylist.name,
          items: [],
          created_at: now,
          updated_at: now,
        })
        .then(() => {});
    }
    return newPlaylist;
  };

  const renamePlaylist = (playlistId, name) => {
    const trimmed = name.trim();
    if (!trimmed) return;
    const updatedAt = new Date().toISOString();
    setPlaylists((prev) =>
      prev.map((pl) => (pl.id === playlistId ? { ...pl, name: trimmed, updated_at: updatedAt } : pl))
    );
    if (supabase && user?.id) {
      supabase
        .from('playlists')
        .update({ name: trimmed, updated_at: updatedAt })
        .eq('id', playlistId)
        .eq('user_id', user.id)
        .then(() => {});
    }
  };

  const deletePlaylist = (playlistId) => {
    setPlaylists((prev) => prev.filter((pl) => pl.id !== playlistId));
    if (selectedPlaylistId === playlistId) {
      navigate('library');
    }
    if (supabase && user?.id) {
      supabase
        .from('playlists')
        .delete()
        .eq('id', playlistId)
        .eq('user_id', user.id)
        .then(() => {});
    }
  };

  const addToPlaylist = (playlistId, track) => {
    const updatedAt = new Date().toISOString();
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        const exists = pl.items.some((t) => t.youtube_video_id === track.youtube_video_id);
        if (exists) return pl;
        const nextItems = [...pl.items, { ...track, added_at: updatedAt }];
        if (supabase && user?.id) {
          supabase
            .from('playlists')
            .update({ items: nextItems, updated_at: updatedAt })
            .eq('id', playlistId)
            .eq('user_id', user.id)
            .then(() => {});
        }
        return { ...pl, updated_at: updatedAt, items: nextItems };
      })
    );
  };

  const removeFromPlaylist = (playlistId, videoId) => {
    const updatedAt = new Date().toISOString();
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        const nextItems = pl.items.filter((t) => t.youtube_video_id !== videoId);
        if (supabase && user?.id) {
          supabase
            .from('playlists')
            .update({ items: nextItems, updated_at: updatedAt })
            .eq('id', playlistId)
            .eq('user_id', user.id)
            .then(() => {});
        }
        return { ...pl, updated_at: updatedAt, items: nextItems };
      })
    );
  };

  const clearHistory = () => {
    setHistory([]);
    if (supabase && user?.id) {
      supabase.from('play_history').delete().eq('user_id', user.id).then(() => {});
    }
  };

  const clearLibraryData = () => {
    storage.clearAll();
    setFavourites([]);
    setPlaylists([]);
    setHistory([]);
  };

  const updateSettings = (patch) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      syncProfileToCloud(next, user?.id);
      return next;
    });
  };

  const value = useMemo(
    () => ({
      user,
      authLoading,
      loginWithGoogle,
      logout,
      activePage,
      selectedPlaylistId,
      navigate,
      searchQuery,
      setSearchQuery,
      queue,
      currentTrack,
      isPlaying,
      setIsPlaying,
      volume,
      setVolume,
      isMuted,
      setIsMuted,
      currentTime,
      setCurrentTime,
      duration,
      setDuration,
      playerError,
      setPlayerError,
      isShuffled,
      toggleShuffle,
      repeatMode,
      cycleRepeatMode,
      handleTrackEnded,
      playerInstanceRef,
      seekTo,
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
      learnFromText,
    }),
    [
      user,
      authLoading,
      activePage,
      selectedPlaylistId,
      searchQuery,
      queue,
      currentTrack,
      isPlaying,
      volume,
      isMuted,
      currentTime,
      duration,
      playerError,
      isShuffled,
      repeatMode,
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
