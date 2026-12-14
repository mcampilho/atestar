// Atestar web app: UI wiring. Pure logic lives in domain.js, data access in dgeg.js / repo.js.
import {
  FUELS, RADII, SORTS, LOCALE_TAGS, rank, placeCentre, priceText, moneyText, distanceText, ageOf, nowLisbon,
  isOpen, hoursFor, parsePositiveDecimal,
} from './domain.js';
import { Repository } from './repo.js';
import { loadSettings, saveSettings } from './settings.js';
import { LANGUAGES, pickLanguage, translator } from './lang.js';

export const VERSION = '0.1.0';
const MAX_ITEMS = 200;
const COARSE_M = 1500;
const DGEG_SITE = 'https://precoscombustiveis.dgeg.gov.pt/';

const $ = (id) => document.getElementById(id);
const repo = new Repository();
const S = {
  settings: loadSettings(),
  data: null, // {snapshot, lastRefresh, dataDate}
  gps: null, // {lat, lon, accuracy}
  locError: null, // 'denied' | 'insecure' | 'unavailable'
  ranked: [],
  now: nowLisbon(),
  tab: 'list',
};
let lang = 'en';
let t = translator('en');
let installEvent = null;

// --- Small helpers -----------------------------------------------------------------------------

/** Builds a DOM node. Text is always set as text (never HTML): station data comes from the network. */
function h(tag, attrs, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs ?? {})) {
    if (v == null || v === false) continue;
    if (k === 'class') e.className = v;
    else if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
    else if (['value', 'checked', 'selected', 'disabled', 'hidden'].includes(k)) e[k] = v;
    else e.setAttribute(k, v === true ? '' : v);
  }
  const add = (kid) => {
    if (kid == null || kid === false) return;
    if (Array.isArray(kid)) kid.forEach(add);
    else e.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
  };
  kids.forEach(add);
  return e;
}

const ICONS = {
  refresh: 'M17.65 6.35A7.96 7.96 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4z',
  gear: 'M19.14 12.94a7.07 7.07 0 0 0 .06-.94c0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96a7.03 7.03 0 0 0-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84a.48.48 0 0 0-.48.41l-.36 2.54c-.59.24-1.13.56-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.48.48 0 0 0 .12.61l2.03 1.58a7.4 7.4 0 0 0 0 1.88l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.48-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.48.48 0 0 0-.12-.61zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z',
  list: 'M3 13h2v-2H3zm0 4h2v-2H3zm0-8h2V7H3zm4 4h14v-2H7zm0 4h14v-2H7zM7 7v2h14V7z',
  map: 'M20.5 3l-.16.03L15 5.1 9 3 3.36 4.9c-.21.07-.36.25-.36.48V20.5a.5.5 0 0 0 .5.5l.16-.03L9 18.9l6 2.1 5.64-1.9c.21-.07.36-.25.36-.48V3.5a.5.5 0 0 0-.5-.5zM15 19l-6-2.11V5l6 2.11z',
};
const svgIcon = (d) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;
// The standard "my location" symbol: a dot inside a ring with four ticks.
const LOCATE_SVG = '<svg viewBox="0 0 24 24" aria-hidden="true"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="6.5"/><path d="M12 2v3.5M12 18.5V22M2 12h3.5M18.5 12H22"/></g><circle cx="12" cy="12" r="3" fill="currentColor"/></svg>';

function toast(text, ms = 5000) {
  const el = $('toast');
  el.textContent = text;
  el.hidden = false;
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => { el.hidden = true; }, ms);
}

const fuelOf = (id) => FUELS.find((f) => f.id === id) ?? FUELS[0];
const upper = (s) => s.toUpperCase();
const dateText = (ms, utc) => new Intl.DateTimeFormat(LOCALE_TAGS[lang], {
  dateStyle: 'short', timeStyle: 'short', ...(utc ? { timeZone: 'UTC' } : {}),
}).format(new Date(ms));

function ageText(updatedAt) {
  const a = ageOf(updatedAt, S.now);
  return t(a.unit === 'minutes' ? 'age_minutes' : a.unit === 'hours' ? 'age_hours' : 'age_days', a.value);
}

