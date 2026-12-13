const YOUTUBE_API_BASE = 'https://www.googleapis.com/youtube/v3';
const SEARCH_CACHE = new Map();
const HOME_CACHE_KEY = 'melox_home_discovery_cache_v1';
const HOME_CACHE_TTL_MS = 30 * 60 * 1000; // 30 minutes
const DAILY_SEARCH_LIMIT = 10;

const INDIAN_LANGUAGES = new Set([
  'Hindi',
  'Punjabi',
  'Haryanvi',
  'Bhojpuri',
  'Tamil',
  'Telugu',
  'Malayalam',
  'Kannada',
  'Marathi',
  'Bengali',
  'Gujarati',
  'Odia',
  'Assamese',
  'Rajasthani',
  'Urdu',
  'Kashmiri',
  'Konkani',
  'Maithili',
  'Manipuri',
  'Nepali',
  'Dogri',
  'Sindhi',
  'Sanskrit',
  'Santhali',
]);

function getTodayKey() {
  return new Date().toISOString().slice(0, 10);
}

export function getDailySearchUsage(userId = 'guest') {
  const key = `melox_daily_search_v1_${userId || 'guest'}`;
  const today = getTodayKey();
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return { count: 0, remaining: DAILY_SEARCH_LIMIT, limit: DAILY_SEARCH_LIMIT };
    const parsed = JSON.parse(raw);
    if (parsed?.date !== today) {
      return { count: 0, remaining: DAILY_SEARCH_LIMIT, limit: DAILY_SEARCH_LIMIT };
    }
    const count = Math.max(0, Number(parsed.count) || 0);
    return {
      count,
      remaining: Math.max(0, DAILY_SEARCH_LIMIT - count),
      limit: DAILY_SEARCH_LIMIT,
    };
  } catch {
    return { count: 0, remaining: DAILY_SEARCH_LIMIT, limit: DAILY_SEARCH_LIMIT };
  }
}

function incrementDailySearchUsage(userId = 'guest') {
  const key = `melox_daily_search_v1_${userId || 'guest'}`;
  const today = getTodayKey();
  const current = getDailySearchUsage(userId);
  const nextCount = current.count + 1;
  try {
    localStorage.setItem(key, JSON.stringify({ date: today, count: nextCount }));
  } catch {
    // Ignore storage errors
  }
  return {
    count: nextCount,
    remaining: Math.max(0, DAILY_SEARCH_LIMIT - nextCount),
    limit: DAILY_SEARCH_LIMIT,
  };
}

export const MUSIC_LANGUAGES = [
  'All',
  'Hindi',
  'English',
  'Punjabi',
  'Haryanvi',
  'Bhojpuri',
  'Tamil',
  'Telugu',
  'Malayalam',
  'Kannada',
  'Marathi',
  'Bengali',
  'Gujarati',
  'Odia',
  'Assamese',
  'Rajasthani',
  'Urdu',
  'Kashmiri',
  'Konkani',
  'Maithili',
  'Manipuri',
  'Nepali',
  'Dogri',
  'Sindhi',
  'Sanskrit',
  'Santhali',
  'Japanese',
  'Korean',
  'Spanish',
  'French',
  'German',
  'Portuguese',
  'Italian',
  'Arabic',
  'Turkish',
  'Persian',
  'Russian',
  'Ukrainian',
  'Chinese',
  'Mandarin',
  'Cantonese',
  'Indonesian',
  'Malay',
  'Thai',
  'Vietnamese',
  'Filipino',
  'Dutch',
  'Polish',
  'Swedish',
  'Norwegian',
  'Danish',
  'Finnish',
  'Greek',
  'Hebrew',
  'Swahili',
  'Yoruba',
  'Zulu',
  'Amharic',
  'Czech',
  'Romanian',
  'Hungarian',
  'Vietnamese',
  'Sinhala',
];

