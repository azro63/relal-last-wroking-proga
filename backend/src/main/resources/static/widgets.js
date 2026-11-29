// Реестр виджетов. Добавить новый виджет = одна запись в WIDGETS.
// render(el, props, state), где state = { clockTime, feed:[{type,gameTime,clock}], editor:bool }

export const fmtTime = s => {
  if (s == null || isNaN(s)) return '--:--';
  const neg = s < 0; s = Math.abs(Math.round(s));
  return (neg ? '-' : '') + Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
};
const fmtLong = s => {
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), sec = s % 60;
  return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(sec).padStart(2, '0');
};

if (!document.getElementById('w-style')) {
  const st = document.createElement('style'); st.id = 'w-style';
  st.textContent = '@keyframes w-ticker{from{transform:translateX(0)}to{transform:translateX(-100%)}}';
  document.head.appendChild(st);
}

const FONT = "'Segoe UI',Arial,sans-serif";

const common = [
  { key: 'fontSize', label: 'Размер шрифта', type: 'number' },
  { key: 'color', label: 'Цвет текста', type: 'color' },
  { key: 'bg', label: 'Фон (CSS-цвет или градиент)', type: 'text' },
  { key: 'radius', label: 'Скругление', type: 'number' },
];

const h = (tag, style, text) => {
  const e = document.createElement(tag);
  if (style) e.style.cssText = style;
  if (text != null) e.textContent = text;
  return e;
};

// подпись свойств: длинные строки (картинки) сокращаем, чтобы не сравнивать мегабайты
const sigOf = p => Object.entries(p).map(([k, v]) =>
  typeof v === 'string' && v.length > 200 ? k + ':' + v.length + v.slice(-40) : k + ':' + v).join('|');
const changed = (el, p) => { const s = sigOf(p); if (el._sig === s) return false; el._sig = s; return true; };

function box(el, p, justify = 'center', dir = 'column') {
  el.style.cssText = `width:100%;height:100%;box-sizing:border-box;overflow:hidden;display:flex;
    flex-direction:${dir};justify-content:${justify};align-items:${dir === 'column' ? 'stretch' : 'center'};
    font-family:${FONT};font-weight:600;font-size:${p.fontSize || 24}px;color:${p.color || '#fff'};
    background:${p.bg || 'transparent'};border-radius:${p.radius || 0}px;padding:4px 10px;`;
}
const centerText = (el, p, text) => { box(el, p); el.style.alignItems = 'center'; el.style.textAlign = 'center'; el.textContent = text; };

const lastEvent = (s, type) => { for (let i = s.feed.length - 1; i >= 0; i--) if (s.feed[i].type === type) return s.feed[i]; return null; };

