// Pure logic (no DOM, no network): ported from the Android app's domain package so both behave the same.
//
// Times: DGEG writes local Portuguese wall-clock times ("2026-12-08 10:25"). They are kept as "naive" milliseconds
// (the wall-clock fields stored as if they were UTC), and "now" is the current wall-clock time in Lisbon in the same
// form. That way ages and opening hours are right wherever the browser is.

export const FUELS = [
  { key: 'GASOLINE_95', id: 3201, unit: 'L', text: 'fuel_gasoline_95' },
  { key: 'GASOLINE_95_SPECIAL', id: 3205, unit: 'L', text: 'fuel_gasoline_95_special' },
  { key: 'GASOLINE_98', id: 3400, unit: 'L', text: 'fuel_gasoline_98' },
  { key: 'GASOLINE_98_SPECIAL', id: 3405, unit: 'L', text: 'fuel_gasoline_98_special' },
  { key: 'DIESEL', id: 2101, unit: 'L', text: 'fuel_diesel' },
  { key: 'DIESEL_SPECIAL', id: 2105, unit: 'L', text: 'fuel_diesel_special' },
  { key: 'LPG', id: 1120, unit: 'L', text: 'fuel_lpg' },
  { key: 'CNG_KG', id: 1143, unit: 'kg', text: 'fuel_cng' },
  { key: 'LNG_KG', id: 1142, unit: 'kg', text: 'fuel_lng' },
];

export const SORTS = ['NEAREST', 'CHEAPEST', 'ECONOMICAL'];
export const RADII = [5, 10, 25, 50, 100];

/** Road distance is estimated as straight line times this factor. */
export const DETOUR_FACTOR = 1.3;

export const DEFAULT_SETTINGS = Object.freeze({
  fuelId: 3201,
  sort: 'ECONOMICAL',
  radiusKm: 25,
  brands: [],
  consumptionLPer100Km: 6.5,
  fillLitres: 40,
  maxAgeDays: 7,
  discountMilliByBrand: {},
  manualPlace: null,
  lang: null, // null = follow the browser
});

// --- Geography ---------------------------------------------------------------------------------

const EARTH_RADIUS_KM = 6371.0088;
const rad = (deg) => (deg * Math.PI) / 180;

