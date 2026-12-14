import { DEFAULT_SETTINGS, FUELS, RADII, SORTS } from './domain.js';

const KEY = 'atestar.settings.v1';

/** Makes any stored/foreign object a valid settings object (unknown or bad values fall back to defaults). */
export function sanitize(raw) {
  const s = { ...DEFAULT_SETTINGS, discountMilliByBrand: {}, brands: [] };
  if (!raw || typeof raw !== 'object') return s;
  if (FUELS.some((f) => f.id === raw.fuelId)) s.fuelId = raw.fuelId;
  if (SORTS.includes(raw.sort)) s.sort = raw.sort;
  if (RADII.includes(raw.radiusKm)) s.radiusKm = raw.radiusKm;
  if (Array.isArray(raw.brands)) s.brands = raw.brands.filter((b) => typeof b === 'string' && b !== '');
  const pos = (v, max) => (typeof v === 'number' && Number.isFinite(v) && v > 0 && v <= max ? v : null);
  s.consumptionLPer100Km = pos(raw.consumptionLPer100Km, 60) ?? s.consumptionLPer100Km;
  s.fillLitres = pos(raw.fillLitres, 500) ?? s.fillLitres;
  s.maxAgeDays = Math.round(pos(raw.maxAgeDays, 365) ?? s.maxAgeDays);
  if (raw.discountMilliByBrand && typeof raw.discountMilliByBrand === 'object') {
    for (const [brand, milli] of Object.entries(raw.discountMilliByBrand)) {
      if (Number.isInteger(milli) && milli > 0 && milli < 1000) s.discountMilliByBrand[brand.toUpperCase()] = milli;
    }
  }
  if (typeof raw.manualPlace === 'string' && raw.manualPlace !== '') s.manualPlace = raw.manualPlace;
  if (typeof raw.lang === 'string' && raw.lang !== '') s.lang = raw.lang;
  return s;
}

export function loadSettings(storage = globalThis.localStorage) {
  try {
    return sanitize(JSON.parse(storage.getItem(KEY)));
  } catch {
    return sanitize(null);
  }
}

export function saveSettings(settings, storage = globalThis.localStorage) {
  try {
    storage.setItem(KEY, JSON.stringify(settings));
  } catch {
    // Storage full or blocked: the app keeps working with the in-memory settings.
  }
}
