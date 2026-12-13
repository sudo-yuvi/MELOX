import React, { useState } from 'react';
import {
  Disc3,
  Heart,
  History,
  Home,
  Library,
  ListMusic,
  LogOut,
  Plus,
  Search,
  Settings,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function Sidebar() {
  const { user, logout, activePage, selectedPlaylistId, navigate, playlists, createPlaylist } =
    usePlayer();
  const [isCreating, setIsCreating] = useState(false);
  const [newName, setNewName] = useState('');

  const navItems = [
    { id: 'home', label: 'Home', icon: Home },
    { id: 'search', label: 'Search', icon: Search },
    { id: 'library', label: 'Your Library', icon: Library },
    { id: 'history', label: 'History', icon: History },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];

  const handleCreate = (e) => {
    e.preventDefault();
    if (!newName.trim()) return;
    const created = createPlaylist(newName);
    setNewName('');
    setIsCreating(false);
    if (created) {
      navigate('playlist', created.id);
    }
  };

  return (
    <aside className="hidden h-full w-64 shrink-0 flex-col border-r border-white/10 bg-[#0d0d11] p-4 md:flex">
      <div className="mb-6 flex items-center gap-3 px-2">
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-emerald-400 to-teal-600 text-zinc-950 shadow-lg shadow-emerald-500/20">
          <Disc3 className="h-5 w-5" />
        </div>
        <div>
          <h1 className="text-lg font-bold tracking-tight text-white">MELOX</h1>
          <p className="text-[11px] font-medium uppercase tracking-wider text-zinc-400">
            Desktop Player
          </p>
        </div>
      </div>

      <nav className="space-y-1">
        {navItems.map((item) => {
          const Icon = item.icon;
          const isActive = activePage === item.id;
          return (
            <button
              key={item.id}
              onClick={() => navigate(item.id)}
              className={`flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition ${
                isActive
                  ? 'bg-white/10 text-white'
                  : 'text-zinc-400 hover:bg-white/5 hover:text-zinc-200'
              }`}
            >
              <Icon className={`h-4 w-4 ${isActive ? 'text-emerald-400' : ''}`} />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      <div className="mt-6 flex items-center justify-between px-2">
        <span className="text-xs font-semibold uppercase tracking-wider text-zinc-500">
          Playlists
        </span>
        <button
          onClick={() => setIsCreating((prev) => !prev)}
          title="New playlist"
          className="rounded-md p-1 text-zinc-400 transition hover:bg-white/10 hover:text-white"
        >
          <Plus className="h-4 w-4" />
        </button>
      </div>

      {isCreating && (
        <form onSubmit={handleCreate} className="mt-2 px-1">
          <input
            type="text"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Playlist name..."
            autoFocus
            className="w-full rounded-lg border border-white/15 bg-zinc-900 px-3 py-1.5 text-sm text-white placeholder-zinc-500 focus:border-emerald-500 focus:outline-none"
          />
        </form>
      )}

      <div className="mt-2 flex-1 space-y-1 overflow-y-auto pr-1">
        <button
          onClick={() => navigate('library')}
          className={`flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm transition ${
            activePage === 'library'
              ? 'bg-emerald-500/10 text-emerald-300'
              : 'text-zinc-400 hover:bg-white/5 hover:text-zinc-200'
          }`}
        >
          <Heart className="h-4 w-4 text-emerald-400" />
          <span className="truncate">Liked Songs</span>
        </button>

        {playlists.map((pl) => {
          const isSelected = activePage === 'playlist' && selectedPlaylistId === pl.id;
          return (
            <button
              key={pl.id}
              onClick={() => navigate('playlist', pl.id)}
              className={`flex w-full items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm transition ${
                isSelected
                  ? 'bg-white/10 text-white'
                  : 'text-zinc-400 hover:bg-white/5 hover:text-zinc-200'
              }`}
            >
              <span className="flex items-center gap-3 truncate">
                <ListMusic className="h-4 w-4 shrink-0" />
                <span className="truncate">{pl.name}</span>
              </span>
              <span className="text-xs text-zinc-500">{pl.items.length}</span>
            </button>
          );
        })}
      </div>

      {user && (
        <div className="mt-3 flex items-center justify-between gap-2 rounded-xl border border-white/10 bg-white/5 p-2.5">
          <div className="flex min-w-0 items-center gap-2.5">
            {user.picture ? (
              <img
                src={user.picture}
                alt={user.name}
                className="h-8 w-8 shrink-0 rounded-full object-cover"
              />
            ) : (
              <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-emerald-500/20 text-xs font-bold text-emerald-300">
                {(user.name || 'U')[0].toUpperCase()}
              </div>
            )}
            <div className="min-w-0">
              <p className="truncate text-xs font-semibold text-white">{user.name}</p>
              <p className="truncate text-[11px] text-zinc-400">{user.email}</p>
            </div>
          </div>

          <button
            onClick={logout}
            title="Sign out"
            aria-label="Sign out"
            className="shrink-0 rounded-lg p-1.5 text-zinc-400 transition hover:bg-red-500/10 hover:text-red-400"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      )}
    </aside>
  );
}
