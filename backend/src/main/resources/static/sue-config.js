// SUE Major 2026 — общий конфиг для всех оверлеев
(function () {
  const DEFAULTS = {
    stage: 'Групповая стадия',
    accent: '#2fd0ff',
    startAt: '',
    radiant: { name: '', logo: '' },
    dire: { name: '', logo: '' },
    series: { bestOf: 3, radiantWins: 0, direWins: 0 },
    matches: [
      { time: '14:00', format: 'BO3', a: { name: 'Team Alpha', logo: '' }, b: { name: 'Team Beta', logo: '' } },
      { time: '17:30', format: 'BO3', a: { name: 'Team Gamma', logo: '' }, b: { name: 'Team Delta', logo: '' } },
      { time: '21:00', format: 'BO3', a: { name: 'Team Omega', logo: '' }, b: { name: 'Team Sigma', logo: '' } },
    ],
  };

  const isObj = v => v && typeof v === 'object' && !Array.isArray(v);
  const merge = (base, over) => {
    const out = { ...base };
    for (const k in (over || {})) out[k] = isObj(base[k]) && isObj(over[k]) ? merge(base[k], over[k]) : over[k];
    return out;
  };

  const listeners = [];
  let lastJson = '';
  const SC = window.SueConfig = {
    defaults: DEFAULTS,
    data: DEFAULTS,
    merge,
    onChange(fn) { listeners.push(fn); fn(SC.data); },
    async load() {
      try {
        const r = await fetch('/api/config');
        SC.data = merge(DEFAULTS, await r.json() || {});
      } catch (e) { /* сервер недоступен, остаются значения по умолчанию */ }
      return SC.data;
    },
  };

  function hexToRgba(hex, a) {
    const m = /^#?([0-9a-f]{6})$/i.exec(hex || '');
    if (!m) return `rgba(0,229,255,${a})`;
    const n = parseInt(m[1], 16);
    return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${a})`;
  }

  function applyAccent(c) {
    const root = document.documentElement.style, a = c.accent || DEFAULTS.accent;
    root.setProperty('--line', a);
    root.setProperty('--hot', a);
    root.setProperty('--glow', hexToRgba(a, .28));
    root.setProperty('--line-dim', `color-mix(in srgb, ${a} 45%, #04101f)`);
  }

  async function refresh() {
    await SC.load();
    const j = JSON.stringify(SC.data);
    if (j === lastJson) return;
    lastJson = j;
    applyAccent(SC.data);
    listeners.forEach(f => f(SC.data));
  }

  refresh();
  setInterval(refresh, 10000); // запасной вариант, если WebSocket недоступен

  if (window.StompJs && location.host) {
    const client = new StompJs.Client({
      brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
      reconnectDelay: 3000,
    });
    client.onConnect = () => client.subscribe('/topic/config', refresh);
    client.activate();
  }
})();
