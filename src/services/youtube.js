const YOUTUBE_API_BASE = 'https://www.googleapis.com/youtube/v3';

export const MUSIC_LANGUAGES = [
  'Hindi',
  'English',
  'Punjabi',
  'Haryanvi',
  'Bhojpuri',
  'Tamil',
  'Telugu',
  'All',
];

const LANGUAGE_KEYWORDS = {
  Hindi: ['hindi', 'bollywood', 'arijit', 'shreya ghoshal', 'jubin', 't-series', 'pritam', 'atif'],
  English: ['english', 'pop', 'billie', 'weeknd', 'taylor swift', 'ed sheeran', 'eminem', 'justin'],
  Punjabi: ['punjabi', 'sidhu', 'diljit', 'aujla', 'ap dhillon', 'shinda', 'parmish', 'babbu'],
  Haryanvi: ['haryanvi', 'sapna', 'masoom sharma', 'renuka panwar', 'khasaa', 'dhanda nyoliwala'],
  Bhojpuri: ['bhojpuri', 'pawan singh', 'khesari', 'neelkamal', 'shilpi raj'],
  Tamil: ['tamil', 'kollywood', 'anirudh', 'yuvan', 'ar rahman tamil'],
  Telugu: ['telugu', 'tollywood', 'thaman', 'devi sri prasad', 'sid sriram telugu'],
};

const LANGUAGE_QUERIES = {
  Hindi: 'latest hindi bollywood hit songs',
  English: 'top english pop hit songs',
  Punjabi: 'latest punjabi hit songs',
  Haryanvi: 'latest haryanvi hit songs',
  Bhojpuri: 'latest bhojpuri hit songs',
  Tamil: 'latest tamil hit songs',
  Telugu: 'latest telugu hit songs',
};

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

export async function searchYouTubeTracks(query, signal, maxResults = 18) {
  const apiKey = import.meta.env.VITE_YOUTUBE_API_KEY;
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const trimmed = query.trim();
  if (!trimmed) return [];

  const searchParams = new URLSearchParams({
    part: 'snippet',
    type: 'video',
    videoEmbeddable: 'true',
    maxResults: String(maxResults),
    q: trimmed,
    key: apiKey,
  });

  const searchRes = await fetch(`${YOUTUBE_API_BASE}/search?${searchParams}`, { signal });
  if (!searchRes.ok) {
    const errBody = await searchRes.json().catch(() => ({}));
    const msg = errBody?.error?.message || `YouTube search failed (${searchRes.status})`;
    throw new Error(msg);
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

  return items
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
}

export async function fetchTrendingMusic(signal) {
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
}) {
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const hasAll = preferredLanguages.includes('All') || preferredLanguages.length === 0;
  if (hasAll && learnedLanguages.length === 0 && recentQueries.length === 0) {
    return fetchTrendingMusic(signal);
  }

  const activeLangs = hasAll
    ? ['Hindi', 'English', 'Punjabi', 'Haryanvi']
    : Array.from(new Set([...preferredLanguages, ...learnedLanguages]));

  const queries = activeLangs
    .map((lang) => LANGUAGE_QUERIES[lang])
    .filter(Boolean)
    .slice(0, 3);

  if (recentQueries.length > 0 && queries.length < 3) {
    queries.push(`${recentQueries[0]} song`);
  }

  if (queries.length === 0) {
    return fetchTrendingMusic(signal);
  }

  const perQuery = Math.max(4, Math.floor(12 / queries.length));
  const batches = await Promise.all(
    queries.map((q) => searchYouTubeTracks(q, signal, perQuery).catch(() => []))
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

  return merged.length > 0 ? merged : fetchTrendingMusic(signal);
}
