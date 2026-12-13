import React, { useEffect, useState } from 'react';
import { PlayerProvider, usePlayer } from './context/PlayerContext';
import Sidebar from './components/Sidebar';
import Topbar from './components/Topbar';
import PlayerBar from './components/PlayerBar';
import MobileNav from './components/MobileNav';
import YouTubeEmbed from './components/YouTubeEmbed';
import Home from './pages/Home';
import Search from './pages/Search';
import Library from './pages/Library';
import Playlist from './pages/Playlist';
import History from './pages/History';
import Settings from './pages/Settings';
import Login from './pages/Login';
import Onboarding from './pages/Onboarding';

const APP_VERSION = '0.2.0';

function UpdateBanner() {
  const [updateInfo, setUpdateInfo] = useState(null);

  useEffect(() => {
    const isNativeOrDesktop = Boolean(window.melox || window.Capacitor?.isNativePlatform?.());
    if (!isNativeOrDesktop) return;

    fetch('https://melox-gules.vercel.app/version.json', { cache: 'no-store' })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        const installedVersion = window.MeloxNative?.getVersionName?.() || APP_VERSION;
        if (data?.version && data.version !== installedVersion && data.apkUrl) {
          setUpdateInfo(data);
        }
      })
      .catch(() => {});
  }, []);

  if (!updateInfo) return null;

  return (
    <div className="flex items-center justify-between gap-3 border-b border-emerald-500/30 bg-emerald-500/15 px-4 py-2 text-xs text-emerald-200">
      <span>
        New MELOX update available (v{updateInfo.version})
      </span>
      <a
        href={updateInfo.apkUrl}
        target="_blank"
        rel="noreferrer"
        className="shrink-0 rounded-full bg-emerald-500 px-3 py-1 font-semibold text-zinc-950 hover:bg-emerald-400"
      >
        Update Now
      </a>
    </div>
  );
}

function MainContent() {
  const { user, authLoading, settings, activePage } = usePlayer();

  if (authLoading) {
    return (
      <div className="flex h-screen w-screen items-center justify-center bg-[#09090b] text-sm text-zinc-400">
        Loading MELOX...
      </div>
    );
  }

  if (!user) {
    return <Login />;
  }

  if (!settings.onboardingComplete) {
    return <Onboarding />;
  }

  const renderPage = () => {
    switch (activePage) {
      case 'home':
        return <Home />;
      case 'search':
        return <Search />;
      case 'library':
        return <Library />;
      case 'playlist':
        return <Playlist />;
      case 'history':
        return <History />;
      case 'settings':
        return <Settings />;
      default:
        return <Home />;
    }
  };

  return (
    <div className="flex h-dvh w-screen flex-col overflow-hidden bg-[#09090b] text-zinc-100">
      <UpdateBanner />
      <div className="flex min-h-0 flex-1">
        <Sidebar />
        <div className="flex min-w-0 flex-1 flex-col">
          <Topbar />
          <main className="flex-1 overflow-y-auto p-4 md:p-6">
            {renderPage()}
          </main>
        </div>
      </div>
      <YouTubeEmbed />
      <PlayerBar />
      <MobileNav />
    </div>
  );
}

class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { error: null };
  }

  static getDerivedStateFromError(error) {
    return { error };
  }

  render() {
    if (this.state.error) {
      return (
        <div className="flex h-screen w-screen flex-col items-center justify-center bg-[#09090b] p-6 text-center text-zinc-100">
          <h1 className="text-lg font-bold text-red-400">MELOX encountered a display error</h1>
          <p className="mt-2 max-w-lg text-xs text-zinc-400">
            {this.state.error?.message || String(this.state.error)}
          </p>
          <button
            onClick={() => {
              localStorage.clear();
              window.location.reload();
            }}
            className="mt-4 rounded-lg bg-emerald-500 px-4 py-2 text-xs font-semibold text-zinc-950 hover:bg-emerald-400"
          >
            Reset Local Data &amp; Reload
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}

export default function App() {
  return (
    <ErrorBoundary>
      <PlayerProvider>
        <MainContent />
      </PlayerProvider>
    </ErrorBoundary>
  );
}
