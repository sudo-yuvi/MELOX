import React from 'react';
import { Download, LogOut, Music2, Sparkles, User } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import LanguageSelector from '../components/LanguageSelector';

export default function Settings() {
  const { user, logout, settings, updateSettings } = usePlayer();

  const selectedLanguages = Array.isArray(settings.preferredLanguages)
    ? settings.preferredLanguages
    : ['Hindi'];
  const learnedLanguages = Array.isArray(settings.learnedLanguages)
    ? settings.learnedLanguages
    : [];

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-xl font-bold text-white">Settings</h1>
        <p className="text-sm text-zinc-400">
          Customize your profile and music language preferences.
        </p>
      </div>

      <section className="space-y-4 rounded-2xl border border-white/10 bg-zinc-900/50 p-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-sm font-semibold text-white">
            <User className="h-4 w-4 text-emerald-400" />
            <span>Profile</span>
          </div>
          {user && (
            <button
              type="button"
              onClick={logout}
              className="inline-flex items-center gap-1.5 rounded-lg border border-red-500/20 bg-red-500/10 px-3 py-1.5 text-xs font-medium text-red-300 transition hover:bg-red-500/20"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>Sign Out</span>
            </button>
          )}
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <label className="block space-y-1.5">
            <span className="text-xs font-medium text-zinc-400">Name</span>
            <input
              type="text"
              value={settings.displayName || ''}
              onChange={(e) => updateSettings({ displayName: e.target.value })}
              placeholder={user?.name || 'Enter your name'}
              className="w-full rounded-lg border border-white/10 bg-zinc-950 px-3 py-2 text-sm text-white placeholder-zinc-600 focus:border-emerald-500 focus:outline-none"
            />
          </label>

          <label className="block space-y-1.5">
            <span className="text-xs font-medium text-zinc-400">Age</span>
            <input
              type="number"
              min={5}
              max={120}
              value={settings.age || ''}
              onChange={(e) => updateSettings({ age: e.target.value })}
              placeholder="e.g. 21"
              className="w-full rounded-lg border border-white/10 bg-zinc-950 px-3 py-2 text-sm text-white placeholder-zinc-600 focus:border-emerald-500 focus:outline-none"
            />
          </label>
        </div>
      </section>

      <section className="space-y-4 rounded-2xl border border-white/10 bg-zinc-900/50 p-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-sm font-semibold text-white">
            <Music2 className="h-4 w-4 text-emerald-400" />
            <span>Music Language Preferences</span>
          </div>
          <span className="rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-[11px] font-medium text-emerald-300">
            {selectedLanguages.join(', ')}
          </span>
        </div>
        <p className="text-xs text-zinc-400">
          Home suggestions will show songs in your selected languages, plus any extra languages
          you search and listen to.
        </p>

        <LanguageSelector
          selected={selectedLanguages}
          onChange={(next) => updateSettings({ preferredLanguages: next })}
        />

        {learnedLanguages.length > 0 && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-white/5 bg-zinc-950/60 px-3.5 py-2.5">
            <div className="flex flex-wrap items-center gap-2 text-xs text-zinc-400">
              <Sparkles className="h-3.5 w-3.5 text-emerald-400" />
              <span>Also learned from your listening:</span>
              <span className="font-medium text-emerald-300">
                {learnedLanguages.join(', ')}
              </span>
            </div>
            <button
              type="button"
              onClick={() => updateSettings({ learnedLanguages: [], recentQueries: [] })}
              className="text-xs text-zinc-400 hover:text-white"
            >
              Reset
            </button>
          </div>
        )}
      </section>

      {!window.melox && !window.Capacitor?.isNativePlatform?.() && (
        <section className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-white/10 bg-zinc-900/50 p-5">
          <div>
            <h2 className="text-sm font-semibold text-white">MELOX Android App</h2>
            <p className="text-xs text-zinc-400">
              Download the latest Android APK directly from GitHub Releases.
            </p>
          </div>
          <a
            href="https://github.com/sudo-yuvi/MELOX/releases/latest/download/MELOX.apk"
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-2 rounded-xl bg-emerald-500 px-4 py-2 text-xs font-semibold text-zinc-950 transition hover:bg-emerald-400"
          >
            <Download className="h-3.5 w-3.5" />
            <span>Download APK</span>
          </a>
        </section>
      )}
    </div>
  );
}
