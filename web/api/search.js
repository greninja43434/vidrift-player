// Vercel Serverless Function: /api/search?q=...
// Proxies TMDB (when TMDB_API_KEY is set) and AniList (no key needed) so the
// browser gets search results without exposing the TMDB key.

const TMDB_BASE = 'https://api.themoviedb.org/3/search/multi';
const TMDB_IMAGE_BASE = 'https://image.tmdb.org/t/p';
const ANILIST_ENDPOINT = 'https://graphql.anilist.co';
const USER_AGENT = 'VidRiftWeb/1.0';
const TIMEOUT_MS = 8000;
const TMDB_LIMIT = 12;
const ANILIST_LIMIT = 10;

const ANILIST_QUERY = `
  query ($search: String) {
    Page(page: 1, perPage: 12) {
      media(search: $search, type: ANIME, sort: SEARCH_MATCH) {
        id
        title { romaji english native }
        seasonYear
        format
        isAdult
        coverImage { large }
        bannerImage
      }
    }
  }
`;

function tmdbImageUrl(path, size) {
  if (typeof path !== 'string' || !path.startsWith('/')) return null;
  return `${TMDB_IMAGE_BASE}/${size}${path}`;
}

async function fetchJson(url, options) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(url, {
      ...options,
      signal: controller.signal,
      headers: {
        Accept: 'application/json',
        'User-Agent': USER_AGENT,
        ...(options && options.headers ? options.headers : {})
      }
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function fetchTmdb(query, apiKey) {
  const isV3 = /^[0-9a-fA-F]{32}$/.test(apiKey);
  const url = `${TMDB_BASE}?query=${encodeURIComponent(query)}&include_adult=false&language=en-US&page=1` +
    (isV3 ? `&api_key=${encodeURIComponent(apiKey)}` : '');
  const headers = isV3 ? {} : { Authorization: `Bearer ${apiKey}` };
  const json = await fetchJson(url, { headers });
  const results = Array.isArray(json.results) ? json.results : [];
  const items = [];
  for (const row of results) {
    if (items.length >= TMDB_LIMIT) break;
    const mediaType = String(row.media_type || '').toLowerCase();
    if (mediaType !== 'movie' && mediaType !== 'tv') continue;
    const id = Number(row.id);
    if (!Number.isFinite(id) || id <= 0) continue;
    const title = String(mediaType === 'movie' ? row.title : row.name || '').trim();
    if (!title) continue;
    const date = String(mediaType === 'movie' ? row.release_date : row.first_air_date || '');
    const year = Number(date.slice(0, 4));
    const imageUrl = tmdbImageUrl(row.backdrop_path, 'w780') || tmdbImageUrl(row.poster_path, 'w500');
    const kindLabel = mediaType === 'movie' ? 'Film' : 'Series';
    items.push({
      title,
      meta: year > 1800 ? `${kindLabel} · ${year}` : kindLabel,
      imageUrl,
      baseUrl: mediaType === 'movie'
        ? `https://embed.vidrift.net/embed/movie/${id}`
        : `https://embed.vidrift.net/embed/tv/${id}/1/1`,
      subtitle: mediaType === 'movie' ? 'Movie' : 'Season 1 · Episode 1',
      key: mediaType === 'movie' ? `tmdb:${id}` : `tmdb:${id}:1:1`
    });
  }
  return items;
}

async function fetchAniList(query) {
  const json = await fetchJson(ANILIST_ENDPOINT, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json; charset=utf-8' },
    body: JSON.stringify({ query: ANILIST_QUERY, variables: { search: query } })
  });
  const media = json && json.data && json.data.Page && Array.isArray(json.data.Page.media)
    ? json.data.Page.media
    : [];
  const items = [];
  for (const row of media) {
    if (items.length >= ANILIST_LIMIT) break;
    if (row.isAdult) continue;
    const id = Number(row.id);
    if (!Number.isFinite(id) || id <= 0) continue;
    const t = row.title || {};
    const title = String(t.english || t.romaji || t.native || '').trim();
    if (!title) continue;
    const year = Number(row.seasonYear);
    const isMovie = String(row.format || '').toUpperCase() === 'MOVIE';
    const imageUrl = (row.coverImage && row.coverImage.large) || row.bannerImage || null;
    const baseUrl = isMovie
      ? `https://embed.vidrift.net/embed/anilist/${id}`
      : `https://embed.vidrift.net/embed/anilist/${id}/1`;
    let meta;
    if (isMovie && year > 1800) meta = `Anime film · ${year}`;
    else if (isMovie) meta = 'Anime film';
    else if (year > 1800) meta = `Anime · ${year}`;
    else meta = 'Anime';
    items.push({
      title,
      meta,
      imageUrl,
      baseUrl,
      subtitle: isMovie ? 'Anime film' : 'Anime · Episode 1',
      key: `url:${baseUrl}`
    });
  }
  return items;
}

module.exports = async function handler(req, res) {
  const query = String((req.query && req.query.q) || '').trim();
  res.setHeader('Cache-Control', 's-maxage=300, stale-while-revalidate=600');

  if (!query) {
    res.status(200).json({ tmdbItems: [], aniListItems: [], tmdbSucceeded: false, aniListSucceeded: false });
    return;
  }

  const apiKey = String(process.env.TMDB_API_KEY || '').trim();
  const tmdbTask = apiKey
    ? fetchTmdb(query, apiKey).then((items) => ({ ok: true, items }))
      .catch(() => ({ ok: false, items: [] }))
    : Promise.resolve({ ok: false, items: [] });
  const anilistTask = fetchAniList(query).then((items) => ({ ok: true, items }))
    .catch(() => ({ ok: false, items: [] }));

  const [tmdb, aniList] = await Promise.all([tmdbTask, anilistTask]);
  res.status(200).json({
    tmdbItems: tmdb.items,
    aniListItems: aniList.items,
    tmdbSucceeded: tmdb.ok,
    aniListSucceeded: aniList.ok
  });
};
