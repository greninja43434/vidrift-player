(function () {
  'use strict';

  var DATA = window.VR_DATA;
  var STORAGE_KEY = 'vidrift_history_v1';
  var MAX_ENTRIES = 20;
  var PLAYER_ORIGINS = ['https://embed.vidrift.net', 'https://embed.vidrift.in'];

  // ---- History (same rules as the Android app) ---------------------------

  function loadHistory() {
    try {
      var raw = localStorage.getItem(STORAGE_KEY);
      var list = raw ? JSON.parse(raw) : [];
      if (!Array.isArray(list)) return [];
      return list.filter(function (e) {
        return e && e.key && e.baseUrl && isFinite(e.currentTime) && e.currentTime >= 0 &&
          isFinite(e.duration) && e.duration > 0;
      }).sort(function (a, b) { return (b.updatedAt || 0) - (a.updatedAt || 0); });
    } catch (err) {
      return [];
    }
  }

  function resumeAt(entry) {
    if (!entry || !isFinite(entry.currentTime) || !isFinite(entry.duration)) return 0;
    if (entry.currentTime < 5 || entry.duration <= 0) return 0;
    return entry.duration - entry.currentTime >= 10 ? entry.currentTime : 0;
  }

  function progressOf(entry) {
    if (!entry || !(entry.duration > 0)) return 0;
    return Math.max(0, Math.min(1, entry.currentTime / entry.duration));
  }

  // ---- Small helpers ------------------------------------------------------

  function formatTime(seconds) {
    var s = Math.max(0, Math.floor(seconds || 0));
    var h = Math.floor(s / 3600);
    var m = Math.floor((s % 3600) / 60);
    var sec = s % 60;
    var two = function (n) { return n < 10 ? '0' + n : '' + n; };
    return h > 0 ? h + ':' + two(m) + ':' + two(sec) : m + ':' + two(sec);
  }

  function remainingLabel(entry) {
    var left = Math.max(0, entry.duration - entry.currentTime);
    if (left >= 3600) return Math.round(left / 3600) + 'h left';
    if (left >= 60) return Math.round(left / 60) + 'm left';
    return Math.max(1, Math.round(left)) + 's left';
  }

  function initialOf(title) {
    return (title || '?').trim().charAt(0).toUpperCase() || '?';
  }

  function findCatalogForUrl(baseUrl) {
    var clean = (baseUrl || '').split('?')[0].replace('embed.vidrift.in', 'embed.vidrift.net');
    for (var i = 0; i < DATA.items.length; i++) {
      if (DATA.items[i].baseUrl.split('?')[0] === clean) return DATA.items[i];
    }
    return null;
  }

  function artFor(entry) {
    if (entry.image) return entry.image;
    var match = findCatalogForUrl(entry.baseUrl);
    if (match) return match.image;
    // Later episodes of a catalog show still use the show's artwork.
    var group = showKeyOf(entry.key, entry.baseUrl);
    for (var i = 0; i < DATA.items.length; i++) {
      var item = DATA.items[i];
      var itemKey = keyForBaseUrl(item.baseUrl);
      if (itemKey && showKeyOf(itemKey, item.baseUrl) === group) return item.image;
    }
    return null;
  }

  function writeHistory(list) {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list.slice(0, MAX_ENTRIES)));
    } catch (err) { /* storage full or blocked */ }
  }

  // All episodes of one show share a group key. Continue Watching shows one
  // card per show: the episode with the latest save.
  function showKeyOf(key, baseUrl) {
    if (window.VRCloud && typeof window.VRCloud.showKey === 'function') {
      return window.VRCloud.showKey(key, baseUrl);
    }
    var k = String(key || '');
    var m = /^tmdb:(\d+)(?::\d+:\d+)?$/.exec(k);
    if (m) return 'tmdb:' + m[1];
    m = /\/embed\/(?:tv|movie)\/(\d+)/.exec(String(baseUrl || ''));
    if (m) return 'tmdb:' + m[1];
    m = /\/embed\/anilist\/(\d+)/.exec(String(baseUrl || ''));
    if (m) return 'anilist:' + m[1];
    return k || String(baseUrl || '').split(/[?#]/)[0];
  }

  // Keep only the newest entry per show.
  function uniqueShows(list) {
    var seen = {};
    var out = [];
    list.slice().sort(function (a, b) { return (b.updatedAt || 0) - (a.updatedAt || 0); })
      .forEach(function (entry) {
        var group = showKeyOf(entry.key, entry.baseUrl);
        if (seen[group]) return;
        seen[group] = true;
        out.push(entry);
      });
    return out;
  }

  function playUrl(target) {
    var params = new URLSearchParams();
    params.set('src', target.baseUrl);
    params.set('title', target.title || 'Untitled');
    params.set('sub', target.subtitle || '');
    if (target.key) params.set('key', target.key);
    if (target.image) params.set('image', target.image);
    if (target.resume && target.resume > 0) params.set('resume', String(Math.floor(target.resume)));
    window.location.href = '/watch.html?' + params.toString();
  }

  function playCatalogItem(item, entry) {
    if (entry && entry.baseUrl) {
      // Resume the last episode watched, not the first one.
      playUrl({
        baseUrl: entry.baseUrl,
        title: item.title,
        subtitle: entry.subtitle || item.subtitle || item.meta,
        key: entry.key,
        image: item.image,
        resume: resumeAt(entry)
      });
      return;
    }
    playUrl({
      baseUrl: item.baseUrl,
      title: item.title,
      subtitle: item.subtitle || item.meta,
      key: keyForBaseUrl(item.baseUrl),
      image: item.image,
      resume: 0
    });
  }

  function entryForItem(history, item) {
    var group = showKeyOf(keyForBaseUrl(item.baseUrl), item.baseUrl);
    var matches = history.filter(function (e) {
      return showKeyOf(e.key, e.baseUrl) === group && resumeAt(e) > 0;
    });
    return matches.length ? matches[0] : null;
  }

  // ---- Embed URL parsing (mirrors the Android EmbedUrlParser) -------------

  function parseId(text) {
    var clean = String(text || '').trim();
    if (!/^[0-9]{1,12}$/.test(clean)) return null;
    var n = Number(clean);
    return n >= 1 && n <= 2000000000 ? n : null;
  }

  function publicBase(path) {
    return 'https://embed.vidrift.net' + path;
  }

  function parseEmbedUrl(raw) {
    var input = String(raw || '').trim();
    if (!input) return { error: 'Paste a Vidrift embed link first.' };
    var candidate = input.indexOf('//') === 0 ? 'https:' + input
      : (input.indexOf('://') === -1 ? 'https://' + input : input);
    var url;
    try { url = new URL(candidate); } catch (err) {
      return { error: 'That does not look like a valid link.' };
    }
    if (url.protocol !== 'https:' && url.protocol !== 'http:') {
      return { error: 'Use an https:// Vidrift embed link.' };
    }
    if (PLAYER_ORIGINS.indexOf(url.origin) === -1) {
      return { error: 'Use an embed.vidrift.net link (embed.vidrift.in also works).' };
    }
    var segments = url.pathname.split('/').filter(Boolean);
    if (segments[0] !== 'embed') {
      return { error: 'That is not a Vidrift embed path. Try /embed/movie/27205.' };
    }
    var type = (segments[1] || '').toLowerCase();
    var path;
    var idText;
    var subtitle;
    var kind;
    var season = null;
    var episode = null;

    if (type === 'movie') {
      if (segments.length !== 3) return { error: 'Movie links look like /embed/movie/{tmdb_id}.' };
      idText = String(parseId(segments[2]) || '');
      if (!idText || idText === '0') return { error: "The movie's TMDB ID must be a number." };
      path = '/embed/movie/' + idText;
      subtitle = 'Movie';
      kind = 'MOVIE';
    } else if (type === 'tv') {
      if (segments.length !== 5) return { error: 'TV links look like /embed/tv/{tmdb_id}/{season}/{episode}.' };
      idText = String(parseId(segments[2]) || '');
      if (!idText || idText === '0') return { error: "The show's TMDB ID must be a number." };
      var s = parseId(segments[3]);
      var e = parseId(segments[4]);
      if (s === null || s > 999) return { error: 'Season must be a whole number from 0 to 999.' };
      if (e === null || e > 100000) return { error: 'Episode must be a whole number from 1 to 100000.' };
      season = s;
      episode = e;
      path = '/embed/tv/' + idText + '/' + s + '/' + e;
      subtitle = 'Season ' + s + ' · Episode ' + e;
      kind = 'TV';
    } else if (type === 'anilist') {
      if (segments.length !== 3 && segments.length !== 4) {
        return { error: 'AniList links look like /embed/anilist/{id}/{episode}.' };
      }
      idText = String(parseId(segments[2]) || '');
      if (!idText || idText === '0') return { error: 'The AniList ID must be a number.' };
      if (segments.length === 4) {
        var ae = parseId(segments[3]);
        if (ae === null || ae > 100000) return { error: 'Episode must be a whole number from 1 to 100000.' };
        episode = ae;
      }
      path = episode === null ? '/embed/anilist/' + idText : '/embed/anilist/' + idText + '/' + episode;
      subtitle = episode === null ? 'Anime film' : 'Anime · Episode ' + episode;
      kind = 'ANILIST';
    } else {
      return { error: 'Unsupported embed type. Use movie, tv, or anilist.' };
    }

    var kept = [];
    var explicitTitle = null;
    url.searchParams.forEach(function (value, key) {
      var lower = key.toLowerCase();
      if (lower === 'exit' || lower === 'hide') return;
      if (lower === 'title') explicitTitle = value;
      kept.push(encodeURIComponent(key) + '=' + encodeURIComponent(value));
    });
    var baseUrl = publicBase(path) + (kept.length ? '?' + kept.join('&') : '');
    var catalog = findCatalogForUrl(baseUrl);
    var title = (explicitTitle && explicitTitle.trim().slice(0, 80)) ||
      (catalog ? catalog.title : null) ||
      (kind === 'MOVIE' ? 'Movie #' + idText : kind === 'TV' ? 'TV series #' + idText : 'Anime #' + idText);
    var key = kind === 'MOVIE' ? 'tmdb:' + idText
      : kind === 'TV' ? 'tmdb:' + idText + ':' + season + ':' + episode
        : 'url:' + baseUrl;

    return {
      baseUrl: baseUrl,
      title: title,
      subtitle: subtitle,
      key: key,
      image: catalog ? catalog.image : null
    };
  }

  function keyForBaseUrl(baseUrl) {
    var parsed = parseEmbedUrl(baseUrl);
    return parsed.error ? null : parsed.key;
  }

  // ---- Cards / rows -------------------------------------------------------

  function makeCard(opts) {
    var card = document.createElement('button');
    card.type = 'button';
    card.className = 'card';

    var art = document.createElement('div');
    art.className = 'card-art';
    if (opts.image) {
      var img = document.createElement('img');
      img.loading = 'lazy';
      img.alt = '';
      img.src = opts.image;
      img.onerror = function () {
        img.remove();
        var fb = document.createElement('div');
        fb.className = 'card-fallback';
        fb.textContent = initialOf(opts.title);
        art.appendChild(fb);
      };
      art.appendChild(img);
    } else {
      var fallback = document.createElement('div');
      fallback.className = 'card-fallback';
      fallback.textContent = initialOf(opts.title);
      art.appendChild(fallback);
    }

    if (typeof opts.progress === 'number') {
      var bar = document.createElement('div');
      bar.className = 'progress';
      var fill = document.createElement('span');
      fill.style.width = Math.round(Math.min(1, Math.max(0, opts.progress)) * 100) + '%';
      bar.appendChild(fill);
      art.appendChild(bar);
    }

    var body = document.createElement('div');
    body.className = 'card-body';
    var title = document.createElement('div');
    title.className = 'card-title';
    title.textContent = opts.title;
    var meta = document.createElement('div');
    meta.className = 'card-meta';
    meta.textContent = opts.meta;
    body.appendChild(title);
    body.appendChild(meta);

    card.appendChild(art);
    card.appendChild(body);
    card.addEventListener('click', opts.onPlay);
    return card;
  }

  // ---- Hero ---------------------------------------------------------------

  var heroTimer = null;
  var heroIndex = 0;

  function renderHero() {
    var hero = document.getElementById('hero');
    hero.innerHTML = '';
    var history = loadHistory();
    var slides = DATA.featuredIds.map(function (id) {
      return DATA.items.filter(function (it) { return it.id === id; })[0];
    }).filter(Boolean);

    slides.forEach(function (item, index) {
      var slide = document.createElement('div');
      slide.className = 'hero-slide' + (index === 0 ? ' active' : '');
      var img = document.createElement('img');
      img.src = item.image;
      img.alt = '';
      slide.appendChild(img);

      var copy = document.createElement('div');
      copy.className = 'hero-copy';
      var h1 = document.createElement('h1');
      h1.textContent = item.title;
      var meta = document.createElement('p');
      meta.className = 'hero-meta';
      meta.textContent = item.meta + ' · ' + item.year;
      var actions = document.createElement('div');
      actions.className = 'hero-actions';
      var play = document.createElement('button');
      play.type = 'button';
      play.className = 'btn primary';
      play.textContent = '▶ Play';
      var entry = entryForItem(history, item);
      if (entry) play.textContent = '▶ Resume';
      play.addEventListener('click', function () { playCatalogItem(item, entry); });
      actions.appendChild(play);
      copy.appendChild(h1);
      copy.appendChild(meta);
      copy.appendChild(actions);
      slide.appendChild(copy);
      hero.appendChild(slide);
    });

    var dots = document.createElement('div');
    dots.className = 'hero-dots';
    slides.forEach(function (_, index) {
      var dot = document.createElement('button');
      dot.type = 'button';
      dot.setAttribute('aria-label', 'Show ' + (index + 1));
      if (index === 0) dot.className = 'active';
      dot.addEventListener('click', function () { showHero(index); });
      dots.appendChild(dot);
    });
    hero.appendChild(dots);

    function showHero(index) {
      heroIndex = index % slides.length;
      hero.querySelectorAll('.hero-slide').forEach(function (el, i) {
        el.classList.toggle('active', i === heroIndex);
      });
      dots.querySelectorAll('button').forEach(function (el, i) {
        el.classList.toggle('active', i === heroIndex);
      });
    }

    if (heroTimer) clearInterval(heroTimer);
    heroTimer = setInterval(function () {
      showHero(heroIndex + 1);
    }, 6500);
    window.__showHero = showHero;
  }

  // ---- Continue watching --------------------------------------------------

  function renderContinue(history) {
    var section = document.getElementById('continueRow');
    var rail = document.getElementById('continueRail');
    var heading = document.getElementById('continueTitle');
    rail.innerHTML = '';

    var saved = uniqueShows(history.filter(function (entry) { return resumeAt(entry) > 0; }));
    if (saved.length > 0) {
      heading.textContent = 'Continue Watching';
      saved.forEach(function (entry) {
        var label = remainingLabel(entry) + ' · ' + formatTime(entry.currentTime);
        if (entry.subtitle) label = entry.subtitle + ' · ' + label;
        rail.appendChild(makeCard({
          title: entry.title,
          meta: label,
          image: artFor(entry),
          progress: progressOf(entry),
          onPlay: function () {
            playUrl({
              baseUrl: entry.baseUrl,
              title: entry.title,
              subtitle: entry.subtitle,
              key: entry.key,
              image: artFor(entry),
              resume: resumeAt(entry)
            });
          }
        }));
      });
    } else {
      heading.textContent = 'Start watching';
      DATA.startWatchingIds.forEach(function (id) {
        var item = DATA.items.filter(function (it) { return it.id === id; })[0];
        if (!item) return;
        rail.appendChild(makeCard({
          title: item.title,
          meta: item.meta,
          image: item.image,
          onPlay: function () { playCatalogItem(item, null); }
        }));
      });
    }
    section.hidden = false;
  }

  // ---- More for you + chips ----------------------------------------------

  var activeKind = 'ALL';

  function renderMore(history) {
    var rail = document.getElementById('moreRail');
    rail.innerHTML = '';
    var used = {};
    history.filter(function (e) { return resumeAt(e) > 0; }).forEach(function (e) {
      used[showKeyOf(e.key, e.baseUrl)] = true;
    });
    DATA.items.forEach(function (item) {
      if (activeKind !== 'ALL' && item.kind !== activeKind) return;
      if (used[showKeyOf(keyForBaseUrl(item.baseUrl), item.baseUrl)]) return;
      var entry = entryForItem(history, item);
      rail.appendChild(makeCard({
        title: item.title,
        meta: item.meta + ' · ' + item.year,
        image: item.image,
        onPlay: function () { playCatalogItem(item, entry); }
      }));
    });
  }

  function refresh() {
    var history = loadHistory();
    renderHero();
    renderContinue(history);
    renderMore(history);
  }

  document.getElementById('chips').addEventListener('click', function (event) {
    var btn = event.target.closest('.chip');
    if (!btn) return;
    activeKind = btn.dataset.kind;
    document.querySelectorAll('.chip').forEach(function (c) {
      c.classList.toggle('active', c === btn);
    });
    renderMore(loadHistory());
  });

  // ---- Search -------------------------------------------------------------

  var searchTimer = null;
  var searchSeq = 0;

  function localSearch(query) {
    var tokens = query.toLowerCase().trim().split(/\s+/).filter(Boolean);
    if (!tokens.length) return DATA.items;
    return DATA.items.filter(function (item) {
      var title = item.title.toLowerCase();
      return tokens.every(function (t) { return title.indexOf(t) !== -1; });
    });
  }

  function resultButton(opts) {
    var btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'result';
    var thumb = document.createElement('div');
    thumb.className = 'result-thumb';
    if (opts.image) {
      var img = document.createElement('img');
      img.loading = 'lazy';
      img.alt = '';
      img.src = opts.image;
      img.onerror = function () { img.remove(); thumb.textContent = initialOf(opts.title); };
      thumb.appendChild(img);
    } else {
      thumb.textContent = initialOf(opts.title);
    }
    var text = document.createElement('div');
    var t = document.createElement('div');
    t.className = 'result-title';
    t.textContent = opts.title;
    var m = document.createElement('div');
    m.className = 'result-meta';
    m.textContent = opts.meta;
    text.appendChild(t);
    text.appendChild(m);
    btn.appendChild(thumb);
    btn.appendChild(text);
    btn.addEventListener('click', opts.onPlay);
    return btn;
  }

  function renderResults(query, liveItems, liveNote) {
    var box = document.getElementById('searchResults');
    var hint = document.getElementById('searchHint');
    box.innerHTML = '';

    var history = loadHistory();
    var local = localSearch(query).map(function (item) {
      var entry = entryForItem(history, item);
      return {
        title: item.title,
        meta: item.meta + ' · ' + item.year + (entry && resumeAt(entry) > 0 ? ' · Resume ' + formatTime(entry.currentTime) : ''),
        image: item.image,
        onPlay: function () { playCatalogItem(item, entry); }
      };
    });

    var merged = local.slice();
    var seen = {};
    merged.forEach(function (r) {
      seen[r.title.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim()] = true;
    });
    (liveItems || []).forEach(function (item) {
      var dedupe = item.title.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
      var year = (item.meta.match(/\b(19|20)\d{2}\b/) || [''])[0];
      var key = dedupe + '|' + year;
      if (seen[dedupe] || seen[key]) return;
      seen[dedupe] = true;
      seen[key] = true;
      var group = showKeyOf(item.key, item.baseUrl);
      var entry = history.filter(function (e) { return showKeyOf(e.key, e.baseUrl) === group && resumeAt(e) > 0; })[0];
      merged.push({
        title: item.title,
        meta: item.meta + (entry && resumeAt(entry) > 0 ? ' · Resume ' + formatTime(entry.currentTime) : ''),
        image: item.imageUrl,
        onPlay: function () {
          playUrl({
            baseUrl: item.baseUrl,
            title: item.title,
            subtitle: item.subtitle,
            key: item.key,
            image: item.imageUrl || (findCatalogForUrl(item.baseUrl) || {}).image,
            resume: entry ? resumeAt(entry) : 0
          });
        }
      });
    });

    merged.slice(0, 24).forEach(function (r) { box.appendChild(resultButton(r)); });

    if (merged.length === 0) {
      hint.textContent = liveNote || 'No titles found. Try another name.';
    } else if (!query.trim()) {
      hint.textContent = 'Type at least 2 letters to search live titles.';
    } else if (liveNote) {
      hint.textContent = liveNote;
    } else {
      hint.textContent = merged.length + ' result' + (merged.length === 1 ? '' : 's');
    }
  }

  function runSearch() {
    var query = document.getElementById('searchInput').value.trim();
    var seq = ++searchSeq;
    if (query.length < 2) {
      renderResults(query, [], '');
      return;
    }
    renderResults(query, [], 'Searching live titles…');
    fetch('/api/search?q=' + encodeURIComponent(query))
      .then(function (res) {
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json();
      })
      .then(function (data) {
        if (seq !== searchSeq) return;
        var items = [].concat(data.tmdbItems || [], data.aniListItems || []);
        var note = '';
        if (!data.tmdbSucceeded && !data.aniListSucceeded) {
          note = 'Live search is offline. Showing local matches only.';
        } else if (!data.tmdbSucceeded) {
          note = '';
        }
        renderResults(query, items, note);
      })
      .catch(function () {
        if (seq !== searchSeq) return;
        renderResults(query, [], 'Live search is offline. Showing local matches only.');
      });
  }

  function openOverlay(id) {
    document.getElementById(id).hidden = false;
    document.body.style.overflow = 'hidden';
  }

  function closeOverlay(id) {
    document.getElementById(id).hidden = true;
    document.body.style.overflow = '';
  }

  document.getElementById('openSearchBtn').addEventListener('click', function () {
    openOverlay('searchOverlay');
    var input = document.getElementById('searchInput');
    renderResults('', [], '');
    setTimeout(function () { input.focus(); }, 30);
  });

  document.getElementById('closeSearch').addEventListener('click', function () {
    closeOverlay('searchOverlay');
  });

  document.getElementById('searchInput').addEventListener('input', function () {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(runSearch, 300);
  });

  // ---- Direct link / ID dialog -------------------------------------------

  var idKind = document.getElementById('idKind');
  var tvFields = document.getElementById('tvFields');

  idKind.addEventListener('change', function () {
    tvFields.hidden = idKind.value !== 'TV';
  });

  document.getElementById('openLinkBtn').addEventListener('click', function () {
    document.getElementById('linkError').textContent = '';
    openOverlay('linkOverlay');
  });

  document.getElementById('closeLink').addEventListener('click', function () {
    closeOverlay('linkOverlay');
  });

  document.getElementById('linkForm').addEventListener('submit', function (event) {
    event.preventDefault();
    var parsed = parseEmbedUrl(document.getElementById('linkInput').value);
    if (parsed.error) {
      document.getElementById('linkError').textContent = parsed.error;
      return;
    }
    playUrl(parsed);
  });

  document.getElementById('idForm').addEventListener('submit', function (event) {
    event.preventDefault();
    var errorBox = document.getElementById('linkError');
    var kind = idKind.value;
    var id = parseId(document.getElementById('idValue').value);
    if (!id) {
      errorBox.textContent = (kind === 'ANILIST' ? 'AniList' : 'TMDB') + ' ID must be a positive number.';
      return;
    }
    var url;
    if (kind === 'MOVIE') {
      url = publicBase('/embed/movie/' + id);
    } else if (kind === 'TV') {
      var season = parseId(document.getElementById('idSeason').value);
      var episode = parseId(document.getElementById('idEpisode').value);
      if (season === null || season > 999) { errorBox.textContent = 'Season must be a whole number from 0 to 999.'; return; }
      if (episode === null || episode > 100000) { errorBox.textContent = 'Episode must be a whole number from 1 to 100000.'; return; }
      url = publicBase('/embed/tv/' + id + '/' + season + '/' + episode);
    } else {
      var ae = parseId(document.getElementById('idEpisode').value);
      if (ae === null || ae > 100000) { errorBox.textContent = 'Episode must be a whole number from 1 to 100000.'; return; }
      url = publicBase('/embed/anilist/' + id + '/' + ae);
    }
    var parsed = parseEmbedUrl(url);
    if (parsed.error) {
      errorBox.textContent = parsed.error;
      return;
    }
    playUrl(parsed);
  });

  document.querySelectorAll('.overlay').forEach(function (overlay) {
    overlay.addEventListener('click', function (event) {
      if (event.target === overlay) closeOverlay(overlay.id);
    });
  });

  document.addEventListener('keydown', function (event) {
    if (event.key === 'Escape') {
      if (!document.getElementById('searchOverlay').hidden) closeOverlay('searchOverlay');
      if (!document.getElementById('linkOverlay').hidden) closeOverlay('linkOverlay');
      var auth = document.getElementById('authOverlay');
      if (auth && !auth.hidden) closeOverlay('authOverlay');
    }
  });

  // ---- Accounts + cloud sync ------------------------------------------------

  var cloud = window.VRCloud || null;
  var lastUserId = null;
  var accountBtn = document.getElementById('accountBtn');
  var authForm = document.getElementById('authForm');
  var authSignedIn = document.getElementById('authSignedIn');
  var authWho = document.getElementById('authWho');
  var authError = document.getElementById('authError');
  var authEmail = document.getElementById('authEmail');
  var authPassword = document.getElementById('authPassword');

  function setAccountUi(user) {
    if (!accountBtn) return;
    if (user) {
      var name = (user.email || 'Account').split('@')[0];
      accountBtn.textContent = name || 'Account';
      accountBtn.classList.add('signed-in');
    } else {
      accountBtn.textContent = 'Sign in';
      accountBtn.classList.remove('signed-in');
    }
    if (authWho) authWho.textContent = user ? 'Signed in as ' + (user.email || 'your account') + '.' : '';
    if (authForm) authForm.hidden = !!user;
    if (authSignedIn) authSignedIn.hidden = !user;
  }

  function syncFromCloud() {
    if (!cloud) return;
    cloud.fetchProgress().then(function (res) {
      if (res.error) { refresh(); return; }
      var local = uniqueShows(loadHistory());
      var byGroup = {};
      var deleted = {};
      try {
        var marks = JSON.parse(localStorage.getItem('vidrift_deleted_v1') || '{}');
        if (marks && typeof marks === 'object') deleted = marks;
      } catch (err) { deleted = {}; }
      res.rows.forEach(function (row) {
        var group = showKeyOf(row.key, row.baseUrl);
        // Skip a row removed just now: the cloud delete may still be in flight.
        if (deleted[group] && Date.now() - deleted[group] < 20000) return;
        byGroup[group] = row;
      });
      local.forEach(function (entry) {
        var group = showKeyOf(entry.key, entry.baseUrl);
        var remote = byGroup[group];
        if (!remote || (entry.updatedAt || 0) > (remote.updatedAt || 0) + 1500) {
          // Not in the account yet, or newer here (a save may still be in flight).
          cloud.queueProgress(entry, true);
          byGroup[group] = entry;
        }
      });
      var merged = Object.keys(byGroup).map(function (group) { return byGroup[group]; });
      merged.sort(function (a, b) { return (b.updatedAt || 0) - (a.updatedAt || 0); });
      writeHistory(merged);
      refresh();
    });
  }

  function openAuth() {
    if (!authError) return;
    authError.textContent = '';
    openOverlay('authOverlay');
  }

  if (accountBtn) {
    accountBtn.addEventListener('click', openAuth);
  }

  var closeAuthBtn = document.getElementById('closeAuth');
  if (closeAuthBtn) {
    closeAuthBtn.addEventListener('click', function () { closeOverlay('authOverlay'); });
  }

  function setAuthBusy(busy) {
    document.querySelectorAll('#authForm button').forEach(function (b) { b.disabled = busy; });
  }

  function finishAuth(result) {
    setAuthBusy(false);
    if (result && result.error) {
      if (authError) authError.textContent = result.error;
      return;
    }
    if (authPassword) authPassword.value = '';
    closeOverlay('authOverlay');
  }

  if (authForm) {
    authForm.addEventListener('submit', function (event) {
      event.preventDefault();
      if (!cloud) { if (authError) authError.textContent = cloud ? '' : 'Accounts are not set up on this site yet.'; return; }
      var email = String(authEmail.value || '').trim();
      var password = String(authPassword.value || '');
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
        if (authError) authError.textContent = 'Type a valid email address.';
        return;
      }
      if (password.length < 8) {
        if (authError) authError.textContent = 'Password must have at least 8 characters.';
        return;
      }
      if (authError) authError.textContent = '';
      setAuthBusy(true);
      cloud.signIn(email, password).then(finishAuth);
    });
  }

  var signUpBtn = document.getElementById('signUpBtn');
  if (signUpBtn) {
    signUpBtn.addEventListener('click', function () {
      if (!cloud) { if (authError) authError.textContent = 'Accounts are not set up on this site yet.'; return; }
      var email = String(authEmail.value || '').trim();
      var password = String(authPassword.value || '');
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
        if (authError) authError.textContent = 'Type a valid email address.';
        return;
      }
      if (password.length < 8) {
        if (authError) authError.textContent = 'Password must have at least 8 characters.';
        return;
      }
      if (authError) authError.textContent = '';
      setAuthBusy(true);
      cloud.signUp(email, password).then(function (result) {
        if (result && result.error && /check your email/i.test(result.error)) {
          setAuthBusy(false);
          if (authError) authError.textContent = result.error;
          return;
        }
        finishAuth(result);
      });
    });
  }

  var signOutBtn = document.getElementById('signOutBtn');
  if (signOutBtn) {
    signOutBtn.addEventListener('click', function () {
      if (!cloud) return;
      cloud.signOut().then(function () {
        closeOverlay('authOverlay');
      });
    });
  }

  if (cloud) {
    cloud.onChange(function (user) {
      var id = user ? user.id : null;
      setAccountUi(user);
      if (id === lastUserId) return;
      var wasSignedIn = !!lastUserId;
      lastUserId = id;
      if (id) {
        syncFromCloud();
      } else {
        if (wasSignedIn) writeHistory([]);
        refresh();
      }
    });
  } else {
    setAccountUi(null);
  }

  // Refresh history when coming back from the player (bfcache / tab switch).
  window.addEventListener('pageshow', function () { refresh(); if (lastUserId) syncFromCloud(); });
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden) { refresh(); if (lastUserId) syncFromCloud(); }
  });

  refresh();
})();
