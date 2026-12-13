import React, { useState } from 'react';
import { Globe, Search, ShieldCheck, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function Settings() {
  const { settings, updateSettings, clearLibraryData } = usePlayer();
  const [braveStatus, setBraveStatus] = useState('');

  const handleDetectBrave = async () => {
    if (!window.melox?.detectBrave) {
      setBraveStatus('Brave auto-detection runs inside the Electron desktop app.');
      return;
    }
    const res = await window.melox.detectBrave(settings.bravePath);
    if (res.found) {
      updateSettings({ bravePath: res.path });
      setBraveStatus(`Detected Brave at: ${res.path}`);
    } else {
      setBraveStatus('Brave not found in default Windows locations. Enter the path manually.');
    }
  };

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-xl font-bold text-white">Settings</h1>
        <p className="text-sm text-zinc-400">Manage MELOX appearance, browser handoff, and data.</p>
      </div>

      <section className="space-y-4 rounded-2xl border border-white/10 bg-zinc-900/50 p-5">
        <div className="flex items-center gap-2 text-sm font-semibold text-white">
          <Globe className="h-4 w-4 text-emerald-400" />
          <span>Optional Brave Browser Integration</span>
        </div>

        <label className="block space-y-1.5">
          <span className="text-xs font-medium text-zinc-400">Brave Executable Path</span>
          <div className="flex gap-2">
            <input
              type="text"
              value={settings.bravePath}
              onChange={(e) => updateSettings({ bravePath: e.target.value })}
              placeholder="C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe"
              className="w-full rounded-lg border border-white/10 bg-zinc-950 px-3 py-2 text-sm text-white placeholder-zinc-600 focus:border-emerald-500 focus:outline-none"
            />
            <button
              type="button"
              onClick={handleDetectBrave}
              className="flex shrink-0 items-center gap-1.5 rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-xs font-medium text-zinc-200 transition hover:bg-white/10"
            >
              <Search className="h-3.5 w-3.5" />
              <span>Detect</span>
            </button>
          </div>
          {braveStatus && <p className="text-xs text-emerald-400">{braveStatus}</p>}
        </label>

        <label className="flex cursor-pointer items-center justify-between gap-4 rounded-xl border border-white/5 bg-zinc-950/60 p-3">
          <div>
            <p className="text-sm font-medium text-white">Auto-open tracks in Brave when played</p>
            <p className="text-xs text-zinc-400">
              Launches YouTube in Brave instead of the embedded player (Brave Shields is managed by
              Brave; ad-free playback is not guaranteed).
            </p>
          </div>
          <input
            type="checkbox"
            checked={settings.preferBraveHandoff}
            onChange={(e) => updateSettings({ preferBraveHandoff: e.target.checked })}
            className="h-4 w-4 accent-emerald-500"
          />
        </label>
      </section>

      <section className="space-y-3 rounded-2xl border border-white/10 bg-zinc-900/50 p-5">
        <div className="flex items-center gap-2 text-sm font-semibold text-white">
          <ShieldCheck className="h-4 w-4 text-emerald-400" />
          <span>Policy &amp; Local Storage</span>
        </div>
        <p className="text-xs leading-relaxed text-zinc-400">
          MELOX uses official YouTube playback and stores only your playlists, favourites, and
          listening history locally on your device.
        </p>

        <button
          onClick={clearLibraryData}
          className="inline-flex items-center gap-2 rounded-lg border border-red-500/25 bg-red-500/10 px-4 py-2 text-xs font-semibold text-red-300 transition hover:bg-red-500/20"
        >
          <Trash2 className="h-3.5 w-3.5" />
          <span>Clear Local Library &amp; History</span>
        </button>
      </section>
    </div>
  );
}
