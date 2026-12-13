import React, { useEffect, useRef, useState } from 'react';
import { AlertTriangle, ExternalLink, Maximize2, Minimize2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

let ytApiPromise = null;

function loadYouTubeIframeApi() {
  if (window.YT?.Player) return Promise.resolve(window.YT);
  if (ytApiPromise) return ytApiPromise;

  ytApiPromise = new Promise((resolve) => {
    const existingScript = document.querySelector('script[src="https://www.youtube.com/iframe_api"]');
    if (!existingScript) {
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

export default function YouTubePlayer() {
  const {
    currentTrack,
    isPlaying,
    volume,
    isMuted,
    playNext,
    settings,
  } = usePlayer();

  const containerRef = useRef(null);
  const playerRef = useRef(null);
  const [expanded, setExpanded] = useState(false);
  const [playerError, setPlayerError] = useState('');

  const videoId = currentTrack?.youtube_video_id;

  useEffect(() => {
    if (!videoId || !containerRef.current) return;
    let cancelled = false;
    setPlayerError('');

    loadYouTubeIframeApi().then((YT) => {
      if (cancelled || !containerRef.current) return;

      if (playerRef.current && typeof playerRef.current.loadVideoById === 'function') {
        if (isPlaying) {
          playerRef.current.loadVideoById(videoId);
        } else {
          playerRef.current.cueVideoById(videoId);
        }
        return;
      }

      try {
        containerRef.current.innerHTML = '';
        const mountNode = document.createElement('div');
        mountNode.className = 'h-full w-full';
        containerRef.current.appendChild(mountNode);

        playerRef.current = new YT.Player(mountNode, {
          videoId,
          playerVars: {
            autoplay: isPlaying ? 1 : 0,
            controls: 1,
            rel: 0,
            modestbranding: 1,
          },
          events: {
            onReady: (event) => {
              event.target.setVolume(volume);
              if (isMuted) event.target.mute();
            },
            onStateChange: (event) => {
              if (event.data === YT.PlayerState.ENDED) {
                playNext();
              }
            },
            onError: () => {
              setPlayerError('This video cannot be embedded. Try opening it in Brave.');
            },
          },
        });
      } catch {
        setPlayerError('Could not initialize YouTube player. Try opening in Brave.');
      }
    });

    return () => {
      cancelled = true;
    };
  }, [videoId]);

  useEffect(() => {
    return () => {
      if (playerRef.current && typeof playerRef.current.destroy === 'function') {
        try {
          playerRef.current.destroy();
        } catch {
          // Ignore cleanup errors
        }
        playerRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    const player = playerRef.current;
    if (!player || typeof player.playVideo !== 'function') return;
    if (isPlaying) {
      player.playVideo();
    } else {
      player.pauseVideo();
    }
  }, [isPlaying]);

  useEffect(() => {
    const player = playerRef.current;
    if (!player || typeof player.setVolume !== 'function') return;
    player.setVolume(volume);
    if (isMuted) {
      player.mute();
    } else {
      player.unMute();
    }
  }, [volume, isMuted]);

  if (!currentTrack) return null;

  const handleOpenInBrave = () => {
    if (window.melox?.openInBrave) {
      window.melox.openInBrave(currentTrack.youtube_video_id, settings.bravePath);
    } else if (window.melox?.openExternalYouTube) {
      window.melox.openExternalYouTube(currentTrack.youtube_video_id);
    } else {
      window.open(`https://www.youtube.com/watch?v=${currentTrack.youtube_video_id}`, '_blank');
    }
  };

  return (
    <div
      className={`fixed right-5 bottom-24 z-30 overflow-hidden rounded-xl border border-white/15 bg-zinc-950 shadow-2xl transition-all ${
        expanded ? 'w-96' : 'w-64'
      }`}
    >
      <div className="flex items-center justify-between border-b border-white/10 bg-zinc-900/90 px-3 py-1.5">
        <span className="truncate text-[11px] font-medium text-zinc-300">
          Official YouTube Player
        </span>
        <div className="flex items-center gap-1">
          <button
            onClick={handleOpenInBrave}
            title="Open in Brave"
            className="rounded p-1 text-zinc-400 hover:bg-white/10 hover:text-emerald-400"
          >
            <ExternalLink className="h-3.5 w-3.5" />
          </button>
          <button
            onClick={() => setExpanded((prev) => !prev)}
            title={expanded ? 'Minimize player' : 'Expand player'}
            className="rounded p-1 text-zinc-400 hover:bg-white/10 hover:text-white"
          >
            {expanded ? <Minimize2 className="h-3.5 w-3.5" /> : <Maximize2 className="h-3.5 w-3.5" />}
          </button>
        </div>
      </div>

      {playerError ? (
        <div className="flex flex-col items-center gap-2 p-4 text-center">
          <AlertTriangle className="h-5 w-5 text-amber-400" />
          <p className="text-xs text-zinc-300">{playerError}</p>
          <button
            onClick={handleOpenInBrave}
            className="rounded-lg bg-emerald-500 px-3 py-1.5 text-xs font-semibold text-zinc-950 hover:bg-emerald-400"
          >
            Open in Brave
          </button>
        </div>
      ) : (
        <div className="aspect-video w-full bg-black">
          <div ref={containerRef} className="h-full w-full" />
        </div>
      )}
    </div>
  );
}