export function haversineKm(lat1, lon1, lat2, lon2) {
  const dLat = rad(lat2 - lat1);
  const dLon = rad(lon2 - lon1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
}

/** Rough bounding box of Portugal incl. Madeira and the Azores; filters bad coordinates. */
export function isInPortugal(lat, lon) {
  return lat >= 32.3 && lat <= 42.3 && lon >= -31.5 && lon <= -6.0;
}

// --- Ranking -----------------------------------------------------------------------------------

/** What one fill-up really costs, counting the fuel burnt going to the station and back. */
export function effectiveCost(priceEur, roadKm, car) {
  const tripLitres = (2 * roadKm * car.consumptionLPer100Km) / 100;
  const tripCost = tripLitres * priceEur;
  const total = car.fillLitres * priceEur + tripCost;
  return { effectivePerLitre: total / car.fillLitres, tripCost, totalCost: total };
}

/**
 * @param snapshot {stations, prices}
 * @param q {fuelId, origin:{lat,lon}, sort, car:{consumptionLPer100Km, fillLitres}, radiusKm, brands, discountMilliByBrand, maxAgeDays, now}
 */
export function rank(snapshot, q) {
  const stations = new Map(snapshot.stations.map((s) => [s.id, s]));
  const brands = new Set((q.brands ?? []).map((b) => b.toUpperCase()));
  const discounts = q.discountMilliByBrand ?? {};
  const maxAgeMs = (q.maxAgeDays ?? 7) * 86_400_000;
  const candidates = [];
  for (const p of snapshot.prices) {
    if (p.fuelId !== q.fuelId || !(p.priceMilli > 0)) continue;
    if (q.now - p.updatedAt > maxAgeMs) continue;
    const st = stations.get(p.stationId);
    if (!st) continue;
    const brand = st.brand.toUpperCase();
    if (brands.size > 0 && !brands.has(brand)) continue;
    const distanceKm = haversineKm(q.origin.lat, q.origin.lon, st.lat, st.lon);
    if (distanceKm > q.radiusKm) continue;
    const discount = discounts[brand] ?? 0;
    const priceMilli = p.priceMilli - discount;
    const priceEur = Math.max(priceMilli, 1) / 1000;
    const roadKm = distanceKm * DETOUR_FACTOR;
    candidates.push({
      station: st, priceMilli, updatedAt: p.updatedAt, distanceKm, roadKm, savingVsNearest: 0,
      ...effectiveCost(priceEur, roadKm, q.car),
    });
  }
  let nearest = null;
  for (const c of candidates) if (nearest === null || c.distanceKm < nearest.distanceKm) nearest = c;
  if (nearest) {
    for (const c of candidates) c.savingVsNearest = (nearest.effectivePerLitre - c.effectivePerLitre) * q.car.fillLitres;
  }
  const by = {
    NEAREST: (a, b) => a.distanceKm - b.distanceKm,
    CHEAPEST: (a, b) => a.priceMilli - b.priceMilli || a.distanceKm - b.distanceKm,
    ECONOMICAL: (a, b) => a.effectivePerLitre - b.effectivePerLitre || a.distanceKm - b.distanceKm,
  };
  return candidates.sort(by[q.sort] ?? by.ECONOMICAL);
}

/** Centre of a municipality = average of its stations' coordinates; null if it has none. */
export function placeCentre(snapshot, municipality) {
  const sts = snapshot.stations.filter((s) => s.municipality === municipality);
  if (sts.length === 0) return null;
  return {
    lat: sts.reduce((a, s) => a + s.lat, 0) / sts.length,
    lon: sts.reduce((a, s) => a + s.lon, 0) / sts.length,
  };
}

// --- Text formatting ---------------------------------------------------------------------------

export const LOCALE_TAGS = { en: 'en-GB', pt: 'pt-PT', es: 'es-ES' };
const tag = (lang) => LOCALE_TAGS[lang] ?? LOCALE_TAGS.en;

function fixed(value, digits, lang) {
  return new Intl.NumberFormat(tag(lang), {
    minimumFractionDigits: digits, maximumFractionDigits: digits, useGrouping: false,
  }).format(value);
}

/** 1639 -> "1,639" (pt/es) or "1.639" (en). */
export const priceText = (milli, lang) => fixed(milli / 1000, 3, lang);
export const moneyText = (eur, lang) => fixed(eur, 2, lang);
/** Under 10 km one decimal, otherwise whole kilometres. */
export const distanceText = (km, lang) => (km < 10 ? fixed(km, 1, lang) : fixed(km, 0, lang));

export function ageOf(updatedAt, now) {
  const ms = Math.max(0, now - updatedAt);
  const minutes = Math.floor(ms / 60_000);
  const hours = Math.floor(ms / 3_600_000);
  const days = Math.floor(ms / 86_400_000);
  if (hours < 1) return { unit: 'minutes', value: minutes };
  if (days < 1) return { unit: 'hours', value: hours };
  return { unit: 'days', value: days };
}

/** Replaces %1$s / %1$d style placeholders (as in the Android strings). */
export function format(template, ...args) {
  return template.replace(/%(\d+)\$[sd]/g, (_, n) => String(args[Number(n) - 1] ?? ''));
}

/** Parses a user-typed decimal accepting both "6,5" and "6.5"; null if invalid or not positive. */
export function parsePositiveDecimal(text) {
  const v = Number(String(text).trim().replace(',', '.'));
  return Number.isFinite(v) && v > 0 ? v : null;
}

// --- Naive Lisbon time -------------------------------------------------------------------------

/** "1,639 €" or "1,639 €/litro" -> 1639 (thousandths of EUR); null if invalid or not positive. */
export function parsePriceMilli(text) {
  if (text == null) return null;
  const m = /\d+(?:[.,]\d+)?/.exec(String(text));
  if (!m) return null;
  const milli = Math.round(Number(m[0].replace(',', '.')) * 1000);
  return Number.isFinite(milli) && milli > 0 ? milli : null;
}

/** "2026-12-08 10:25" -> naive ms; null if invalid. */
export function parseDgegDate(text) {
  const m = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/.exec(String(text ?? '').trim());
  if (!m) return null;
  const [y, mo, d, h, mi] = m.slice(1).map(Number);
  return Date.UTC(y, mo - 1, d, h, mi);
}

/** Current wall-clock time in Lisbon, as naive ms. */
export function nowLisbon(nowMs = Date.now()) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Europe/Lisbon', hourCycle: 'h23',
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  }).formatToParts(new Date(nowMs));
  const g = (t) => Number(parts.find((p) => p.type === t).value);
  return Date.UTC(g('year'), g('month') - 1, g('day'), g('hour'), g('minute'));
}

