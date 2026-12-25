    (function () {
      'use strict';

      var PLAYER_ORIGINS = ['https://embed.vidrift.net', 'https://embed.vidrift.in'];
      var STORAGE_KEY = 'vidrift_history_v1';
      var MAX_ENTRIES = 20;

      var frame = document.getElementById('player');
      var fatal = document.getElementById('fatal');
      var fatalText = document.getElementById('fatalText');
      var topbar = document.getElementById('topbar');
      var captionTitle = document.getElementById('captionTitle');
      var captionSub = document.getElementById('captionSub');

      var params = new URLSearchParams(window.location.search);
      var rawSource = params.get('src') || '';
      var resumeAt = Number(params.get('resume'));

      var state = {
        key: params.get('key') || null,
        baseUrl: '',
        title: params.get('title') || 'Untitled',
        subtitle: params.get('sub') || 'Video',
        image: params.get('image') || '',
        currentTime: 0,
        duration: 0,
        paused: false,
        lastSaved: 0
      };

      function fail(message) {
        frame.remove();
        fatalText.textContent = message;
        fatal.style.display = 'flex';
        topbar.classList.add('hidden');
      }

      function goHome() {
        if (window.history.length > 1) window.location.href = '/';
        else window.location.href = '/';
      }

      var source;
      try {
        source = new URL(rawSource);
      } catch (err) {
        fail('This player link is not valid.');
        return;
      }

      if (PLAYER_ORIGINS.indexOf(source.origin) === -1 || !source.pathname.startsWith('/embed/')) {
        fail('This is not a Vidrift embed link.');
        return;
      }

      var playerOrigin = source.origin;
      state.baseUrl = 'https://embed.vidrift.net' + source.pathname +
        (rawSource.indexOf('?') !== -1 ? rawSource.slice(rawSource.indexOf('?')) : '');

      captionTitle.textContent = state.title;
      captionSub.textContent = state.subtitle;

      // ---- History (localStorage, same entry shape the home screen reads) --

      function loadHistory() {
        try {
          var raw = localStorage.getItem(STORAGE_KEY);
          var list = raw ? JSON.parse(raw) : [];
          return Array.isArray(list) ? list : [];
        } catch (err) {
          return [];
        }
      }

      function writeHistory(list) {
        try {
          localStorage.setItem(STORAGE_KEY, JSON.stringify(list.slice(0, MAX_ENTRIES)));
        } catch (err) { /* storage full or blocked */ }
      }

      // All episodes of one show share a group, so Continue Watching keeps one
      // card per show and the cloud keeps one row per show.
      function showKeyOf(key, baseUrl) {
        if (window.VRCloud && typeof window.VRCloud.showKey === 'function') {
          return window.VRCloud.showKey(key, baseUrl);
        }
        return key || String(baseUrl || '').split(/[?#]/)[0];
      }

      function removeEntry(key, baseUrl) {
        if (!key) return;
        var group = showKeyOf(key, baseUrl || state.baseUrl);
        var list = loadHistory();
        var next = list.filter(function (e) {
          return e && e.key !== key && showKeyOf(e.key, e.baseUrl) !== group;
        });
        if (next.length !== list.length) writeHistory(next);
        if (window.VRCloud) window.VRCloud.removeProgress(key, baseUrl || state.baseUrl);
        // Remember the removal for a moment so a home page load cannot bring
        // the card back before the cloud delete lands.
        try {
          var raw = localStorage.getItem('vidrift_deleted_v1');
          var marks = raw ? JSON.parse(raw) : {};
          if (!marks || typeof marks !== 'object') marks = {};
          marks[group] = Date.now();
          localStorage.setItem('vidrift_deleted_v1', JSON.stringify(marks));
        } catch (err) { /* ignore */ }
      }

      function saveEntry(force) {
        if (!state.key || !state.baseUrl) return;
        if (!(state.duration > 0)) return;
        var current = Math.max(0, Math.min(state.currentTime, state.duration));
        if (current < 5) {
          removeEntry(state.key, state.baseUrl);
          return;
        }
        if (state.duration - current < 10) {
          removeEntry(state.key, state.baseUrl);
          return;
        }
        var entry = {
          key: state.key,
          baseUrl: state.baseUrl.split(/[?#]/)[0],
          title: state.title,
          subtitle: state.subtitle,
          image: state.image,
          currentTime: current,
          duration: state.duration,
          updatedAt: Date.now()
        };
        var group = showKeyOf(state.key, state.baseUrl);
        var list = loadHistory().filter(function (e) {
          return e && e.key !== state.key && showKeyOf(e.key, e.baseUrl) !== group;
        });
        list.unshift(entry);
        list.sort(function (a, b) { return (b.updatedAt || 0) - (a.updatedAt || 0); });
        writeHistory(list);
        if (window.VRCloud) window.VRCloud.queueProgress(entry, !!force);
        try {
          var rawDel = localStorage.getItem('vidrift_deleted_v1');
          if (rawDel) {
            var del = JSON.parse(rawDel) || {};
            if (del[group]) { delete del[group]; localStorage.setItem('vidrift_deleted_v1', JSON.stringify(del)); }
          }
        } catch (err) { /* ignore */ }
      }

      // ---- Player messages --------------------------------------------------

      function postToPlayer(message) {
        if (frame.contentWindow) frame.contentWindow.postMessage(message, playerOrigin);
      }

      function watchKeyFromEvent(ev) {
        var id = ev.tmdbId !== undefined && ev.tmdbId !== null ? String(ev.tmdbId).trim() : '';
        if (!id) return null;
        var mediaType = ev.mediaType ? String(ev.mediaType).toLowerCase() : '';
        var season = ev.season !== undefined && ev.season !== null ? Number(ev.season) : null;
        var episode = ev.episode !== undefined && ev.episode !== null ? Number(ev.episode) : null;
        if (mediaType !== 'movie' && isFinite(season) && isFinite(episode) && season !== null && episode !== null) {
          return 'tmdb:' + id + ':' + season + ':' + episode;
        }
        return 'tmdb:' + id;
      }

      function rebuildEpisodeUrl(tmdbId, season, episode) {
        var query = '';
        try {
          var u = new URL(state.baseUrl);
          var kept = [];
          u.searchParams.forEach(function (value, key) {
            var lower = key.toLowerCase();
            if (lower === 'exit' || lower === 'hide') return;
            kept.push(encodeURIComponent(key) + '=' + encodeURIComponent(value));
          });
          if (kept.length) query = '?' + kept.join('&');
        } catch (err) { /* keep without query */ }
        return 'https://embed.vidrift.net/embed/tv/' + tmdbId + '/' + season + '/' + episode + query;
      }

      function handleEvent(ev) {
        var type = ev.type;
        if (type === 'vidrift:state') {
          var id = ev.tmdbId !== undefined && ev.tmdbId !== null ? String(ev.tmdbId).trim() : '';
          var season = ev.season !== undefined && ev.season !== null ? Number(ev.season) : null;
          var episode = ev.episode !== undefined && ev.episode !== null ? Number(ev.episode) : null;
          if (ev.duration !== undefined && isFinite(Number(ev.duration)) && Number(ev.duration) > 0) {
            state.duration = Number(ev.duration);
          }
          if (ev.currentTime !== undefined && isFinite(Number(ev.currentTime))) {
            state.currentTime = Number(ev.currentTime);
          }
          if (typeof ev.paused === 'boolean') state.paused = ev.paused;
          if (id) {
            var mediaType = ev.mediaType ? String(ev.mediaType).toLowerCase() : '';
            if (mediaType !== 'movie' && season !== null && episode !== null && isFinite(season) && isFinite(episode)) {
              // Switch identity only if it differs from the current one.
              var newKey = 'tmdb:' + id + ':' + season + ':' + episode;
              if (state.key !== newKey) {
                state.key = newKey;
                state.baseUrl = rebuildEpisodeUrl(id, season, episode);
                state.subtitle = 'Season ' + season + ' · Episode ' + episode;
                captionSub.textContent = state.subtitle;
              }
            } else if (mediaType === 'movie') {
              state.key = 'tmdb:' + id;
            }
          }
        } else if (type === 'vidrift:progress') {
          if (ev.currentTime !== undefined && isFinite(Number(ev.currentTime))) {
            state.currentTime = Number(ev.currentTime);
          }
          if (ev.duration !== undefined && isFinite(Number(ev.duration)) && Number(ev.duration) > 0) {
            state.duration = Number(ev.duration);
          }
          state.lastSaved = Date.now();
          saveEntry();
        } else if (type === 'vidrift:paused') {
          if (ev.currentTime !== undefined && isFinite(Number(ev.currentTime))) {
            state.currentTime = Number(ev.currentTime);
          }
          state.paused = true;
          saveEntry(true);
        } else if (type === 'vidrift:unpaused') {
          state.paused = false;
        } else if (type === 'vidrift:ended') {
          removeEntry(state.key, state.baseUrl);
        } else if (type === 'vidrift:episode') {
          var eid = ev.tmdbId !== undefined && ev.tmdbId !== null ? String(ev.tmdbId).trim() : '';
          var es = Number(ev.season);
          var ee = Number(ev.episode);
          if (eid && isFinite(es) && isFinite(ee) && es >= 0 && ee >= 1) {
            // Persist old episode position before switching identity.
            saveEntry(true);
            state.key = 'tmdb:' + eid + ':' + es + ':' + ee;
            state.baseUrl = rebuildEpisodeUrl(eid, es, ee);
            state.subtitle = 'Season ' + es + ' · Episode ' + ee;
            state.currentTime = 0;
            state.duration = 0;
            captionSub.textContent = state.subtitle;
          }
        } else if (type === 'vidrift:exit') {
          saveEntry(true);
          goHome();
        }
      }

      window.addEventListener('message', function (event) {
        if (event.origin !== playerOrigin) return;
        var data = event.data;
        if (!data || typeof data !== 'object' || typeof data.type !== 'string') return;
        if (data.type.indexOf('vidrift:') !== 0) return;
        handleEvent(data);
      });

      function buildPlayerUrl() {
        var kept = [];
        var hidden = [];
        source.searchParams.forEach(function (value, key) {
          var lower = key.toLowerCase();
          if (lower === 'exit') return;
          if (lower === 'hide') {
            value.split(',').map(function (s) { return s.trim(); }).filter(Boolean).forEach(function (h) {
              if (hidden.indexOf(h) === -1) hidden.push(h);
            });
            return;
          }
          kept.push(encodeURIComponent(key) + '=' + encodeURIComponent(value));
        });
        if (hidden.indexOf('fullscreen') === -1) hidden.push('fullscreen');
        kept.push('exit=1');
        kept.push('hide=' + encodeURIComponent(hidden.join(',')));
        return 'https://embed.vidrift.net' + source.pathname + '?' + kept.join('&');
      }

      var resumeSent = false;

      frame.addEventListener('load', function () {
        postToPlayer({ type: 'vidrift:get-state' });
        if (!resumeSent) {
          resumeSent = true;
          if (isFinite(resumeAt) && resumeAt > 0) {
            postToPlayer({ type: 'vidrift:resume', currentTime: resumeAt });
          }
        }
      });

      function leave() {
        if (frame.contentWindow) postToPlayer({ type: 'vidrift:pause' });
        saveEntry(true);
        setTimeout(goHome, 120);
      }

      document.getElementById('backBtn').addEventListener('click', leave);
      document.getElementById('fatalHome').addEventListener('click', goHome);

      document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape') leave();
      });

      // Save on page hide/close as a last resort.
      window.addEventListener('pagehide', function () { saveEntry(true); });
      window.addEventListener('beforeunload', function () { saveEntry(true); });
      document.addEventListener('visibilitychange', function () {
        if (document.hidden) saveEntry(true);
      });

      // Auto-hide the top bar while playing; show it again on pointer move.
      var hideTimer = null;
      function showBar() {
        topbar.classList.remove('hidden');
        clearTimeout(hideTimer);
        hideTimer = setTimeout(function () {
          if (!state.paused) topbar.classList.add('hidden');
        }, 3500);
      }
      window.addEventListener('pointermove', showBar);
      window.addEventListener('touchstart', showBar, { passive: true });
      topbar.addEventListener('pointerenter', function () { clearTimeout(hideTimer); topbar.classList.remove('hidden'); });
      showBar();

      frame.src = buildPlayerUrl();
    })();
