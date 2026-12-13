export const SAMPLE_TRACKS = [
  {
    youtube_video_id: 'jfKfPfyJRdk',
    title: 'lofi hip hop radio - beats to relax/study to',
    channel_title: 'Lofi Girl',
    duration: 'LIVE',
    thumbnail_url: 'https://i.ytimg.com/vi/jfKfPfyJRdk/hqdefault.jpg',
    category: 'Chill & Focus',
  },
  {
    youtube_video_id: '5qap5aO4i9A',
    title: 'Midnight Synthwave Drive — Retro Chill Mix',
    channel_title: 'MELOX Discovery',
    duration: '4:18',
    thumbnail_url: 'https://i.ytimg.com/vi/5qap5aO4i9A/hqdefault.jpg',
    category: 'Synthwave',
  },
  {
    youtube_video_id: '4xDzrJKXOOY',
    title: 'synthwave radio - chill synth / retro beats',
    channel_title: 'Lofi Girl Synthwave',
    duration: 'LIVE',
    thumbnail_url: 'https://i.ytimg.com/vi/4xDzrJKXOOY/hqdefault.jpg',
    category: 'Synthwave',
  },
  {
    youtube_video_id: 'DWcJFNfaw9c',
    title: 'Deep Focus Ambient Electronic Session',
    channel_title: 'Ambient Waves',
    duration: '6:42',
    thumbnail_url: 'https://i.ytimg.com/vi/DWcJFNfaw9c/hqdefault.jpg',
    category: 'Electronic',
  },
  {
    youtube_video_id: 'rUxyKA_-grg',
    title: 'Late Night Jazz & Rainy Cafe Acoustics',
    channel_title: 'Cafe Vibes',
    duration: '5:12',
    thumbnail_url: 'https://i.ytimg.com/vi/rUxyKA_-grg/hqdefault.jpg',
    category: 'Acoustic',
  },
  {
    youtube_video_id: '7NOSDKb0HlU',
    title: 'Night Coding — Minimal Techno & Beats',
    channel_title: 'Code & Rhythm',
    duration: '3:54',
    thumbnail_url: 'https://i.ytimg.com/vi/7NOSDKb0HlU/hqdefault.jpg',
    category: 'Electronic',
  },
];

export const INITIAL_PLAYLISTS = [
  {
    id: 'pl-focus',
    name: 'Deep Focus',
    created_at: '2026-12-01T10:00:00Z',
    updated_at: '2026-12-01T10:00:00Z',
    items: [SAMPLE_TRACKS[0], SAMPLE_TRACKS[3], SAMPLE_TRACKS[5]],
  },
  {
    id: 'pl-night',
    name: 'Night Drive',
    created_at: '2026-12-05T20:00:00Z',
    updated_at: '2026-12-05T20:00:00Z',
    items: [SAMPLE_TRACKS[1], SAMPLE_TRACKS[2]],
  },
];
