import React, { useEffect } from 'react';
import {
  Heart,
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

function formatTime(totalSeconds) {
  const secs = Math.max(0, Math.floor(totalSeconds || 0));
  const mins = Math.floor(secs / 60);
  const rem = secs % 60;
  return `${mins}:${String(rem).padStart(2, '0')}`;
}

export default function PlayerBar() {
  const {
    currentTrack,
    isPlaying,
    togglePlay,
    playNext,
    playPrevious,
    volume,
    setVolume,
    isMuted,
    setIsMuted,
    currentTime,
    duration,
    seekTo,
    playerError,
    isShuffled,
    toggleShuffle,
    repeatMode,
    cycleRepeatMode,
    isFavourite,
    toggleFavourite,
  } = usePlayer();

  useEffect(() => {
    const onKeyDown = (e) => {
      const tag = e.target?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || e.target?.isContentEditable) return;
      if (e.code === 'Space') {
        e.preventDefault();
        togglePlay();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [togglePlay]);

  const RepeatIcon = repeatMode === 'one' ? Repeat1 : Repeat;
  const repeatTitle =
    repeatMode === 'off'
      ? 'Repeat: Off'
      : repeatMode === 'all'
        ? 'Repeat: All'
        : 'Repeat: One';

  const liked = currentTrack ? isFavourite(currentTrack.youtube_video_id) : false;
  const maxSeconds = duration > 0 ? duration : 100;

  return (
    <footer className="flex h-22 shrink-0 items-center justify-between gap-6 border-t border-white/10 bg-[#0b0b0f] px-6">
      <div className="flex w-72 min-w-0 items-center gap-3">
        {currentTrack ? (
          <>
            <img
              src={currentTrack.thumbnail_url}
              alt={currentTrack.title}
              className="h-12 w-16 shrink-0 rounded-md object-cover shadow"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-semibold text-white">{currentTrack.title}</p>
              <p className="truncate text-xs text-zinc-400">
                {playerError ? (
                  <span className="text-amber-400">{playerError}</span>
                ) : (
                  currentTrack.channel_title
                )}
              </p>
            </div>
            <button
              onClick={() => toggleFavourite(currentTrack)}
              aria-label="Toggle favourite"
              className={`rounded-md p-1.5 transition ${
                liked ? 'text-emerald-400' : 'text-zinc-400 hover:text-white'
              }`}
            >
              <Heart className={`h-4 w-4 ${liked ? 'fill-current' : ''}`} />
            </button>
          </>
        ) : (
          <p className="text-xs text-zinc-500">Select a song to start playing</p>
        )}
      </div>

      <div className="flex max-w-xl flex-1 flex-col items-center gap-1.5">
        <div className="flex items-center gap-4">
          <button
            onClick={toggleShuffle}
            title={isShuffled ? 'Shuffle: On' : 'Shuffle: Off'}
            aria-label="Toggle shuffle"
            className={`rounded-full p-1.5 transition hover:bg-white/10 ${
              isShuffled ? 'text-emerald-400' : 'text-zinc-400 hover:text-white'
            }`}
          >
            <Shuffle className="h-4 w-4" />
          </button>

          <button
            onClick={playPrevious}
            aria-label="Previous track"
            className="rounded-full p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
          >
            <SkipBack className="h-4 w-4 fill-current" />
          </button>

          <button
            onClick={togglePlay}
            aria-label={isPlaying ? 'Pause' : 'Play'}
            className="flex h-9 w-9 items-center justify-center rounded-full bg-white text-zinc-950 transition hover:scale-105"
          >
            {isPlaying ? (
              <Pause className="h-4 w-4 fill-current" />
            ) : (
              <Play className="ml-0.5 h-4 w-4 fill-current" />
            )}
          </button>

          <button
            onClick={playNext}
            aria-label="Next track"
            className="rounded-full p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
          >
            <SkipForward className="h-4 w-4 fill-current" />
          </button>

          <button
            onClick={cycleRepeatMode}
            title={repeatTitle}
            aria-label={repeatTitle}
            className={`rounded-full p-1.5 transition hover:bg-white/10 ${
              repeatMode !== 'off' ? 'text-emerald-400' : 'text-zinc-400 hover:text-white'
            }`}
          >
            <RepeatIcon className="h-4 w-4" />
          </button>
        </div>

        <div className="flex w-full items-center gap-2.5">
          <span className="w-10 text-right text-[11px] tabular-nums text-zinc-500">
            {formatTime(currentTime)}
          </span>
          <input
            type="range"
            min={0}
            max={maxSeconds}
            value={Math.min(currentTime, maxSeconds)}
            onChange={(e) => seekTo(Number(e.target.value))}
            disabled={!currentTrack || duration <= 0}
            aria-label="Playback progress"
            className="h-1 flex-1 cursor-pointer accent-emerald-500 disabled:cursor-default"
          />
          <span className="w-10 text-[11px] tabular-nums text-zinc-500">
            {duration > 0 ? formatTime(duration) : currentTrack?.duration || '0:00'}
          </span>
        </div>
      </div>

      <div className="hidden w-48 items-center justify-end gap-2.5 md:flex">
        <button
          onClick={() => setIsMuted((prev) => !prev)}
          aria-label={isMuted ? 'Unmute' : 'Mute'}
          className="rounded-md p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
        >
          {isMuted || volume === 0 ? (
            <VolumeX className="h-4 w-4" />
          ) : (
            <Volume2 className="h-4 w-4" />
          )}
        </button>
        <input
          type="range"
          min={0}
          max={100}
          value={isMuted ? 0 : volume}
          onChange={(e) => {
            setIsMuted(false);
            setVolume(Number(e.target.value));
          }}
          aria-label="Volume"
          className="h-1 w-24 cursor-pointer accent-emerald-500"
        />
      </div>
    </footer>
  );
}
