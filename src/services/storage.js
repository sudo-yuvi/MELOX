const KEYS = {
  USER: 'melox_user_v1',
  FAVOURITES: 'melox_favourites_v1',
  PLAYLISTS: 'melox_playlists_v1',
  HISTORY: 'melox_history_v1',
  SETTINGS: 'melox_settings_v1',
};

const DEFAULT_SETTINGS = {
  theme: 'dark',
  displayName: '',
  age: '',
  preferredLanguages: ['Hindi'],
  learnedLanguages: [],
  recentQueries: [],
  onboardingComplete: false,
};

function readJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    const parsed = JSON.parse(raw);
    if (Array.isArray(fallback)) {
      return Array.isArray(parsed) ? parsed : fallback;
    }
    return parsed && typeof parsed === 'object' ? parsed : fallback;
  } catch {
    return fallback;
  }
}

function writeJson(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors in fallback local storage
  }
}

export const storage = {
  getUser() {
    return readJson(KEYS.USER, null);
  },
  saveUser(user) {
    if (!user) {
      localStorage.removeItem(KEYS.USER);
    } else {
      writeJson(KEYS.USER, user);
    }
  },

  getFavourites() {
    return readJson(KEYS.FAVOURITES, []);
  },
  saveFavourites(items) {
    writeJson(KEYS.FAVOURITES, items);
  },

  getPlaylists() {
    return readJson(KEYS.PLAYLISTS, []);
  },
  savePlaylists(playlists) {
    writeJson(KEYS.PLAYLISTS, playlists);
  },

  getHistory() {
    return readJson(KEYS.HISTORY, []);
  },
  saveHistory(items) {
    writeJson(KEYS.HISTORY, items);
  },

  getSettings() {
    return { ...DEFAULT_SETTINGS, ...readJson(KEYS.SETTINGS, {}) };
  },
  saveSettings(settings) {
    writeJson(KEYS.SETTINGS, settings);
  },

  clearAll() {
    localStorage.removeItem(KEYS.FAVOURITES);
    localStorage.removeItem(KEYS.PLAYLISTS);
    localStorage.removeItem(KEYS.HISTORY);
  },
};