/** Green (cheap) to red (dear), same HSV scale as the Android pins. */
function pinColour(tt) {
  const hue = 120 * (1 - tt), s = 0.75, v = 0.7;
  const f = (n) => { const k = (n + hue / 60) % 6; return v - v * s * Math.max(0, Math.min(k, 4 - k, 1)); };
  return `rgb(${Math.round(f(5) * 255)} ${Math.round(f(3) * 255)} ${Math.round(f(1) * 255)})`;
}

function update_settings(patch) {
  S.settings = { ...S.settings, ...patch };
  saveSettings(S.settings);
}

// --- Language ----------------------------------------------------------------------------------

function applyLanguage() {
  const wanted = S.settings.lang;
  lang = LANGUAGES.some((l) => l.code === wanted) ? wanted : pickLanguage(navigator.languages ?? [navigator.language]);
  t = translator(lang);
  document.documentElement.lang = lang;
  for (const e of document.querySelectorAll('[data-i18n]')) e.textContent = t(e.dataset.i18n);
  for (const e of document.querySelectorAll('[data-i18n-label]')) {
    const label = t(e.dataset.i18nLabel);
    e.setAttribute('aria-label', label);
    e.title = label;
  }
  const fuel = $('fuel');
  fuel.replaceChildren(...FUELS.map((f) => h('option', { value: f.id }, t(f.text))));
  fuel.value = S.settings.fuelId;
  $('sort').replaceChildren(...SORTS.map((s) => h('button', {
    type: 'button', 'data-sort': s, onclick: () => { update_settings({ sort: s }); update(); },
  }, t(s === 'NEAREST' ? 'sort_nearest' : s === 'CHEAPEST' ? 'sort_cheapest' : 'sort_economical_short'))));
  setMapAttribution();
}

// --- Location ----------------------------------------------------------------------------------

function locate({ precise = false } = {}) {
  return new Promise((resolve) => {
    if (!('geolocation' in navigator)) { S.locError = 'unavailable'; resolve(null); return; }
    if (!window.isSecureContext) { S.locError = 'insecure'; resolve(null); return; }
    navigator.geolocation.getCurrentPosition(
      (p) => {
        S.locError = null;
        S.gps = { lat: p.coords.latitude, lon: p.coords.longitude, accuracy: p.coords.accuracy ?? 0 };
        resolve(S.gps);
      },
      (e) => { S.locError = e.code === 1 ? 'denied' : 'unavailable'; resolve(null); },
      { enableHighAccuracy: true, timeout: precise ? 20000 : 12000, maximumAge: precise ? 0 : 120000 },
    );
  });
}

const locErrorText = () => (S.locError === 'denied' ? t('web_location_denied')
  : S.locError === 'insecure' ? t('web_location_insecure') : t('map_location_unavailable'));

function origin() {
  const snap = S.data?.snapshot;
  if (S.settings.manualPlace && snap) {
    const c = placeCentre(snap, S.settings.manualPlace);
    if (c) return c;
  }
  return S.gps;
}

// --- Rendering ---------------------------------------------------------------------------------

function compute() {
  const snap = S.data?.snapshot;
  const o = origin();
  const s = S.settings;
  S.ranked = snap && o ? rank(snap, {
    fuelId: s.fuelId, origin: o, sort: s.sort, car: { consumptionLPer100Km: s.consumptionLPer100Km, fillLitres: s.fillLitres },
    radiusKm: s.radiusKm, brands: s.brands, discountMilliByBrand: s.discountMilliByBrand, maxAgeDays: s.maxAgeDays, now: S.now,
  }).slice(0, MAX_ITEMS) : [];
}

function renderStatus() {
  const el = $('status');
  const { refreshing, error } = repo.state;
  el.classList.toggle('error', Boolean(error));
  $('btn-refresh').classList.toggle('spin', refreshing);
  if (refreshing) el.textContent = t('status_updating');
  else if (error) el.textContent = t('status_failed', error);
  else if (S.data) el.textContent = t('status_line', dateText(S.data.dataDate, true), dateText(S.data.lastRefresh, false));
  else el.textContent = t('empty_no_data');
}