const LANGUAGE_KEYWORDS = {
  Hindi: ['hindi', 'bollywood', 'arijit', 'shreya ghoshal', 'jubin', 't-series', 'pritam', 'atif'],
  English: ['english', 'pop', 'billie', 'weeknd', 'taylor swift', 'ed sheeran', 'eminem', 'justin'],
  Punjabi: ['punjabi', 'sidhu', 'diljit', 'aujla', 'ap dhillon', 'shinda', 'parmish', 'babbu'],
  Haryanvi: ['haryanvi', 'sapna', 'masoom sharma', 'renuka panwar', 'khasaa', 'dhanda nyoliwala'],
  Bhojpuri: ['bhojpuri', 'pawan singh', 'khesari', 'neelkamal', 'shilpi raj'],
  Tamil: ['tamil', 'kollywood', 'anirudh', 'yuvan', 'ar rahman tamil'],
  Telugu: ['telugu', 'tollywood', 'thaman', 'devi sri prasad', 'sid sriram telugu'],
  Malayalam: ['malayalam', 'mollywood', 'vineeth sreenivasan', 'hesam abdul wahab'],
  Kannada: ['kannada', 'sandalwood', 'sanjith hegde', 'vijay prakash'],
  Marathi: ['marathi', 'ajay atul', 'zingaat', 'sairat'],
  Bengali: ['bengali', 'bangla', 'anupam roy', 'rabindra sangeet'],
  Gujarati: ['gujarati', 'garba', 'jignesh kaviraj', 'aditya gadhvi'],
  Odia: ['odia', 'oriya', 'humane sagar'],
  Assamese: ['assamese', 'bihu', 'zubeen garg', 'papon assamese'],
  Rajasthani: ['rajasthani', 'marwari', 'mame khan'],
  Urdu: ['urdu', 'ghazal', 'qawwali', 'rahat fateh', 'coke studio'],
  Kashmiri: ['kashmiri', 'rouf'],
  Konkani: ['konkani', 'goan'],
  Maithili: ['maithili', 'maithili thakur'],
  Manipuri: ['manipuri', 'meitei'],
  Nepali: ['nepali', 'sajjan raj vaidya'],
  Dogri: ['dogri'],
  Sindhi: ['sindhi'],
  Sanskrit: ['sanskrit', 'stotra', 'bhajan'],
  Santhali: ['santhali', 'santali'],
  Japanese: ['japanese', 'j-pop', 'jpop', 'anime ost', 'yoasobi', 'kenshi yonezu'],
  Korean: ['korean', 'k-pop', 'kpop', 'bts', 'blackpink', 'newjeans', 'stray kids'],
  Spanish: ['spanish', 'reggaeton', 'bad bunny', 'latin', 'shakira'],
  French: ['french', 'stromae', 'indila', 'chanson'],
  Arabic: ['arabic', 'habibi', 'amr diab'],
  Turkish: ['turkish', 'tarkan'],
  Portuguese: ['portuguese', 'brazilian', 'funk brasil', 'anitta'],
  Russian: ['russian', 'miyagi'],
  German: ['german', 'deutschrap'],
  Italian: ['italian', 'italiano'],
};

function getLanguageQuery(lang) {
  if (lang === 'Hindi') return 'latest hindi bollywood hit songs';
  if (lang === 'English') return 'top english pop hit songs';
  return `latest ${lang.toLowerCase()} hit songs`;
}

export function detectLanguagesFromText(text = '') {
  const lower = text.toLowerCase();
  const matched = [];
  for (const [lang, keywords] of Object.entries(LANGUAGE_KEYWORDS)) {
    if (keywords.some((kw) => lower.includes(kw))) {
      matched.push(lang);
    }
  }
  return matched;
}

function decodeHtml(text = '') {
  const txt = document.createElement('textarea');
  txt.innerHTML = text;
  return txt.value;
}

function parseIsoDuration(iso = '') {
  const match = iso.match(/PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?/);
  if (!match) return '';
  const hours = Number(match[1] || 0);
  const minutes = Number(match[2] || 0);
  const seconds = Number(match[3] || 0);
  const paddedSecs = String(seconds).padStart(2, '0');
  if (hours > 0) {
    return `${hours}:${String(minutes).padStart(2, '0')}:${paddedSecs}`;
  }
  return `${minutes}:${paddedSecs}`;
}

export function hasYouTubeApiKey() {
  const key = import.meta.env.VITE_YOUTUBE_API_KEY;
  return Boolean(key && key.trim() && key !== 'your_youtube_data_api_key_here');
}

export async function searchYouTubeTracks(
  query,
  signal,
  maxResults = 18,
  { userId = null, enforceLimit = false, regionCode = '' } = {}
) {
  const apiKey = import.meta.env.VITE_YOUTUBE_API_KEY;
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const trimmed = query.trim();
  if (!trimmed) return [];

  const cacheKey = `${trimmed.toLowerCase()}::${maxResults}::${regionCode}`;
  if (SEARCH_CACHE.has(cacheKey)) {
    return SEARCH_CACHE.get(cacheKey);
  }

  if (enforceLimit) {
    const usage = getDailySearchUsage(userId);
    if (usage.remaining <= 0) {
      throw new Error('DAILY_SEARCH_LIMIT_REACHED');
    }
  }

  const searchParams = new URLSearchParams({
    part: 'snippet',
    type: 'video',
    videoEmbeddable: 'true',
    maxResults: String(maxResults),
    q: trimmed,
    key: apiKey,
  });
  if (regionCode) {
    searchParams.set('regionCode', regionCode);
  }

  const searchRes = await fetch(`${YOUTUBE_API_BASE}/search?${searchParams}`, { signal });
  if (!searchRes.ok) {
    const errBody = await searchRes.json().catch(() => ({}));
    const msg = errBody?.error?.message || `YouTube search failed (${searchRes.status})`;
    throw new Error(msg);
  }

  if (enforceLimit) {
    incrementDailySearchUsage(userId);
  }

  const searchData = await searchRes.json();
  const items = searchData.items || [];
  const videoIds = items.map((item) => item.id?.videoId).filter(Boolean);

  const durationMap = {};
  if (videoIds.length > 0) {
    const detailsParams = new URLSearchParams({
      part: 'contentDetails',
      id: videoIds.join(','),
      key: apiKey,
    });
    const detailsRes = await fetch(`${YOUTUBE_API_BASE}/videos?${detailsParams}`, { signal });
    if (detailsRes.ok) {
      const detailsData = await detailsRes.json();
      for (const video of detailsData.items || []) {
        durationMap[video.id] = parseIsoDuration(video.contentDetails?.duration);
      }
    }
  }

  const mapped = items
    .filter((item) => item.id?.videoId)
    .map((item) => ({
      youtube_video_id: item.id.videoId,
      title: decodeHtml(item.snippet?.title || 'Untitled'),
      channel_title: decodeHtml(item.snippet?.channelTitle || 'YouTube'),
      thumbnail_url:
        item.snippet?.thumbnails?.high?.url ||
        item.snippet?.thumbnails?.medium?.url ||
        `https://i.ytimg.com/vi/${item.id.videoId}/hqdefault.jpg`,
      duration: durationMap[item.id.videoId] || 'YouTube',
    }));

  SEARCH_CACHE.set(cacheKey, mapped);
  return mapped;
}

