import React, { useState } from 'react';
import { ArrowRight, Check, Disc3, Music2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { MUSIC_LANGUAGES } from '../services/youtube';

export default function Onboarding() {
  const { user, settings, updateSettings } = usePlayer();
  const [name, setName] = useState(settings.displayName || user?.name || '');
  const [age, setAge] = useState(settings.age || '');
  const [languages, setLanguages] = useState(
    Array.isArray(settings.preferredLanguages) && settings.preferredLanguages.length > 0
      ? settings.preferredLanguages
      : ['Hindi']
  );

  const toggleLanguage = (lang) => {
    if (lang === 'All') {
      setLanguages(['All']);
      return;
    }
    const withoutAll = languages.filter((item) => item !== 'All');
    const exists = withoutAll.includes(lang);
    const next = exists ? withoutAll.filter((item) => item !== lang) : [...withoutAll, lang];
    setLanguages(next.length > 0 ? next : ['All']);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    updateSettings({
      displayName: name.trim() || user?.name || '',
      age: age.trim(),
      preferredLanguages: languages,
      onboardingComplete: true,
    });
  };

  return (
    <div className="relative flex h-screen w-screen items-center justify-center overflow-hidden bg-[#09090b] p-6 text-zinc-100">
      <div className="pointer-events-none absolute -top-32 left-1/4 h-96 w-96 rounded-full bg-emerald-500/15 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-32 right-1/4 h-96 w-96 rounded-full bg-teal-500/10 blur-3xl" />

      <form
        onSubmit={handleSubmit}
        className="relative w-full max-w-lg space-y-6 rounded-3xl border border-white/10 bg-[#0d0d11]/95 p-8 shadow-2xl backdrop-blur-xl"
      >
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-gradient-to-br from-emerald-400 to-teal-600 text-zinc-950 shadow-lg shadow-emerald-500/20">
            <Disc3 className="h-6 w-6" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-white">Personalize your MELOX</h1>
            <p className="text-xs text-zinc-400">
              Tell us a bit about you to tailor your music suggestions.
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <label className="block space-y-1.5">
            <span className="text-xs font-medium text-zinc-400">Name</span>
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Your name"
              className="w-full rounded-xl border border-white/10 bg-zinc-950 px-3.5 py-2.5 text-sm text-white placeholder-zinc-600 focus:border-emerald-500 focus:outline-none"
            />
          </label>

          <label className="block space-y-1.5">
            <span className="text-xs font-medium text-zinc-400">Age</span>
            <input
              type="number"
              required
              min={5}
              max={120}
              value={age}
              onChange={(e) => setAge(e.target.value)}
              placeholder="e.g. 21"
              className="w-full rounded-xl border border-white/10 bg-zinc-950 px-3.5 py-2.5 text-sm text-white placeholder-zinc-600 focus:border-emerald-500 focus:outline-none"
            />
          </label>
        </div>

        <div className="space-y-2.5">
          <div className="flex items-center gap-2 text-xs font-medium text-zinc-300">
            <Music2 className="h-4 w-4 text-emerald-400" />
            <span>Select Music Language Preferences</span>
          </div>

          <div className="flex flex-wrap gap-2">
            {MUSIC_LANGUAGES.map((lang) => {
              const isSelected = languages.includes(lang);
              return (
                <button
                  key={lang}
                  type="button"
                  onClick={() => toggleLanguage(lang)}
                  className={`inline-flex items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-xs font-medium transition ${
                    isSelected
                      ? 'border-emerald-400/50 bg-emerald-500/20 text-emerald-200'
                      : 'border-white/10 bg-zinc-950 text-zinc-300 hover:border-white/25 hover:text-white'
                  }`}
                >
                  {isSelected && <Check className="h-3.5 w-3.5 text-emerald-400" />}
                  <span>{lang}</span>
                </button>
              );
            })}
          </div>
        </div>

        <button
          type="submit"
          className="flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-500 px-5 py-3 text-sm font-semibold text-zinc-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400"
        >
          <span>Start Listening</span>
          <ArrowRight className="h-4 w-4" />
        </button>
      </form>
    </div>
  );
}