function renderFilters() {
  const s = S.settings;
  $('fuel').value = s.fuelId;
  for (const b of $('sort').children) b.setAttribute('aria-pressed', String(b.dataset.sort === s.sort));
  $('chip-radius').textContent = t('radius_chip', s.radiusKm);
  $('chip-brands').textContent = s.brands.length === 0 ? t('brands_all') : t('brands_n', s.brands.length);
}

function renderCards() {
  const box = $('cards');
  const s = S.settings;
  if (!S.data) {
    box.replaceChildren(h('div', { class: 'notice' }, t(repo.state.refreshing ? 'status_updating' : 'empty_no_data')));
    return;
  }
  if (!origin()) {
    box.replaceChildren(h('div', { class: 'notice' },
      h('h2', {}, t('location_needed_title')),
      h('p', {}, S.locError ? locErrorText() : t('location_needed_body')),
      h('div', { class: 'actions' },
        h('button', { class: 'btn primary', type: 'button', onclick: allowLocation }, t('location_allow')),
        h('button', { class: 'btn', type: 'button', onclick: openPlaceDialog }, t('location_choose_place')))));
    return;
  }
  const title = h('div', { class: 'list-title' }, s.manualPlace ? t('near_place', s.manualPlace) : t('near_you'));
  if (S.ranked.length === 0) {
    box.replaceChildren(title, h('div', { class: 'notice' }, t('empty_no_results', s.radiusKm)));
    return;
  }
  const unit = fuelOf(s.fuelId).unit === 'kg' ? '€/kg' : t('card_per_litre');
  box.replaceChildren(title, ...S.ranked.map((r) => {
    const discounted = (s.discountMilliByBrand[upper(r.station.brand)] ?? 0) > 0;
    return h('button', { class: 'card', type: 'button', onclick: () => openDetail(r) },
      h('div', { class: 'name' }, r.station.name || r.station.brand),
      h('div', { class: 'price' }, priceText(r.priceMilli, lang), h('small', {}, discounted ? `${unit} · ${t('card_discount')}` : unit)),
      h('div', { class: 'sub' }, [r.station.brand, r.station.municipality].filter(Boolean).join(' · ')),
      h('div', { class: 'sub' }, `${t('card_distance', distanceText(r.distanceKm, lang))} · ${ageText(r.updatedAt)}`),
      h('div', { class: 'eco' }, t('card_eco_line', distanceText(s.fillLitres, lang), moneyText(r.totalCost, lang), moneyText(r.tripCost, lang))),
      r.savingVsNearest >= 0.01 ? h('div', { class: 'save' }, t('card_saving', moneyText(r.savingVsNearest, lang))) : null);
  }));
}

function update() {
  S.now = nowLisbon();
  compute();
  renderStatus();
  renderFilters();
  renderCards();
  renderMap();
}

// --- Map ---------------------------------------------------------------------------------------

let map, markers, originLayer, osmAttr = '', viewKey = '', fitPending = false;

function initMap() {
  map = L.map('map', { zoomControl: true, attributionControl: true }).setView([39.6, -8.0], 7);
  map.attributionControl.setPrefix(false);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 }).addTo(map);
  markers = L.layerGroup().addTo(map);
  originLayer = L.layerGroup().addTo(map);
  new ResizeObserver(() => { map.invalidateSize(); applyFit(); }).observe($('map'));
}

function setMapAttribution() {
  if (!map) return;
  if (osmAttr) map.attributionControl.removeAttribution(osmAttr);
  osmAttr = `<a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">${t('osm_attribution')}</a> · Leaflet`;
  map.attributionControl.addAttribution(osmAttr);
}

function applyFit() {
  const o = origin();
  if (!fitPending || !o || $('map').clientWidth === 0) return;
  fitPending = false;
  map.fitBounds(L.latLng(o.lat, o.lon).toBounds(S.settings.radiusKm * 2000), { maxZoom: 14, animate: false });
}

