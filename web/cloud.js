// Optional cloud sync: Supabase auth + one watch_progress row per show.
// If the Supabase script or config is missing, the site stays in guest mode
// and only uses localStorage.
(function () {
  'use strict';

  var SUPABASE_URL = 'https://vgljpjqwpqpffkgvilwm.supabase.co';
  var SUPABASE_ANON_KEY = 'sb_publishable_hgP1WoJqz6vdW6Lvs361Qw_rY8Kw3xH';
  var TABLE = 'watch_progress';
  var PUSH_EVERY_MS = 25000;

  // ---- Show grouping ------------------------------------------------------
  // Every episode of one show shares one key, so Continue Watching shows a
  // single card (the last episode watched) and the database keeps one row per
  // show instead of one row per episode.

  function showKey(key, baseUrl) {
    var k = String(key || '');
    var m = /^tmdb:(\d+)(?::\d+:\d+)?$/.exec(k);
    if (m) return 'tmdb:' + m[1];
    var url = String(baseUrl || '');
    m = /\/embed\/tv\/(\d+)\//.exec(url);
    if (m) return 'tmdb:' + m[1];
    m = /\/embed\/movie\/(\d+)/.exec(url);
    if (m) return 'tmdb:' + m[1];
    m = /\/embed\/anilist\/(\d+)(?:\/\d+)?/.exec(url);
    if (m) return 'anilist:' + m[1];
    return k || url.split(/[?#]/)[0];
  }

  // ---- Optional client ----------------------------------------------------

  var client = null;
  if (typeof window.supabase !== 'undefined' && window.supabase &&
      typeof window.supabase.createClient === 'function' &&
      /^https:\/\//.test(SUPABASE_URL) && SUPABASE_ANON_KEY.length > 20) {
    try {
      client = window.supabase.createClient(SUPABASE_URL, SUPABASE_ANON_KEY, {
        auth: { persistSession: true, autoRefreshToken: true }
      });
    } catch (err) {
      client = null;
    }
  }

  var user = null;
  var token = '';
  var listeners = [];
  var started = false;
  var REST = SUPABASE_URL + '/rest/v1/' + TABLE;

  function setUser(next, accessToken) {
    var before = user ? user.id : null;
    var after = next ? next.id : null;
    user = next;
    token = accessToken || (next ? token : '');
    if (before !== after) {
      listeners.forEach(function (fn) { try { fn(user); } catch (err) { /* ignore */ } });
    }
    if (user && token) {
      // Send anything that waited for the session.
      Object.keys(pending).forEach(function (group) { flush(group); });
    }
  }

  function init() {
    if (started || !client) return;
    started = true;
    client.auth.getSession().then(function (res) {
      var s = res && res.data && res.data.session;
      setUser(s && s.user ? { id: s.user.id, email: s.user.email || '' } : null, s ? s.access_token : '');
    }).catch(function () { /* stay guest */ });
    client.auth.onAuthStateChange(function (_event, session) {
      setUser(session && session.user ? { id: session.user.id, email: session.user.email || '' } : null,
        session ? session.access_token : '');
    });
  }

  function onChange(fn) {
    listeners.push(fn);
    init();
    if (user || !client) fn(user);
  }

  function friendlyAuthError(err) {
    var msg = String((err && err.message) || err || '').trim();
    var low = msg.toLowerCase();
    if (low.indexOf('invalid login credentials') !== -1) return 'Wrong email or password.';
    if (low.indexOf('email not confirmed') !== -1) return 'Check your email and confirm the account first.';
    if (low.indexOf('already registered') !== -1) return 'That email already has an account. Try Sign in.';
    if (low.indexOf('rate limit') !== -1 || low.indexOf('too many') !== -1) return 'Too many tries. Wait a minute and try again.';
    if (low.indexOf('password') !== -1) return 'Password must have at least 8 characters.';
    if (low.indexOf('email') !== -1 && low.indexOf('invalid') !== -1) return 'Type a valid email address.';
    return msg || 'Something went wrong. Try again.';
  }

  function signUp(email, password) {
    if (!client) return Promise.resolve({ error: 'Accounts are not set up on this site yet.' });
    return client.auth.signUp({ email: email, password: password }).then(function (res) {
      if (res.error) return { error: friendlyAuthError(res.error) };
      if (!res.data || !res.data.session) {
        return { error: 'Account made. Check your email, then sign in.' };
      }
      setUser({ id: res.data.user.id, email: res.data.user.email || email },
        res.data.session ? res.data.session.access_token : '');
      return { error: '' };
    }).catch(function (err) { return { error: friendlyAuthError(err) }; });
  }

  function signIn(email, password) {
    if (!client) return Promise.resolve({ error: 'Accounts are not set up on this site yet.' });
    return client.auth.signInWithPassword({ email: email, password: password }).then(function (res) {
      if (res.error) return { error: friendlyAuthError(res.error) };
      setUser({ id: res.data.user.id, email: res.data.user.email || email },
        res.data.session ? res.data.session.access_token : '');
      return { error: '' };
    }).catch(function (err) { return { error: friendlyAuthError(err) }; });
  }

  function signOut() {
    if (!client) return Promise.resolve();
    return client.auth.signOut().then(function () { setUser(null, ''); }).catch(function () { setUser(null, ''); });
  }

  // ---- Progress rows ------------------------------------------------------

  function rowToEntry(row) {
    return {
      key: row.entry_key,
      baseUrl: row.base_url,
      title: row.title,
      subtitle: row.subtitle || '',
      image: row.image || '',
      currentTime: Number(row.position_seconds) || 0,
      duration: Number(row.duration_seconds) || 0,
      updatedAt: Date.parse(row.updated_at) || Date.now()
    };
  }

  function fetchProgress() {
    if (!client || !user) return Promise.resolve({ error: 'guest', rows: [] });
    return client.from(TABLE)
      .select('*')
      .eq('user_id', user.id)
      .order('updated_at', { ascending: false })
      .limit(20)
      .then(function (res) {
        if (res.error) return { error: res.error.message || 'load failed', rows: [] };
        return { error: '', rows: (res.data || []).map(rowToEntry) };
      })
      .catch(function (err) { return { error: (err && err.message) || 'load failed', rows: [] }; });
  }

  var lastPushAt = {};
  var pending = {};
  var timers = {};

  function authHeaders() {
    return {
      apikey: SUPABASE_ANON_KEY,
      Authorization: 'Bearer ' + (token || SUPABASE_ANON_KEY),
      'Content-Type': 'application/json'
    };
  }

  // Writes use fetch with keepalive so a save that fires while the page is
  // closing (player exit, episode swap, tab close) still reaches the server.
  function writeRow(entry, group) {
    if (!client || !user || !token) return Promise.resolve();
    var row = {
      user_id: user.id,
      show_key: group,
      entry_key: entry.key,
      base_url: entry.baseUrl,
      title: String(entry.title || 'Untitled').slice(0, 200),
      subtitle: String(entry.subtitle || '').slice(0,200),
      image: String(entry.image || '').slice(0, 500),
      position_seconds: Number(entry.currentTime) || 0,
      duration_seconds: Number(entry.duration) || 0,
      updated_at: new Date(entry.updatedAt || Date.now()).toISOString()
    };
    return fetch(REST + '?on_conflict=user_id,show_key', {
      method: 'POST',
      keepalive: true,
      headers: Object.assign(authHeaders(), {
        Prefer: 'resolution=merge-duplicates,return=minimal'
      }),
      body: JSON.stringify(row)
    }).catch(function () { /* next save retries */ });
  }

  function flush(group) {
    var entry = pending[group];
    if (!entry || !client || !user || !token) return;
    delete pending[group];
    lastPushAt[group] = Date.now();
    writeRow(entry, group);
  }

  // Queue a progress save. Normal saves are batched to at most one write per
  // show every 25 seconds; pauses, episode swaps and exits pass immediate=true.
  function queueProgress(entry, immediate) {
    if (!client || !user || !entry || !entry.key || !entry.baseUrl) return;
    var group = showKey(entry.key, entry.baseUrl);
    if (!token) {
      // Session still loading; setUser flushes this when the token arrives.
      pending[group] = entry;
      return;
    }
    pending[group] = entry;
    var wait = immediate ? 0 : Math.max(0, PUSH_EVERY_MS - (Date.now() - (lastPushAt[group] || 0)));
    if (wait === 0) {
      if (timers[group]) { clearTimeout(timers[group]); timers[group] = null; }
      flush(group);
      return;
    }
    if (timers[group]) return;
    timers[group] = setTimeout(function () {
      timers[group] = null;
      flush(group);
    }, wait);
  }

  function removeProgress(key, baseUrl) {
    if (!client || !user || !token) return;
    var group = showKey(key, baseUrl);
    delete pending[group];
    if (timers[group]) { clearTimeout(timers[group]); timers[group] = null; }
    lastPushAt[group] = Date.now();
    var url = REST + '?user_id=eq.' + encodeURIComponent(user.id) +
      '&show_key=eq.' + encodeURIComponent(group);
    fetch(url, { method: 'DELETE', keepalive: true, headers: authHeaders() })
      .catch(function () { /* ignore */ });
  }

  window.VRCloud = {
    available: !!client,
    showKey: showKey,
    user: function () { return user; },
    onChange: onChange,
    signUp: signUp,
    signIn: signIn,
    signOut: signOut,
    fetchProgress: fetchProgress,
    queueProgress: queueProgress,
    removeProgress: removeProgress
  };
})();
