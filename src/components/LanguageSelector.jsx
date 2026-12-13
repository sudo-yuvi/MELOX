import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Check, ChevronDown, Plus, Search, X } from 'lucide-react';
import { MUSIC_LANGUAGES } from '../services/youtube';

function isSubsequenceMatch(query, target) {
  let qi = 0;
  for (let ti = 0; ti < target.length && qi < query.length; ti++) {
    if (query[qi] === target[ti]) qi++;
  }
  return qi === query.length;
}

export default function LanguageSelector({
  selected = ['Hindi'],
  onChange,
  defaultOpen = false,
}) {
  const [open, setOpen] = useState(defaultOpen);
  const [filterText, setFilterText] = useState('');
  const wrapperRef = useRef(null);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [open]);

  const allOptions = useMemo(() => {
    return Array.from(new Set([...MUSIC_LANGUAGES, ...selected]));
  }, [selected]);

  const filteredLanguages = useMemo(() => {
    const q = filterText.trim().toLowerCase();
    if (!q) return allOptions;
    const direct = allOptions.filter((lang) => lang.toLowerCase().includes(q));
    if (direct.length > 0) return direct;
    return allOptions.filter((lang) => isSubsequenceMatch(q, lang.toLowerCase()));
  }, [filterText, allOptions]);

  const toggleLanguage = (lang) => {
    if (lang === 'All') {
      onChange(['All']);
      return;
    }
    const withoutAll = selected.filter((item) => item !== 'All');
    const exists = withoutAll.includes(lang);
    const next = exists ? withoutAll.filter((item) => item !== lang) : [...withoutAll, lang];
    onChange(next.length > 0 ? next : ['All']);
  };

  const removeLanguage = (lang) => {
    const next = selected.filter((item) => item !== lang);
    onChange(next.length > 0 ? next : ['All']);
  };

  const addCustomLanguage = () => {
    const trimmed = filterText.trim();
    if (!trimmed) return;
    const formatted = trimmed.charAt(0).toUpperCase() + trimmed.slice(1);
    const withoutAll = selected.filter((item) => item !== 'All');
    if (!withoutAll.includes(formatted)) {
      onChange([...withoutAll, formatted]);
    }
    setFilterText('');
  };

  return (
    <div ref={wrapperRef} className="relative space-y-3">
      {/* Selected languages only */}
      <div className="flex flex-wrap items-center gap-2">
        {selected.map((lang) => (
          <span
            key={lang}
            className="inline-flex items-center gap-1.5 rounded-full border border-emerald-400/40 bg-emerald-500/15 px-3 py-1.5 text-xs font-medium text-emerald-200"
          >
            <Check className="h-3.5 w-3.5 text-emerald-400" />
            <span>{lang}</span>
            {!(selected.length === 1 && lang === 'All') && (
              <button
                type="button"
                onClick={() => removeLanguage(lang)}
                aria-label={`Remove ${lang}`}
                className="ml-0.5 rounded-full p-0.5 text-emerald-300/70 transition hover:bg-emerald-500/20 hover:text-white"
              >
                <X className="h-3 w-3" />
              </button>
            )}
          </span>
        ))}

        <button
          type="button"
          onClick={() => setOpen((prev) => !prev)}
          className="inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-white/5 px-3.5 py-1.5 text-xs font-medium text-zinc-200 transition hover:border-emerald-400/40 hover:bg-white/10 hover:text-white"
        >
          <Plus className="h-3.5 w-3.5 text-emerald-400" />
          <span>{open ? 'Done' : 'Add / Edit Languages'}</span>
          <ChevronDown
            className={`h-3.5 w-3.5 text-zinc-400 transition-transform ${open ? 'rotate-180' : ''}`}
          />
        </button>
      </div>

      {/* Selection Popup */}
      {open && (
        <div className="z-30 space-y-3 rounded-2xl border border-white/15 bg-zinc-950/95 p-4 shadow-2xl backdrop-blur-xl">
          <div className="relative">
            <Search className="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-zinc-500" />
            <input
              type="text"
              value={filterText}
              onChange={(e) => setFilterText(e.target.value)}
              placeholder="Search any world language (e.g. Japanese, Korean, Spanish, Tamil...)"
              autoFocus
              className="w-full rounded-xl border border-white/10 bg-zinc-900 py-2 pr-8 pl-9 text-xs text-white placeholder-zinc-500 transition focus:border-emerald-500 focus:outline-none"
            />
            {filterText && (
              <button
                type="button"
                onClick={() => setFilterText('')}
                aria-label="Clear language filter"
                className="absolute top-1/2 right-2.5 -translate-y-1/2 rounded-full p-0.5 text-zinc-400 hover:bg-white/10 hover:text-white"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          {filteredLanguages.length === 0 ? (
            <div className="flex flex-col items-center gap-2 py-3 text-center">
              <p className="text-xs text-zinc-500">
                No preset language matching &ldquo;{filterText}&rdquo;
              </p>
              <button
                type="button"
                onClick={addCustomLanguage}
                className="inline-flex items-center gap-1.5 rounded-full border border-emerald-400/40 bg-emerald-500/15 px-3 py-1 text-xs font-medium text-emerald-300 hover:bg-emerald-500/25"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>Add &ldquo;{filterText.trim()}&rdquo;</span>
              </button>
            </div>
          ) : (
            <div className="flex max-h-44 flex-wrap gap-2 overflow-y-auto pr-1">
              {filteredLanguages.map((lang) => {
                const isSelected = selected.includes(lang);
                return (
                  <button
                    key={lang}
                    type="button"
                    onClick={() => toggleLanguage(lang)}
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium transition ${
                      isSelected
                        ? 'border-emerald-400/50 bg-emerald-500/20 text-emerald-200'
                        : 'border-white/10 bg-zinc-900 text-zinc-300 hover:border-white/25 hover:text-white'
                    }`}
                  >
                    {isSelected && <Check className="h-3 w-3 text-emerald-400" />}
                    <span>{lang}</span>
                  </button>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