function originIcon(cls) {
  return L.divIcon({ className: `origin-icon ${cls}`, html: '<div class="halo"><div class="dot"></div></div>', iconSize: [0, 0] });
}

function renderMap() {
  if (!map) return;
  markers.clearLayers();
  originLayer.clearLayers();
  const o = origin();
  if (o) {
    const key = `${o.lat.toFixed(3)},${o.lon.toFixed(3)},${S.settings.radiusKm}`;
    if (key !== viewKey) { viewKey = key; fitPending = true; }
  }
  const prices = S.ranked.map((r) => r.priceMilli);
  const lo = Math.min(...prices), hi = Math.max(...prices);
  for (const r of S.ranked) {
    const tt = hi > lo ? (r.priceMilli - lo) / (hi - lo) : 0;
    const pin = h('div', { class: 'pin', style: `background:${pinColour(tt)};border-top-color:${pinColour(tt)}` }, priceText(r.priceMilli, lang));
    L.marker([r.station.lat, r.station.lon], {
      icon: L.divIcon({ className: 'pin-icon', html: pin, iconSize: [0, 0] }), title: r.station.name, keyboard: true,
      zIndexOffset: Math.round((1 - tt) * 500), // cheap (green) pins above dear ones
    }).on('click', () => openDetail(r)).addTo(markers);
  }
  // The origin dot is drawn last so it stays visible above the pins.
  if (S.settings.manualPlace && S.gps) {
    L.marker([S.gps.lat, S.gps.lon], { icon: originIcon('me'), interactive: false, zIndexOffset: 900 }).addTo(originLayer);
  }
  if (o) L.marker([o.lat, o.lon], { icon: originIcon(''), interactive: false, zIndexOffset: 1000 }).addTo(originLayer);
  applyFit();
}

async function centreOnMe() {
  const btn = $('btn-locate');
  btn.disabled = true;
  const fix = await locate({ precise: true });
  btn.disabled = false;
  if (!fix) { toast(locErrorText()); update(); return; }
  if (fix.accuracy > COARSE_M) toast(t('web_location_coarse', distanceText(fix.accuracy / 1000, lang)), 8000);
  update();
  map.setView([fix.lat, fix.lon], 14);
}

async function allowLocation() {
  update_settings({ manualPlace: null });
  const fix = await locate({ precise: true });
  if (!fix) toast(locErrorText());
  else if (fix.accuracy > COARSE_M) toast(t('web_location_coarse', distanceText(fix.accuracy / 1000, lang)), 8000);
  update();
  renderSettings();
}

// --- Dialogs -----------------------------------------------------------------------------------

function showDialog(body, foot) {
  const dlg = $('dlg');
  dlg.replaceChildren(h('div', { class: 'dlg-body' }, body), foot ? h('div', { class: 'dlg-foot' }, foot) : null);
  if (!dlg.open) dlg.showModal();
  return dlg;
}
const closeDialog = () => { const d = $('dlg'); if (d.open) d.close(); };
const closeButton = () => h('button', { class: 'btn', type: 'button', onclick: closeDialog }, t('action_close'));

function openRadiusDialog() {
  showDialog([
    h('h2', {}, t('radius_title')),
    h('div', { class: 'pick-list' }, RADII.map((r) => h('button', {
      type: 'button', class: r === S.settings.radiusKm ? 'on' : '',
      onclick: () => { update_settings({ radiusKm: r }); closeDialog(); update(); },
    }, t('radius_chip', r)))),
  ], closeButton());
}