// --- Opening hours -----------------------------------------------------------------------------

const RANGE = /(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})/g;

/** Understands "07:00-23:00", several ranges, "Aberto 24 horas", "00:00-00:00", "Fechado"; else unknown. */
export function parseHours(text) {
  const t = String(text ?? '').trim();
  if (t === '') return { kind: 'unknown' };
  if (/24/i.test(t) && /hora/i.test(t)) return { kind: 'open24' };
  if (t.toLowerCase() === 'fechado') return { kind: 'closed' };
  const ranges = [];
  for (const m of t.matchAll(RANGE)) {
    const [h1, m1, h2, m2] = m.slice(1).map(Number);
    if (h1 > 24 || h2 > 24 || m1 > 59 || m2 > 59) continue;
    ranges.push([h1 * 60 + m1, h2 * 60 + m2]);
  }
  if (ranges.length === 0) return { kind: 'unknown' };
  if (ranges.some(([a, b]) => a === b)) return { kind: 'open24' }; // 00:00-00:00
  // end <= start means it crosses midnight; stored as [start, endExclusive] in minutes from midnight.
  return { kind: 'ranges', ranges: ranges.map(([a, b]) => [a, b <= a ? b + 1440 : b]) };
}

const pad = (n) => String(n).padStart(2, '0');
const key = (ms) => { const d = new Date(ms); return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`; };

/** Gregorian Easter Sunday as naive ms at midnight (Meeus/Jones/Butcher). */
export function easter(year) {
  const a = year % 19, b = Math.floor(year / 100), c = year % 100;
  const d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3), h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31);
  const day = ((h + l - 7 * m + 114) % 31) + 1;
  return Date.UTC(year, month - 1, day);
}

/** Portuguese national holidays of a year as "YYYY-MM-DD" strings. */
export function holidays(year) {
  const e = easter(year);
  const fixed = [[1, 1], [4, 25], [5, 1], [6, 10], [8, 15], [10, 5], [11, 1], [12, 1], [12, 8], [12, 25]]
    .map(([m, d]) => Date.UTC(year, m - 1, d));
  const day = 86_400_000;
  return new Set([...fixed, e - 2 * day, e, e + 60 * day].map(key)); // Good Friday, Easter, Corpus Christi
}

export const isHoliday = (ms) => holidays(new Date(ms).getUTCFullYear()).has(key(ms));

export function dayKind(ms) {
  if (isHoliday(ms)) return 'holidays';
  const dow = new Date(ms).getUTCDay();
  if (dow === 6) return 'saturday';
  if (dow === 0) return 'sunday';
  return 'weekdays';
}

export const hoursFor = (detail, kind) => parseHours(detail?.[kind]);

/** true/false when known, null when today's hours are unknown. `now` is naive Lisbon ms. */
export function isOpen(detail, now) {
  const today = hoursFor(detail, dayKind(now));
  const d = new Date(now);
  const minute = d.getUTCHours() * 60 + d.getUTCMinutes();
  const yesterday = hoursFor(detail, dayKind(now - 86_400_000));
  // A range of yesterday that ran past midnight can still be open now.
  const carryOver = yesterday.kind === 'ranges' && yesterday.ranges.some(([, end]) => end > 1440 && minute < end - 1440);
  switch (today.kind) {
    case 'open24': return true;
    case 'unknown': return carryOver ? true : null;
    case 'closed': return carryOver;
    default: return carryOver || today.ranges.some(([a, b]) => minute >= a && minute < b);
  }
}
