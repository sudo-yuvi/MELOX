const YOUTUBE_API_BASE = 'https://www.googleapis.com/youtube/v3';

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

export async function searchYouTubeTracks(query, signal) {
  const apiKey = import.meta.env.VITE_YOUTUBE_API_KEY;
  if (!hasYouTubeApiKey()) {
    throw new Error('MISSING_API_KEY');
  }

  const trimmed = query.trim();
  if (!trimmed) return [];

  const searchParams = new URLSearchParams({
    part: 'snippet',
    type: 'video',
    maxResults: '18',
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