export const WIDGETS = {
  // ---------- данные из игры ----------
  'game-clock': {
    title: 'Игровое время',
    defaults: { w: 200, h: 60, props: { fontSize: 36, color: '#ffffff', bg: 'rgba(0,0,0,.6)', radius: 8 } },
    schema: common,
    render(el, p, s) { centerText(el, p, fmtTime(s.clockTime)); },
  },

  'event-feed': {
    title: 'Лента событий',
    defaults: { w: 400, h: 240, props: { fontSize: 20, color: '#ffffff', bg: 'rgba(0,0,0,.5)', radius: 8, limit: 5, types: '' } },
    schema: [...common,
      { key: 'limit', label: 'Сколько показывать', type: 'number' },
      { key: 'types', label: 'Типы через запятую (пусто = все)', type: 'text' }],
    render(el, p, s) {
      box(el, p, 'flex-end');
      const allow = (p.types || '').split(',').map(x => x.trim()).filter(Boolean);
      const items = s.feed.filter(e => !allow.length || allow.includes(e.type)).slice(-(p.limit || 5));
      el.innerHTML = '';
      for (const e of items) el.appendChild(h('div', 'white-space:nowrap', `${fmtTime(e.clock ?? e.gameTime)}  ${e.type}`));
    },
  },

  'roshan-timer': {
    title: 'Таймер Рошана',
    defaults: { w: 300, h: 56, props: { fontSize: 24, color: '#ffffff', bg: 'rgba(0,0,0,.6)', radius: 8, minSec: 480, maxSec: 660 } },
    schema: [...common,
      { key: 'minSec', label: 'Мин. респавн (сек)', type: 'number' },
      { key: 'maxSec', label: 'Макс. респавн (сек)', type: 'number' }],
    render(el, p, s) {
      const k = lastEvent(s, 'roshan_killed');
      let t = 'Рошан жив';
      if (k && s.clockTime != null) {
        const since = s.clockTime - (k.clock ?? k.gameTime), min = p.minSec || 480, max = p.maxSec || 660;
        if (since < min) t = `Рошан: ${fmtTime(min - since)} – ${fmtTime(max - since)}`;
        else if (since < max) t = `Рошан может быть: ${fmtTime(max - since)}`;
      }
      centerText(el, p, t);
    },
  },

  'aegis-timer': {
    title: 'Таймер Аегиса',
    defaults: { w: 260, h: 56, props: { fontSize: 24, color: '#ffd24d', bg: 'rgba(0,0,0,.6)', radius: 8, duration: 300 } },
    schema: [...common, { key: 'duration', label: 'Время жизни (сек)', type: 'number' }],
    render(el, p, s) {
      const k = lastEvent(s, 'aegis_picked_up');
      let left = 0;
      if (k && s.clockTime != null) left = (p.duration || 300) - (s.clockTime - (k.clock ?? k.gameTime));
      centerText(el, p, left > 0 ? `Аегис: ${fmtTime(left)}` : '');
      if (s.editor && left <= 0) el.textContent = 'Аегис (нет)';
    },
  },

  // ---------- ручные / оформление ----------
  'series-score': {
    title: 'Счёт серии (Bo)',
    defaults: { w: 700, h: 64, props: {
      nameA: 'Team A', nameB: 'Team B', scoreA: 0, scoreB: 0, bestOf: 'BO3',
      colorA: '#1f6f3f', colorB: '#8a2a2a', logoA: '', logoB: '', fontSize: 28, color: '#ffffff', radius: 10 } },
    schema: [
      { key: 'nameA', label: 'Команда A', type: 'text' }, { key: 'scoreA', label: 'Счёт A', type: 'number' },
      { key: 'colorA', label: 'Цвет A', type: 'color' }, { key: 'logoA', label: 'Логотип A', type: 'image' },
      { key: 'nameB', label: 'Команда B', type: 'text' }, { key: 'scoreB', label: 'Счёт B', type: 'number' },
      { key: 'colorB', label: 'Цвет B', type: 'color' }, { key: 'logoB', label: 'Логотип B', type: 'image' },
      { key: 'bestOf', label: 'Формат (BO3...)', type: 'text' },
      { key: 'fontSize', label: 'Размер шрифта', type: 'number' }, { key: 'color', label: 'Цвет текста', type: 'color' },
      { key: 'radius', label: 'Скругление', type: 'number' }],
    render(el, p) {
      if (!changed(el, p)) return;
      el.style.cssText = `width:100%;height:100%;display:flex;align-items:stretch;overflow:hidden;font-family:${FONT};font-weight:700;
        font-size:${p.fontSize || 28}px;color:${p.color || '#fff'};border-radius:${p.radius || 0}px;`;
      el.innerHTML = '';
      const side = (name, logo, color, right) => {
        const d = h('div', `flex:1;min-width:0;display:flex;align-items:center;gap:10px;padding:0 14px;background:${color};${right ? 'flex-direction:row-reverse;' : ''}`);
        if (logo) { const i = h('img', 'height:80%;max-width:30%;object-fit:contain'); i.src = logo; d.appendChild(i); }
        d.appendChild(h('div', `flex:1;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;text-align:${right ? 'right' : 'left'}`, name));
        return d;
      };
      const score = v => h('div', 'width:1.6em;display:flex;align-items:center;justify-content:center;background:rgba(0,0,0,.75);font-size:1.2em', String(v ?? 0));
      el.append(side(p.nameA, p.logoA, p.colorA, false), score(p.scoreA),
        h('div', 'display:flex;align-items:center;padding:0 8px;background:rgba(0,0,0,.9);font-size:.5em;opacity:.8', p.bestOf || ''),
        score(p.scoreB), side(p.nameB, p.logoB, p.colorB, true));
    },
  },

  'image': {
    title: 'Картинка / логотип',
    defaults: { w: 300, h: 200, props: { src: '', fit: 'contain', opacity: 1, radius: 0 } },
    schema: [
      { key: 'src', label: 'Файл картинки', type: 'image' },
      { key: 'fit', label: 'Вписывание', type: 'select', options: ['contain', 'cover', 'fill'] },
      { key: 'opacity', label: 'Прозрачность (0-1)', type: 'number' },
      { key: 'radius', label: 'Скругление', type: 'number' }],
    render(el, p, s) {
      if (!changed(el, p)) return;
      el.style.cssText = 'width:100%;height:100%;';
      el.innerHTML = '';
      if (p.src) {
        const i = h('img', `width:100%;height:100%;object-fit:${p.fit || 'contain'};opacity:${p.opacity ?? 1};border-radius:${p.radius || 0}px;display:block`);
        i.src = p.src; el.appendChild(i);
      } else if (s.editor) {
        el.appendChild(h('div', 'width:100%;height:100%;display:flex;align-items:center;justify-content:center;border:2px dashed #888;color:#aaa;font:14px sans-serif;text-align:center', 'Загрузи картинку в панели справа'));
      }
    },
  },

  'text': {
    title: 'Текст',
    defaults: { w: 300, h: 60, props: { text: 'Grand Final', fontSize: 32, color: '#ffffff', bg: 'transparent', radius: 0 } },
    schema: [{ key: 'text', label: 'Текст', type: 'text' }, ...common],
    render(el, p) { centerText(el, p, p.text || ''); },
  },

  'ticker': {
    title: 'Бегущая строка',
    defaults: { w: 1000, h: 44, props: { text: 'Добро пожаловать на турнир!   •   Следите за обновлениями', fontSize: 24, color: '#ffffff', bg: 'rgba(0,0,0,.6)', radius: 0, duration: 20 } },
    schema: [{ key: 'text', label: 'Текст', type: 'text' }, { key: 'duration', label: 'Время прохода (сек)', type: 'number' }, ...common],
    render(el, p) {
      if (!changed(el, p)) return;      // не перезапускаем анимацию каждую секунду
      box(el, p, 'center'); el.style.padding = '0';
      el.innerHTML = '';
      el.appendChild(h('div', `display:inline-block;white-space:nowrap;padding-left:100%;animation:w-ticker ${p.duration || 20}s linear infinite`, p.text || ''));
    },
  },

  'countdown': {
    title: 'Обратный отсчёт',
    defaults: { w: 360, h: 80, props: { label: 'Начало через', target: '', endText: 'Начинаем!', fontSize: 36, color: '#ffffff', bg: 'rgba(0,0,0,.6)', radius: 10 } },
    schema: [{ key: 'label', label: 'Подпись', type: 'text' }, { key: 'target', label: 'Дата и время цели', type: 'datetime-local' },
      { key: 'endText', label: 'Текст по окончании', type: 'text' }, ...common],
    render(el, p) {
      const t = p.target ? new Date(p.target).getTime() : NaN;
      let txt = '--:--';
      if (!isNaN(t)) { const left = Math.ceil((t - Date.now()) / 1000); txt = left > 0 ? fmtLong(left) : (p.endText || ''); }
      box(el, p); el.style.alignItems = 'center'; el.style.textAlign = 'center';
      el.innerHTML = '';
      if (p.label) el.appendChild(h('div', 'font-size:.45em;opacity:.8', p.label));
      el.appendChild(h('div', '', txt));
    },
  },

  'real-clock': {
    title: 'Текущее время',
    defaults: { w: 140, h: 44, props: { fontSize: 24, color: '#ffffff', bg: 'rgba(0,0,0,.5)', radius: 8 } },
    schema: common,
    render(el, p) { centerText(el, p, new Date().toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })); },
  },

  'box': {
    title: 'Плашка / фон',
    defaults: { w: 300, h: 100, props: { bg: 'rgba(20,20,30,.8)', radius: 12 } },
    schema: [{ key: 'bg', label: 'Фон (CSS-цвет или градиент)', type: 'text' }, { key: 'radius', label: 'Скругление', type: 'number' }],
    render(el, p) { box(el, p); el.textContent = ''; },
  },
};