function openBrandsDialog() {
  const snap = S.data?.snapshot;
  if (!snap) return;
  const counts = new Map();
  for (const st of snap.stations) if (st.brand) counts.set(st.brand, (counts.get(st.brand) ?? 0) + 1);
  const brands = [...counts.keys()].sort((a, b) => counts.get(b) - counts.get(a) || a.localeCompare(b));
  const chosen = new Set(S.settings.brands.map(upper));
  const boxes = brands.map((b) => h('label', {}, h('input', { type: 'checkbox', value: b, checked: chosen.has(upper(b)) }), `${b} (${counts.get(b)})`));
  const apply = (list) => { update_settings({ brands: list }); closeDialog(); update(); };
  showDialog([
    h('h2', {}, t('brands_title')),
    h('p', { class: 'sub' }, t('web_all_brands_hint')),
    h('div', { class: 'pick-list' }, boxes),
  ], [
    h('button', { class: 'btn', type: 'button', onclick: () => apply([]) }, t('action_clear')),
    h('button', { class: 'btn', type: 'button', onclick: closeDialog }, t('action_cancel')),
    h('button', { class: 'btn primary', type: 'button', onclick: () => apply(boxes.map((l) => l.firstChild).filter((i) => i.checked).map((i) => i.value)) }, t('action_ok')),
  ]);
}

function openPlaceDialog() {
  const snap = S.data?.snapshot;
  if (!snap) { toast(t('empty_no_data')); return; }
  const byName = new Map();
  for (const st of snap.stations) if (st.municipality && !byName.has(st.municipality)) byName.set(st.municipality, st.district);
  const collator = new Intl.Collator(LOCALE_TAGS[lang]);
  const names = [...byName.keys()].sort(collator.compare);
  const list = h('div', { class: 'pick-list' });
  const search = h('input', { type: 'search', placeholder: t('web_search_place'), 'aria-label': t('web_search_place') });
  const fold = (s) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
  const fill = () => {
    const q = fold(search.value.trim());
    const hits = names.filter((n) => fold(n).includes(q));
    list.replaceChildren(...(hits.length === 0 ? [h('p', { class: 'sub' }, t('web_no_place'))] : hits.map((n) => h('button', {
      type: 'button', class: n === S.settings.manualPlace ? 'on' : '',
      onclick: () => { update_settings({ manualPlace: n }); viewKey = ''; closeDialog(); update(); renderSettings(); },
    }, h('span', {}, n), h('span', { class: 'sub' }, byName.get(n))))));
  };
  search.addEventListener('input', fill);
  fill();
  showDialog([h('h2', {}, t('place_title')), search, list], closeButton());
}