export async function fetchTrendingMusic(signal, regionCode = 'IN') {
  const apiKey = import.meta.env.VITE_YOUTUBE_API_KEY;
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const params = new URLSearchParams({
    part: 'snippet,contentDetails',
    chart: 'mostPopular',
    videoCategoryId: '10',
    maxResults: '12',
    key: apiKey,
  });
  if (regionCode) {
    params.set('regionCode', regionCode);
  }

  const res = await fetch(`${YOUTUBE_API_BASE}/videos?${params}`, { signal });
  if (!res.ok) {
    const errBody = await res.json().catch(() => ({}));
    const msg = errBody?.error?.message || `YouTube discovery failed (${res.status})`;
    throw new Error(msg);
  }

  const data = await res.json();
  return (data.items || []).map((video) => ({
    youtube_video_id: video.id,
    title: decodeHtml(video.snippet?.title || 'Untitled'),
    channel_title: decodeHtml(video.snippet?.channelTitle || 'YouTube'),
    thumbnail_url:
      video.snippet?.thumbnails?.high?.url ||
      video.snippet?.thumbnails?.medium?.url ||
      `https://i.ytimg.com/vi/${video.id}/hqdefault.jpg`,
    duration: parseIsoDuration(video.contentDetails?.duration) || 'YouTube',
  }));
}

export async function fetchPersonalizedMusic({
  preferredLanguages = [],
  learnedLanguages = [],
  recentQueries = [],
  signal,
  forceRefresh = false,
}) {
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const signature = JSON.stringify({ preferredLanguages, learnedLanguages });
  if (!forceRefresh) {
    try {
      const raw = localStorage.getItem(HOME_CACHE_KEY);
      if (raw) {
        const cached = JSON.parse(raw);
        if (
          cached?.signature === signature &&
          Array.isArray(cached.tracks) &&
          cached.tracks.length > 0 &&
          Date.now() - (cached.timestamp || 0) < HOME_CACHE_TTL_MS
        ) {
          return cached.tracks;
        }
      }
    } catch {
      // Ignore cache read errors
    }
  }

  const hasAll = preferredLanguages.includes('All') || preferredLanguages.length === 0;
  const activeLangs = hasAll
    ? ['Hindi', 'English', 'Punjabi', 'Haryanvi']
    : Array.from(new Set([...preferredLanguages, ...learnedLanguages]));

  const preferIndiaRegion = activeLangs.some((lang) => INDIAN_LANGUAGES.has(lang));
  const regionCode = preferIndiaRegion ? 'IN' : '';

  if (hasAll && learnedLanguages.length === 0 && recentQueries.length === 0) {
    const trending = await fetchTrendingMusic(signal, regionCode);
    try {
      localStorage.setItem(
        HOME_CACHE_KEY,
        JSON.stringify({ signature, timestamp: Date.now(), tracks: trending })
      );
    } catch {
      // Ignore cache write errors
    }
    return trending;
  }

  const queries = activeLangs
    .filter((lang) => lang !== 'All')
    .map((lang) => getLanguageQuery(lang))
    .slice(0, 2);

  if (recentQueries.length > 0 && queries.length < 2) {
    queries.push(`${recentQueries[0]} song`);
  }

  if (queries.length === 0) {
    return fetchTrendingMusic(signal, regionCode);
  }

  const perQuery = Math.max(6, Math.floor(12 / queries.length));
  const batches = await Promise.all(
    queries.map((q) =>
      searchYouTubeTracks(q, signal, perQuery, { regionCode }).catch(() => [])
    )
  );

  const seen = new Set();
  const merged = [];
  for (const list of batches) {
    for (const track of list) {
      if (!seen.has(track.youtube_video_id)) {
        seen.add(track.youtube_video_id);
        merged.push(track);
      }
    }
  }

  if (merged.length > 0) {
    try {
      localStorage.setItem(
        HOME_CACHE_KEY,
        JSON.stringify({ signature, timestamp: Date.now(), tracks: merged })
      );
    } catch {
      // Ignore cache write errors
    }
    return merged;
  }

  return fetchTrendingMusic(signal, regionCode);
}
