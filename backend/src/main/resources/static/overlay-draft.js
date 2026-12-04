(() => {
  const CDN_IMG = 'https://cdn.cloudflare.steamstatic.com/apps/dota2/images/dota_react';
  const CDN_VIDEO = 'https://cdn.cloudflare.steamstatic.com/apps/dota2/videos/dota_react/heroes/renders/';
  const LOCAL_VIDEO = '/hero-videos/npc_dota_hero_';
  const LOCAL_IMG = '/hero-images/npc_dota_hero_';

  const DEBUG = new URLSearchParams(location.search).has('debug');
  const S = { data: null, config: null };
  const $ = id => document.getElementById(id);

  const fmtTime = s => { if (s == null || isNaN(s)) return '0:00'; s = Math.abs(Math.round(s)); return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); };
  const normalizeState = s => String(s || '').toUpperCase().replace(/[_\s]/g, '');

  function shouldShow() {
    if (DEBUG && S.data?.draft) return true; // ?debug — показывать всегда, когда пришёл драфт
    const d = S.data?.draft, m = S.data?.match;
    if (!d) return false;
    const st = normalizeState(m?.state);
    if (st.includes('GAMEINPROGRESS') || st.includes('POSTGAME') || st.includes('STRATEGYTIME') || st.includes('PREGAME')) return false;
    if (st.includes('HEROSELECTION')) return true;
    const has = (d.radiant?.picks?.length || 0) + (d.dire?.picks?.length || 0) + (d.radiant?.bans?.length || 0) + (d.dire?.bans?.length || 0);
    if (has === 0 && d.activeTeam !== 2 && d.activeTeam !== 3) return false;
    return !(m?.gameTime != null && m.gameTime > 0);
  }

  let wasVisible = false;
  function render() {
    const bar = $('draft-bar');
    if (!shouldShow()) { bar.style.display = 'none'; wasVisible = false; return; }
    bar.style.display = 'grid';
    if (!wasVisible) { bar.style.animation = 'none'; void bar.offsetWidth; bar.style.animation = ''; wasVisible = true; }

    const d = S.data.draft, cfg = S.config || {};
    $('draft-stage').textContent = cfg.stage || 'DRAFT';

    setLogo('rad-logo', cfg.radiant?.logo);
    setLogo('dire-logo', cfg.dire?.logo);
    fitTeamName($('draft-radiant-tag'), cfg.radiant?.name || cfg.radiant?.tag || 'RADIANT');
    fitTeamName($('draft-dire-tag'), cfg.dire?.name || cfg.dire?.tag || 'DIRE');

    const bestOf = cfg.series?.bestOf ?? 3;
    $('draft-series-format').textContent = `до ${Math.ceil(bestOf / 2)} побед`;
    $('draft-score').textContent = `${cfg.series?.radiantWins ?? 0} : ${cfg.series?.direWins ?? 0}`;

    const remaining = d.activeTimeRemaining || 0;
    const turn = d.activeTeam === 2 || d.activeTeam === 3;
    $('draft-timer').textContent = fmtTime(remaining);
    $('timer-box-left').classList.toggle('active', turn);
    $('timer-box-left').classList.toggle('low', turn && remaining <= 10);

    $('draft-reserve-rad').textContent = fmtTime(d.radiantBonusTime || 0);
    $('draft-reserve-dire').textContent = fmtTime(d.direBonusTime || 0);
    $('team-radiant').classList.toggle('active', d.activeTeam === 2);
    $('team-dire').classList.toggle('active', d.activeTeam === 3);
    $('draft-bar-fill').style.width = Math.min(100, remaining / 30 * 100) + '%';

    for (let i = 0; i < 5; i++) {
      updateHeroSlot(`rad-pick-${i}`, d.radiant?.picks?.[i]);
      updateHeroSlot(`dire-pick-${i}`, d.dire?.picks?.[i]);
    }
    renderBans('rad-bans', d.radiant?.bans, 7);
    renderBans('dire-bans', d.dire?.bans, 7);
  }

  function setLogo(id, src) {
    const el = $(id);
    if (!el) return;
    if (src) { if (el.getAttribute('src') !== src) el.src = src; el.style.display = 'block'; }
    else { el.removeAttribute('src'); el.style.display = 'none'; }
  }

  function fitTeamName(el, text) {
    if (el.dataset.text === text) return;
    el.dataset.text = text;
    el.textContent = text;
    el.style.fontSize = '30px';
    const avail = el.clientWidth || 250;
    if (el.scrollWidth > avail) el.style.fontSize = Math.max(14, Math.floor(30 * avail / el.scrollWidth)) + 'px';
  }

  function updateHeroSlot(slotId, hero) {
    const slot = $(slotId), slug = hero?.slug || '';
    if ((slot.dataset.slug || '') === slug) return;
    slot.dataset.slug = slug;
    slot.title = hero?.name || slug;
    slot.classList.remove('fresh');
    if (!slug) { slot.innerHTML = ''; return; }
    void slot.offsetWidth; slot.classList.add('fresh');

    const localImg = `${LOCAL_IMG}${slug}_png.png`, cdnSrc = `${CDN_IMG}/heroes/${slug}.png`;
    const showImage = () => {
      const img = new Image();
      img.alt = slug;
      img.onerror = () => { img.onerror = null; img.src = cdnSrc; };
      img.src = localImg;
      slot.replaceChildren(img);
    };
    const video = document.createElement('video');
    video.autoplay = true; video.disablePictureInPicture = true; video.loop = true; video.muted = true; video.playsInline = true; video.preload = 'auto';
    video.poster = localImg;
    video.onerror = showImage;
    // видео: сначала локальное, потом CDN Valve; если нет ни одного — статичная картинка
    const urls = [`${LOCAL_VIDEO}${slug}.webm`, `${CDN_VIDEO}${slug}.webm`];
    urls.forEach((u, k) => {
      const source = document.createElement('source');
      source.src = u; source.type = 'video/webm';
      if (k === urls.length - 1) source.onerror = showImage; // у <video> ошибка приходит на последнем <source>
      video.appendChild(source);
    });
    const zoom = document.createElement('div'); zoom.className = 'zoom'; zoom.appendChild(video);
    slot.replaceChildren(zoom);
  }

  function renderBans(containerId, bans, total) {
    const box = $(containerId), arr = bans || [];
    if (box.children.length !== total) {
      box.innerHTML = '';
      for (let i = 0; i < total; i++) { const s = document.createElement('div'); s.className = 'ban-slot'; box.appendChild(s); }
    }
    for (let i = 0; i < total; i++) {
      const slot = box.children[i], slug = arr[i]?.slug || '';
      if ((slot.dataset.slug || '') === slug) continue;
      slot.dataset.slug = slug;
      slot.title = arr[i]?.name || slug;
      slot.classList.remove('fresh');
      if (!slug) { slot.innerHTML = ''; continue; }
      void slot.offsetWidth; slot.classList.add('fresh');
      const img = document.createElement('img');
      img.onerror = () => { img.onerror = null; img.src = `${CDN_IMG}/heroes/${slug}.png`; };
      img.src = `${LOCAL_IMG}${slug}_png.png`;
      slot.replaceChildren(img);
    }
  }

  function connect() {
    const wsUrl = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host || 'localhost:8080'}/ws`;
    const client = new StompJs.Client({ brokerURL: wsUrl, reconnectDelay: 3000 });
    client.onConnect = () => {
      console.log('[draft] WebSocket подключён:', wsUrl);
      client.subscribe('/topic/draft', m => {
        try {
          S.data = JSON.parse(m.body);
          if (DEBUG) console.log('[draft] получено:', S.data, 'показывать:', shouldShow());
          render();
        } catch (e) { console.error('Ошибка парсинга JSON:', e); }
      });
    };
    client.onWebSocketError = e => console.error('[draft] ошибка WebSocket', wsUrl, e);
    client.onStompError = f => console.error('[draft] ошибка STOMP', f.headers?.message, f.body);
    client.activate();
  }

  window.SueConfig && SueConfig.onChange(c => { S.config = c; render(); });
  render();
  connect();
})();
