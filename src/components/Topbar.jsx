import React from 'react';
import { ChevronRight } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import SearchBar from './SearchBar';

const PAGE_TITLES = {
  home: 'Home',
  search: 'Search',
  library: 'Your Library',
  playlist: 'Playlist',
  history: 'Recently Played',
  settings: 'Settings',
};

export default function Topbar() {
  const { activePage } = usePlayer();

  return (
    <header className="flex min-h-14 shrink-0 items-center justify-between gap-3 border-b border-white/10 bg-[#0d0d11]/80 px-4 pt-[env(safe-area-inset-top)] backdrop-blur-md md:h-16 md:gap-4 md:px-6">
      <div className="flex shrink-0 items-center gap-2 md:gap-3">
        <span className="hidden text-xs font-medium uppercase tracking-wider text-zinc-500 sm:inline">
          MELOX
        </span>
        <ChevronRight className="hidden h-3.5 w-3.5 text-zinc-600 sm:inline" />
        <h2 className="text-sm font-semibold text-white">
          {PAGE_TITLES[activePage] || 'Discover'}
        </h2>
      </div>

      <div className="flex min-w-0 flex-1 items-center justify-end gap-3">
        <SearchBar />
      </div>
    </header>
  );
}
