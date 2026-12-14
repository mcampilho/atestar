import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { TABLES } from '../../web/js/i18n.js';
import { LANGUAGES, pickLanguage, translator } from '../../web/js/lang.js';

const placeholders = (s) => [...s.matchAll(/%(\d+)\$[sd]/g)].map((m) => m[1]).sort().join(',');

test('every language has exactly the English keys', () => {
  const en = Object.keys(TABLES.en).sort();
  for (const { code } of LANGUAGES) {
    assert.deepEqual(Object.keys(TABLES[code]).sort(), en, code);
  }
});

test('no empty texts and the same placeholders in every language', () => {
  for (const [key, text] of Object.entries(TABLES.en)) {
    for (const { code } of LANGUAGES) {
      const t = TABLES[code][key];
      assert.ok(t && t.trim() !== '', `${code}.${key} is empty`);
      assert.equal(placeholders(t), placeholders(text), `${code}.${key} placeholders`);
    }
  }
});

test('every key used by the code exists', () => {
  const dir = new URL('../../web/js/', import.meta.url);
  const used = new Set();
  for (const f of readdirSync(dir).filter((n) => n.endsWith('.js') && n !== 'i18n.js')) {
    const src = readFileSync(new URL(f, dir), 'utf8');
    for (const m of src.matchAll(/\bt\(\s*'([a-z0-9_]+)'/g)) used.add(m[1]);
  }
  const html = readFileSync(new URL('../../web/index.html', import.meta.url), 'utf8');
  for (const m of html.matchAll(/data-i18n(?:-label)?="([a-z0-9_]+)"/g)) used.add(m[1]);
  assert.ok(used.size > 20, 'found the keys used by the UI');
  for (const key of used) assert.ok(key in TABLES.en, `missing key ${key}`);
});

test('the web texts come from the Android resources (same keys)', () => {
  const xml = readFileSync(new URL('../../src/app/src/main/res/values/strings.xml', import.meta.url), 'utf8');
  const android = [...xml.matchAll(/<string name="([a-z0-9_]+)"/g)].map((m) => m[1]);
  for (const k of android) assert.ok(k in TABLES.en, `web is missing Android string ${k} (run web/tools/xml2i18n.py)`);
});

test('pickLanguage and translator', () => {
  assert.equal(pickLanguage(['pt-PT', 'en']), 'pt');
  assert.equal(pickLanguage(['fr-FR', 'es-419']), 'es');
  assert.equal(pickLanguage(['fr']), 'en');
  assert.equal(pickLanguage([]), 'en');
  const t = translator('pt');
  assert.equal(t('radius_chip', 25), 'Raio: 25 km');
  assert.equal(t('no_such_key'), 'no_such_key');
  assert.equal(translator('xx')('tab_map'), 'Map'); // unknown language falls back to English
});
