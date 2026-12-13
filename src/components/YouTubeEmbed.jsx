import React, { useEffect, useRef } from 'react';
import { usePlayer } from '../context/PlayerContext';

let ytApiPromise = null;

function loadYouTubeIframeApi() {
  if (window.YT?.Player) return Promise.resolve(window.YT);
  if (ytApiPromise) return ytApiPromise;

  ytApiPromise = new Promise((resolve) => {
    const existing = document.querySelector('script[src="https://www.youtube.com/iframe_api"]');
    if (!existing) {
      const tag = document.createElement('script');
      tag.src = 'https://www.youtube.com/iframe_api';
      document.head.appendChild(tag);
    }
    const prevReady = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      if (typeof prevReady === 'function') prevReady();
      resolve(window.YT);
    };
  });

  return ytApiPromise;
}

export default function YouTubeEmbed() {
  const {
    currentTrack,
    isPlaying,
    setIsPlaying,
    volume,
    isMuted,
    setCurrentTime,
    setDuration,
    setPlayerError,
    playerInstanceRef,
    handleTrackEnded,
  } = usePlayer();

  const containerRef = useRef(null);
  const trackEndedRef = useRef(handleTrackEnded);
  trackEndedRef.current = handleTrackEnded;

  const isPlayingRef = useRef(isPlaying);
  isPlayingRef.current = isPlaying;

  const lastSwitchAtRef = useRef(0);

  const videoId = currentTrack?.youtube_video_id;

  useEffect(() => {
    loadYouTubeIframeApi();
  }, []);

  useEffect(() => {
    if (!videoId || !containerRef.current) return;
    let cancelled = false;
    setPlayerError('');
    lastSwitchAtRef.current = Date.now();

    loadYouTubeIframeApi().then((YT) => {
      if (cancelled || !containerRef.current) return;

      const existing = playerInstanceRef.current;
      if (existing && typeof existing.loadVideoById === 'function') {
        if (isPlayingRef.current) {
          existing.loadVideoById(videoId);
          existing.playVideo?.();
        } else {
          existing.cueVideoById(videoId);
        }
        return;
      }

      try {
        containerRef.current.innerHTML = '';
        const mountNode = document.createElement('div');
        mountNode.className = 'h-full w-full';
        containerRef.current.appendChild(mountNode);

        const playerVars = {
          autoplay: isPlayingRef.current ? 1 : 0,
          controls: 1,
          rel: 0,
          modestbranding: 1,
        };
        if (window.location.origin.startsWith('http')) {
          playerVars.origin = window.location.origin;
        }

        playerInstanceRef.current = new YT.Player(mountNode, {
          videoId,
          playerVars,
          events: {
            onReady: (event) => {
              event.target.setVolume(volume);
              if (isMuted) event.target.mute();
              const dur = event.target.getDuration?.() || 0;
              if (dur > 0) setDuration(dur);
              if (isPlayingRef.current) {
                event.target.playVideo();
              }
            },
            onStateChange: (event) => {
              if (event.data === YT.PlayerState.PLAYING) {
                setIsPlaying(true);
                setPlayerError('');
                const dur = event.target.getDuration?.() || 0;
                if (dur > 0) setDuration(dur);
              } else if (event.data === YT.PlayerState.PAUSED) {
                if (document.hidden && isPlayingRef.current) {
                  event.target.playVideo?.();
                  return;
                }
                if (Date.now() - lastSwitchAtRef.current > 1500) {
                  setIsPlaying(false);
                }
              } else if (event.data === YT.PlayerState.ENDED) {
                trackEndedRef.current();
              }
            },
            onError: () => {
              setIsPlaying(false);
              setPlayerError('This video cannot be embedded by its uploader.');
            },
          },
        });
      } catch {
        setPlayerError('Could not load YouTube player.');
      }
    });

    return () => {
      cancelled = true;
    };
  }, [videoId]);

  useEffect(() => {
    const player = playerInstanceRef.current;
    if (!player || typeof player.playVideo !== 'function') return;
    if (isPlaying) {
      player.playVideo();
    } else {
      player.pauseVideo();
    }
  }, [isPlaying]);

  useEffect(() => {
    const player = playerInstanceRef.current;
    if (!player || typeof player.setVolume !== 'function') return;
    player.setVolume(volume);
    if (isMuted) {
      player.mute();
    } else {
      player.unMute();
    }
  }, [volume, isMuted]);

  useEffect(() => {
    if (!isPlaying) return;
    const timer = setInterval(() => {
      const player = playerInstanceRef.current;
      if (!player || typeof player.getCurrentTime !== 'function') return;
      const cur = player.getCurrentTime() || 0;
      const dur = player.getDuration?.() || 0;
      setCurrentTime(cur);
      if (dur > 0) setDuration(dur);
    }, 500);
    return () => clearInterval(timer);
  }, [isPlaying]);

  useEffect(() => {
    return () => {
      const player = playerInstanceRef.current;
      if (player && typeof player.destroy === 'function') {
        try {
          player.destroy();
        } catch {
          // Ignore cleanup errors
        }
        playerInstanceRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    const onVisibilityChange = () => {
      const player = playerInstanceRef.current;
      if (!player || typeof player.playVideo !== 'function') return;
      if (isPlayingRef.current) {
        setTimeout(() => {
          if (isPlayingRef.current) {
            player.playVideo();
          }
        }, 120);
      }
    };
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => document.removeEventListener('visibilitychange', onVisibilityChange);
  }, []);

  if (!currentTrack) return null;

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none fixed bottom-0 left-0 h-[2px] w-[2px] overflow-hidden"
    >
      <div ref={containerRef} className="h-full w-full" />
    </div>
  );
}
