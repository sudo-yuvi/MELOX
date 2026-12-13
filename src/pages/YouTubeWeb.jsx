import React, { useRef, useState } from 'react';
import { ArrowLeft, ArrowRight, ExternalLink, Globe, RotateCw } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

const MODES = {
  ytmusic: {
    label: 'YT Music',
    url: 'https://music.youtube.com/',
  },
  youtube: {
    label: 'YouTube',
    url: 'https://www.youtube.com/',
  },
};

export default function YouTubeWeb() {
  const { settings } = usePlayer();
  const webviewRef = useRef(null);
  const [mode, setMode] = useState('ytmusic');
  const isElectron = Boolean(window.melox);

  const handleModeChange = (nextMode) => {
    setMode(nextMode);
    if (webviewRef.current && typeof webviewRef.current.loadURL === 'function') {
      webviewRef.current.loadURL(MODES[nextMode].url);
    }
  };

  const handleOpenInBrave = () => {
    const currentUrl =
      webviewRef.current && typeof webviewRef.current.getURL === 'function'
        ? webviewRef.current.getURL() || MODES[mode].url
        : MODES[mode].url;

    if (window.melox?.openUrlInBrave) {
      window.melox.openUrlInBrave(currentUrl, settings.bravePath);
    } else {
      window.open(currentUrl, '_blank');
    }
  };

  if (!isElectron) {
    return (
      <div className="flex h-full flex-col items-center justify-center p-6 text-center">
        <Globe className="mb-3 h-10 w-10 text-emerald-400" />
        <h2 className="text-lg font-semibold text-white">YouTube Web runs in the MELOX desktop app</h2>
        <p className="mt-1 max-w-md text-sm text-zinc-400">
          Browsers block embedding full YouTube pages in standard tabs. Use the MELOX Electron
          window or open YouTube directly below.
        </p>
        <div className="mt-4 flex gap-3">
          <a
            href={MODES.ytmusic.url}
            target="_blank"
            rel="noreferrer"
            className="rounded-lg bg-emerald-500 px-4 py-2 text-sm font-semibold text-zinc-950 hover:bg-emerald-400"
          >
            Open YT Music
          </a>
          <a
            href={MODES.youtube.url}
            target="_blank"
            rel="noreferrer"
            className="rounded-lg border border-white/10 bg-white/5 px-4 py-2 text-sm font-medium text-white hover:bg-white/10"
          >
            Open YouTube
          </a>
        </div>
      </div>
    );
  }

  return (
    <div className="flex h-full flex-col">
      <div className="flex items-center justify-between gap-3 border-b border-white/10 bg-zinc-900/70 px-4 py-2">
        <div className="flex items-center gap-1.5">
          <button
            onClick={() => webviewRef.current?.goBack?.()}
            title="Back"
            className="rounded-md p-1.5 text-zinc-400 hover:bg-white/10 hover:text-white"
          >
            <ArrowLeft className="h-4 w-4" />
          </button>
          <button
            onClick={() => webviewRef.current?.goForward?.()}
            title="Forward"
            className="rounded-md p-1.5 text-zinc-400 hover:bg-white/10 hover:text-white"
          >
            <ArrowRight className="h-4 w-4" />
          </button>
          <button
            onClick={() => webviewRef.current?.reload?.()}
            title="Reload"
            className="rounded-md p-1.5 text-zinc-400 hover:bg-white/10 hover:text-white"
          >
            <RotateCw className="h-4 w-4" />
          </button>
        </div>

        <div className="flex items-center gap-1 rounded-lg border border-white/10 bg-zinc-950 p-1">
          {Object.entries(MODES).map(([key, cfg]) => (
            <button
              key={key}
              onClick={() => handleModeChange(key)}
              className={`rounded-md px-3 py-1 text-xs font-medium transition ${
                mode === key
                  ? 'bg-emerald-500 text-zinc-950'
                  : 'text-zinc-400 hover:text-white'
              }`}
            >
              {cfg.label}
            </button>
          ))}
        </div>

        <button
          onClick={handleOpenInBrave}
          className="flex items-center gap-1.5 rounded-lg border border-emerald-500/25 bg-emerald-500/10 px-3 py-1.5 text-xs font-medium text-emerald-300 transition hover:bg-emerald-500/20"
        >
          <span>Open Page in Brave</span>
          <ExternalLink className="h-3.5 w-3.5" />
        </button>
      </div>

      <webview
        ref={webviewRef}
        src={MODES.ytmusic.url}
        className="h-full w-full flex-1 bg-black"
        allowpopups="false"
      />
    </div>
  );
}
