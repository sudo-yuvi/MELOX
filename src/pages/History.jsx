import React from 'react';
import { History as HistoryIcon, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import SongRow from '../components/SongRow';

export default function History() {
  const { history, clearHistory } = usePlayer();

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Recently Played</h1>
          <p className="text-sm text-zinc-400">Your local listening history in MELOX.</p>
        </div>

        {history.length > 0 && (
          <button
            onClick={clearHistory}
            className="flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-xs font-medium text-zinc-300 transition hover:bg-red-500/10 hover:text-red-300"
          >
            <Trash2 className="h-3.5 w-3.5" />
            <span>Clear History</span>
          </button>
        )}
      </div>

      {history.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 py-16 text-center">
          <HistoryIcon className="mb-3 h-10 w-10 text-zinc-600" />
          <p className="text-sm font-medium text-zinc-300">No listening history yet</p>
          <p className="mt-1 text-xs text-zinc-500">Play a song to see it appear here.</p>
        </div>
      ) : (
        <div className="space-y-1 rounded-2xl border border-white/10 bg-zinc-900/40 p-2">
          {history.map((track, idx) => (
            <SongRow
              key={`${track.youtube_video_id}-${idx}`}
              track={track}
              index={idx}
              queueContext={history}
            />
          ))}
        </div>
      )}
    </div>
  );
}
