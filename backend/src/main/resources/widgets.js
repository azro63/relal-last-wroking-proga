// Реестр виджетов. Добавить новый виджет = одна запись здесь.
// render(el, props, state): state = { clockTime, feed: [{type, gameTime}] }

export const fmtTime = s => {
  if (s == null) return '--:--';
  const neg = s < 0; s = Math.abs(s);
  return (neg ? '-' : '') + Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
};

const common = [
  { key: 'fontSize', label: 'Размер шрифта', type: 'number' },
  { key: 'color', label: 'Цвет текста', type: 'color' },
  { key: 'bg', label: 'Фон (CSS)', type: 'text' },
  { key: 'radius', label: 'Скругление', type: 'number' },
];

function box(el, p, align = 'center') {
  el.style.cssText = `width:100%;height:100%;box-sizing:border-box;overflow:hidden;
    display:flex;flex-direction:column;justify-content:${align};
    font-family:'Segoe UI',Arial,sans-serif;font-weight:600;
    font-size:${p.fontSize || 24}px;color:${p.color || '#fff'};
    background:${p.bg || 'transparent'};border-radius:${p.radius || 0}px;padding:4px 10px;`;
}

export const WIDGETS = {
  'game-clock': {
    title: 'Игровое время',
    defaults: { w: 200, h: 60, props: { fontSize: 36, color: '#ffffff', bg: 'rgba(0,0,0,.6)', radius: 8 } },
    schema: common,
    render(el, p, s) {
      box(el, p); el.style.alignItems = 'center';
      el.textContent = fmtTime(s.clockTime);
    },
  },

  'event-feed': {
    title: 'Лента событий',
    defaults: { w: 400, h: 240, props: { fontSize: 20, color: '#ffffff', bg: 'rgba(0,0,0,.5)', radius: 8, limit: 5, types: '' } },
    schema: [
      ...common,
      { key: 'limit', label: 'Сколько показывать', type: 'number' },
      { key: 'types', label: 'Типы через запятую (пусто = все)', type: 'text' },
    ],
    render(el, p, s) {
      box(el, p, 'flex-end');
      const allow = (p.types || '').split(',').map(x => x.trim()).filter(Boolean);
      const items = s.feed.filter(e => !allow.length || allow.includes(e.type)).slice(-(p.limit || 5));
      el.innerHTML = '';
      for (const e of items) {
        const row = document.createElement('div');
        row.textContent = `${fmtTime(e.gameTime)}  ${e.type}`;
        el.appendChild(row);
      }
    },
  },

  'text': {
    title: 'Текст',
    defaults: { w: 300, h: 60, props: { text: 'Grand Final', fontSize: 32, color: '#ffffff', bg: 'transparent', radius: 0 } },
    schema: [{ key: 'text', label: 'Текст', type: 'text' }, ...common],
    render(el, p) { box(el, p); el.textContent = p.text || ''; },
  },

  'box': {
    title: 'Плашка / фон',
    defaults: { w: 300, h: 100, props: { bg: 'rgba(20,20,30,.8)', radius: 12 } },
    schema: [{ key: 'bg', label: 'Фон (CSS)', type: 'text' }, { key: 'radius', label: 'Скругление', type: 'number' }],
    render(el, p) { box(el, p); el.textContent = ''; },
  },
};
