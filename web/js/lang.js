import { TABLES } from './i18n.js';
import { format } from './domain.js';

/** Central list of supported languages (code, name shown in the picker). Add one here and in xml2i18n.py. */
export const LANGUAGES = [
  { code: 'en', name: 'English' },
  { code: 'pt', name: 'Português' },
  { code: 'es', name: 'Español' },
];

/** Picks a supported language from a list of browser languages ("pt-PT", "es-419", ...); English is the fallback. */
export function pickLanguage(preferred = [], supported = LANGUAGES.map((l) => l.code)) {
  for (const p of preferred) {
    const base = String(p).toLowerCase().split('-')[0];
    if (supported.includes(base)) return base;
  }
  return 'en';
}

/** Translator for one language; missing keys fall back to English, then to the key itself. */
export function translator(lang) {
  const table = TABLES[lang] ?? TABLES.en;
  return (key, ...args) => format(table[key] ?? TABLES.en[key] ?? key, ...args);
}