async function openDetail(r) {
  const st = r.station;
  const snap = S.data.snapshot;
  const stationPrices = snap.prices.filter((p) => p.stationId === st.id);
  const hoursBox = h('div', {}, h('p', { class: 'sub' }, t('detail_loading')));
  const badge = h('span', { class: 'badge' }, t('detail_loading'));
  const nav = `https://www.google.com/maps/dir/?api=1&destination=${st.lat},${st.lon}`;
  showDialog([
    h('h2', {}, st.name || st.brand),
    h('div', { class: 'sub' }, [st.brand, st.type].filter(Boolean).join(' · ')),
    h('div', {}, [st.address, [st.postcode, st.locality].filter(Boolean).join(' ')].filter(Boolean).join(', ')),
    h('div', {}, badge),
    h('h3', {}, t('detail_prices')),
    h('dl', { class: 'kv' }, FUELS.flatMap((f) => {
      const p = stationPrices.find((x) => x.fuelId === f.id);
      return p ? [h('dt', {}, t(f.text)), h('dd', {}, `${priceText(p.priceMilli, lang)} ${f.unit === 'kg' ? '€/kg' : t('card_per_litre')} · ${ageText(p.updatedAt)}`)] : [];
    })),
    hoursBox,
  ], [
    h('a', { class: 'btn primary', href: nav, target: '_blank', rel: 'noopener', style: 'display:inline-grid;place-items:center;text-decoration:none' }, t('action_navigate')),
    closeButton(),
  ]);

  const detail = await repo.detail(st.id);
  if (!$('dlg').open || !$('dlg').textContent.includes(st.name)) return; // closed or replaced meanwhile
  if (!detail) {
    badge.textContent = t('hours_unknown');
    hoursBox.replaceChildren(h('p', { class: 'sub' }, t('detail_unavailable')));
    return;
  }
  const open = isOpen(detail, nowLisbon());
  badge.textContent = open === true ? t('open_now') : open === false ? t('closed_now') : t('hours_unknown');
  badge.classList.toggle('open', open === true);
  badge.classList.toggle('closed', open === false);
  const hm = (m) => `${String(Math.floor(m / 60) % 24).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
  const rows = [['weekdays', 'hours_weekdays'], ['saturday', 'hours_saturday'], ['sunday', 'hours_sunday'], ['holidays', 'hours_holidays']].flatMap(([k, label]) => {
    const hrs = hoursFor(detail, k);
    const text = hrs.kind === 'open24' ? t('hours_24h') : hrs.kind === 'closed' ? t('hours_closed')
      : hrs.kind === 'ranges' ? hrs.ranges.map(([a, b]) => `${hm(a)}–${hm(b)}`).join(', ') : t('hours_unknown_short');
    return [h('dt', {}, t(label)), h('dd', {}, text)];
  });
  const tags = (list) => h('div', { class: 'tags' }, list.map((x) => h('span', { class: 'tag' }, x)));
  hoursBox.replaceChildren(
    h('h3', {}, t('hours_title')), h('dl', { class: 'kv' }, rows),
    ...(detail.services.length ? [h('h3', {}, t('detail_services')), tags(detail.services)] : []),
    ...(detail.payments.length ? [h('h3', {}, t('detail_payments')), tags(detail.payments)] : []));
}

// --- Settings ----------------------------------------------------------------------------------

function numberField(labelKey, value, onValid) {
  const input = h('input', { type: 'text', inputmode: 'decimal', value: String(value).replace('.', lang === 'en' ? '.' : ',') });
  input.addEventListener('change', () => {
    const v = parsePositiveDecimal(input.value);
    if (v === null) { input.value = String(value).replace('.', lang === 'en' ? '.' : ','); return; }
    onValid(v);
  });
  return h('label', {}, t(labelKey), input);
}

function renderSettings() {
  const s = S.settings;
  const snap = S.data?.snapshot;
  const discounts = Object.entries(s.discountMilliByBrand);
  const brandSelect = h('select', { 'aria-label': t('web_discount_brand') },
    ...(snap ? [...new Set(snap.stations.map((x) => upper(x.brand)).filter(Boolean))].sort().map((b) => h('option', { value: b }, b)) : []));
  const cents = h('input', { type: 'text', inputmode: 'decimal', placeholder: t('settings_discount_cents'), 'aria-label': t('settings_discount_cents') });
  const langSelect = h('select', { 'aria-label': t('settings_language_change'), onchange: (e) => {
    update_settings({ lang: e.target.value || null });
    applyLanguage();
    update();
    renderSettings();
  } }, h('option', { value: '', selected: !s.lang }, t('settings_language_system')),
  ...LANGUAGES.map((l) => h('option', { value: l.code, selected: s.lang === l.code }, l.name)));

  $('settings-body').replaceChildren(
    h('div', { class: 'group' }, h('h3', {}, t('settings_place')),
      h('p', {}, s.manualPlace ?? t('settings_place_gps')),
      h('div', { class: 'row' },
        h('button', { class: 'btn', type: 'button', onclick: openPlaceDialog }, t('location_choose_place')),
        s.manualPlace ? h('button', { class: 'btn', type: 'button', onclick: allowLocation }, t('location_allow')) : null)),
    h('div', { class: 'group' }, h('h3', {}, t('settings_car')),
      numberField('settings_consumption', s.consumptionLPer100Km, (v) => { update_settings({ consumptionLPer100Km: Math.min(v, 60) }); update(); }),
      numberField('settings_fill_litres', s.fillLitres, (v) => { update_settings({ fillLitres: Math.min(v, 500) }); update(); }),
      numberField('settings_stale_days', s.maxAgeDays, (v) => { update_settings({ maxAgeDays: Math.min(Math.max(1, Math.round(v)), 365) }); update(); })),
    h('div', { class: 'group' }, h('h3', {}, t('settings_discounts')),
      ...discounts.map(([b, milli]) => h('div', { class: 'row between' },
        h('span', {}, t('settings_discount_item', b, (milli / 10).toLocaleString(LOCALE_TAGS[lang], { maximumFractionDigits: 1 }))),
        h('button', { class: 'btn danger', type: 'button', onclick: () => {
          const next = { ...s.discountMilliByBrand }; delete next[b];
          update_settings({ discountMilliByBrand: next }); update(); renderSettings();
        } }, t('web_remove')))),
      snap ? h('div', { class: 'row' }, brandSelect, cents,
        h('button', { class: 'btn primary', type: 'button', onclick: () => {
          const v = parsePositiveDecimal(cents.value);
          if (v === null || !brandSelect.value) return;
          update_settings({ discountMilliByBrand: { ...s.discountMilliByBrand, [brandSelect.value]: Math.min(999, Math.round(v * 10)) } });
          update(); renderSettings();
        } }, t('settings_add_discount'))) : null),
    h('div', { class: 'group' }, h('h3', {}, t('settings_language')), langSelect),
    h('div', { class: 'group' }, h('h3', {}, t('settings_about')),
      h('p', {}, t('settings_about_dgeg')),
      h('a', { href: DGEG_SITE, target: '_blank', rel: 'noopener' }, t('web_source_link')),
      h('p', {}, t('web_licenses')),
      h('p', {}, `${t('web_version')} ${VERSION}`),
      installEvent ? h('button', { class: 'btn primary', type: 'button', onclick: async () => {
        installEvent.prompt();
        await installEvent.userChoice;
        installEvent = null;
        renderSettings();
      } }, t('web_install')) : null));
}

// --- Tabs and start ----------------------------------------------------------------------------

const wide = () => matchMedia('(min-width: 900px) and (orientation: landscape)').matches;

function setTab(tab) {
  S.tab = tab;
  document.body.dataset.tab = tab;
  for (const b of document.querySelectorAll('#tabs button')) {
    if (b.dataset.tab === tab) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current');
  }
  if (tab === 'settings') renderSettings();
  if (map) requestAnimationFrame(() => { map.invalidateSize(); applyFit(); });
}

async function refresh(manual) {
  await (manual ? repo.refreshNow() : repo.refreshIfStale());
  S.data = (await repo.load()) ?? S.data;
  update();
}

async function main() {
  initMap();
  applyLanguage();
  $('btn-refresh').innerHTML = svgIcon(ICONS.refresh);
  $('btn-settings').innerHTML = svgIcon(ICONS.gear);
  $('btn-locate').innerHTML = LOCATE_SVG;
  for (const e of document.querySelectorAll('[data-ico]')) e.innerHTML = svgIcon(ICONS[e.dataset.ico]);

  $('fuel').addEventListener('change', (e) => { update_settings({ fuelId: Number(e.target.value) }); update(); });
  $('chip-radius').addEventListener('click', openRadiusDialog);
  $('chip-brands').addEventListener('click', openBrandsDialog);
  $('btn-refresh').addEventListener('click', () => refresh(true));
  $('btn-locate').addEventListener('click', centreOnMe);
  $('btn-settings').addEventListener('click', () => setTab(S.tab === 'settings' ? 'list' : 'settings'));
  $('btn-settings-close').addEventListener('click', () => setTab('list'));
  for (const b of document.querySelectorAll('#tabs button')) b.addEventListener('click', () => setTab(b.dataset.tab));
  $('dlg').addEventListener('click', (e) => { if (e.target === $('dlg')) closeDialog(); });
  matchMedia('(min-width: 900px) and (orientation: landscape)').addEventListener('change', () => {
    if (wide() && S.tab === 'map') setTab('list');
    requestAnimationFrame(() => map.invalidateSize());
  });
  repo.onChange(() => renderStatus());
  document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') refresh(false); });
  window.addEventListener('beforeinstallprompt', (e) => { e.preventDefault(); installEvent = e; if (S.tab === 'settings') renderSettings(); });

  setTab('list');
  S.data = (await repo.load()) ?? null;
  update();
  if (!S.settings.manualPlace) locate().then(() => update());
  refresh(false);

  if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
    navigator.serviceWorker.register('sw.js').catch(() => {});
  }
}

main();
