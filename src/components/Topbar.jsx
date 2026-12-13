import React from 'react';
import { ChevronRight, ExternalLink } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import SearchBar from './SearchBar';

const PAGE_TITLES = {
  home: 'Home',
  search: 'Search',
  youtube: 'YouTube Web',
  library: 'Your Library',
  playlist: 'Playlist',
  history: 'Recently Played',
  settings: 'Settings',
};

export default function Topbar() {
  const { activePage, currentTrack, settings } = usePlayer();

  const handleOpenInBrave = () => {
    if (!currentTrack?.youtube_video_id) return;
    if (window.melox?.openInBrave) {
      window.melox.openInBrave(currentTrack.youtube_video_id, settings.bravePath);
    } else if (window.melox?.openExternalYouTube) {
      window.melox.openExternalYouTube(currentTrack.youtube_video_id);
    } else {
      window.open(`https://www.youtube.com/watch?v=${currentTrack.youtube_video_id}`, '_blank');
    }
  };

  return (
    <header className="flex h-16 shrink-0 items-center justify-between gap-4 border-b border-white/10 bg-[#0d0d11]/80 px-6 backdrop-blur-md">
      <div className="flex items-center gap-3">
        <span className="text-xs font-medium uppercase tracking-wider text-zinc-500">MELOX</span>
        <ChevronRight className="h-3.5 w-3.5 text-zinc-600" />
        <h2 className="text-sm font-semibold text-white">
          {PAGE_TITLES[activePage] || 'Discover'}
        </h2>
      </div>

      <div className="flex flex-1 items-center justify-end gap-4">
        <SearchBar />
        {currentTrack && (
          <button
            onClick={handleOpenInBrave}
            title="Open current track in Brave (uses Brave Shields)"
            className="hidden items-center gap-1.5 rounded-full border border-emerald-500/25 bg-emerald-500/10 px-3 py-1.5 text-xs font-medium text-emerald-300 transition hover:border-emerald-500/40 hover:bg-emerald-500/20 sm:flex"
          >
            <span>Open in Brave</span>
            <ExternalLink className="h-3.5 w-3.5" />
          </button>
        )}
      </div>
    </header>
  );
}
