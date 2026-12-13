import React from 'react';
import { Search, X } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function SearchBar() {
  const { searchQuery, setSearchQuery, navigate } = usePlayer();

  const handleSubmit = (e) => {
    e.preventDefault();
    navigate('search');
  };

  return (
    <form onSubmit={handleSubmit} className="relative w-full max-w-sm">
      <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-zinc-400" />
      <input
        type="text"
        value={searchQuery}
        onChange={(e) => {
          setSearchQuery(e.target.value);
          if (e.target.value.trim()) {
            navigate('search');
          }
        }}
        placeholder="Search songs, artists, or videos..."
        className="w-full rounded-full border border-white/10 bg-zinc-900/90 py-2 pr-9 pl-10 text-sm text-white placeholder-zinc-500 transition focus:border-emerald-500/70 focus:bg-zinc-900 focus:outline-none"
      />
      {searchQuery && (
        <button
          type="button"
          onClick={() => setSearchQuery('')}
          aria-label="Clear search"
          className="absolute top-1/2 right-3 -translate-y-1/2 rounded-full p-0.5 text-zinc-400 hover:bg-white/10 hover:text-white"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      )}
    </form>
  );
}
