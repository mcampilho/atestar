import test from 'node:test';
import assert from 'node:assert/strict';
import { fetchRows, fetchDetail, toSnapshot, searchUrl, fetchSnapshot } from '../../web/js/dgeg.js';
import { Repository, KeyValueStore, AUTO_INTERVAL_MS, MANUAL_INTERVAL_MS, DETAIL_TTL_MS } from '../../web/js/repo.js';
import { sanitize, loadSettings, saveSettings } from '../../web/js/settings.js';
import { DEFAULT_SETTINGS } from '../../web/js/domain.js';

const row = (Id, extra = {}) => ({
  Id, Nome: ` Posto ${Id} `, TipoPosto: 'Outro', Municipio: 'Lisboa', Preco: '1,639 €', Marca: 'GALP',
  Combustivel: 'Gasolina simples 95', DataAtualizacao: '2026-12-08 10:25', Distrito: 'Lisboa', Morada: 'Rua X',
  Localidade: 'Lisboa', CodPostal: '1000-001', Latitude: 38.7, Longitude: -9.1, Quantidade: 3, ...extra,
});
const ok = (body) => ({ ok: true, status: 200, json: async () => body });

test('searchUrl has no custom headers needs and asks for the page size', () => {
  const u = searchUrl(3201, 2);
  assert.match(u, /idsTiposComb=3201/);
  assert.match(u, /qtdPorPagina=5000&pagina=2$/);
});

test('fetchRows pages until Quantidade rows were read', async () => {
  const pages = { 1: [row(1), row(2)], 2: [row(3)] };
  const calls = [];
  const fetchFn = async (url) => { calls.push(url); return ok({ status: true, resultado: pages[/pagina=(\d+)/.exec(url)[1]] ?? [] }); };
  const rows = await fetchRows(3201, { fetchFn });
  assert.equal(rows.length, 3);
  assert.equal(calls.length, 2);
});

test('fetchRows stops on an empty page and fails on HTTP or API errors', async () => {
  assert.deepEqual(await fetchRows(1, { fetchFn: async () => ok({ status: true, resultado: [] }) }), []);
  await assert.rejects(fetchRows(1, { fetchFn: async () => ({ ok: false, status: 503 }) }), /HTTP 503/);
  await assert.rejects(fetchRows(1, { fetchFn: async () => ok({ status: false, mensagem: 'boom' }) }), /boom/);
});

test('toSnapshot trims, de-duplicates stations and skips bad rows', () => {
  const rows = [
    row(1), row(2, { Latitude: 0, Longitude: 0 }), row(3, { Preco: 'n/d' }), row(4, { DataAtualizacao: '??' }),
    row(5, { Latitude: null }), row(6, { Marca: '  PRIO ' }),
  ];
  const snap = toSnapshot(new Map([[3201, rows], [2101, [row(1, { Preco: '1,500 €' })]]]));
  assert.deepEqual(snap.stations.map((s) => s.id), [1, 6]);
  assert.equal(snap.stations[0].name, 'Posto 1');
  assert.equal(snap.stations[1].brand, 'PRIO');
  assert.deepEqual(snap.prices.map((p) => [p.stationId, p.fuelId, p.priceMilli]), [[1, 3201, 1639], [6, 3201, 1639], [1, 2101, 1500]]);
});

test('fetchSnapshot asks every fuel and fails as a whole when one fails', async () => {
  const seen = new Set();
  const fetchFn = async (url) => { seen.add(/idsTiposComb=(\d+)/.exec(url)[1]); return ok({ status: true, resultado: [row(1, { Quantidade: 1 })] }); };
  const snap = await fetchSnapshot({ fetchFn });
  assert.equal(seen.size, 9);
  assert.equal(snap.prices.length, 9);
  await assert.rejects(fetchSnapshot({ fetchFn: async (u) => (u.includes('1142') ? { ok: false, status: 500 } : ok({ status: true, resultado: [] })) }));
});

test('fetchDetail maps hours, services and payments', async () => {
  const body = { status: true, resultado: {
    HorarioPosto: { DiasUteis: '07:00-23:00', Sabado: '08:00-20:00', Domingo: 'Fechado', Feriado: '' },
    Servicos: [{ Descritivo: ' Lavagem ' }, { Descritivo: '' }, { Descritivo: 'WC' }],
    MeiosPagamento: [{ Descritivo: 'Multibanco' }],
  } };
  const d = await fetchDetail(7, { fetchFn: async () => ok(body) });
  assert.deepEqual(d, { weekdays: '07:00-23:00', saturday: '08:00-20:00', sunday: 'Fechado', holidays: '', services: ['Lavagem', 'WC'], payments: ['Multibanco'] });
  await assert.rejects(fetchDetail(7, { fetchFn: async () => ok({ status: false, mensagem: 'x' }) }));
});

const snapshotOf = (n) => ({ stations: [{ id: n }], prices: [{ stationId: n, fuelId: 3201, priceMilli: 1600, updatedAt: 1000 * n }] });
function repoWith(source, clockRef) {
  return new Repository({ store: new KeyValueStore('t'), snapshotSource: source, clock: () => clockRef.t });
}

test('repository: first refresh stores, a fresh cache is not refreshed again, manual is debounced by a minute', async () => {
  const clock = { t: 1_000_000 };
  let n = 0;
  const repo = repoWith(async () => snapshotOf(++n), clock);
  assert.equal(await repo.refreshIfStale(), 'REFRESHED');
  assert.equal((await repo.load()).snapshot.stations[0].id, 1);
  assert.equal((await repo.load()).dataDate, 1000);
  clock.t += AUTO_INTERVAL_MS - 1;
  assert.equal(await repo.refreshIfStale(), 'SKIPPED_FRESH');
  assert.equal(await repo.refreshNow(), 'REFRESHED'); // manual: more than a minute passed
  clock.t += MANUAL_INTERVAL_MS - 1;
  assert.equal(await repo.refreshNow(), 'SKIPPED_FRESH');
  clock.t += 2;
  assert.equal(await repo.refreshIfStale(), 'SKIPPED_FRESH'); // auto still needs an hour
  clock.t += AUTO_INTERVAL_MS;
  assert.equal(await repo.refreshIfStale(), 'REFRESHED');
});

test('repository: a failed or empty download keeps the old cache', async () => {
  const clock = { t: 1 };
  let mode = 'ok';
  const repo = repoWith(async () => (mode === 'ok' ? snapshotOf(1) : mode === 'empty' ? { stations: [], prices: [] } : Promise.reject(new Error('offline'))), clock);
  await repo.refreshNow();
  clock.t += AUTO_INTERVAL_MS + 1;
  mode = 'fail';
  assert.equal(await repo.refreshNow(), 'FAILED');
  assert.equal(repo.state.error, 'offline');
  mode = 'empty';
  clock.t += MANUAL_INTERVAL_MS + 1;
  assert.equal(await repo.refreshNow(), 'FAILED');
  assert.equal((await repo.load()).snapshot.stations[0].id, 1);
});

test('repository: concurrent refreshes are skipped while busy', async () => {
  const clock = { t: 1 };
  let release;
  const repo = repoWith(() => new Promise((r) => { release = () => r(snapshotOf(1)); }), clock);
  const first = repo.refreshNow();
  await new Promise((r) => setTimeout(r, 5));
  assert.equal(await repo.refreshNow(), 'SKIPPED_BUSY');
  release();
  assert.equal(await first, 'REFRESHED');
});

test('repository: details are cached for 24 h and an old copy is the fallback when offline', async () => {
  const clock = { t: 1000 };
  let calls = 0, fail = false;
  const repo = new Repository({
    store: new KeyValueStore('t2'), clock: () => clock.t,
    detailSource: async () => { calls++; if (fail) throw new Error('x'); return { weekdays: `v${calls}` }; },
  });
  assert.equal((await repo.detail(9)).weekdays, 'v1');
  assert.equal((await repo.detail(9)).weekdays, 'v1');
  assert.equal(calls, 1);
  clock.t += DETAIL_TTL_MS + 1;
  fail = true;
  assert.equal((await repo.detail(9)).weekdays, 'v1'); // stale copy beats nothing
  assert.equal(await repo.detail(10), null);
  fail = false;
  assert.equal((await repo.detail(9)).weekdays, 'v4'); // refetched once back online
});

test('settings: sanitize keeps good values and repairs bad ones', () => {
  assert.deepEqual(sanitize(null), { ...DEFAULT_SETTINGS, discountMilliByBrand: {}, brands: [] });
  const s = sanitize({ fuelId: 2101, sort: 'NEAREST', radiusKm: 50, brands: ['GALP', '', 3], consumptionLPer100Km: 5.2, fillLitres: 30,
    maxAgeDays: 3.4, discountMilliByBrand: { galp: 50, bad: -1, x: 'y' }, manualPlace: 'Porto', lang: 'pt' });
  assert.equal(s.fuelId, 2101);
  assert.equal(s.sort, 'NEAREST');
  assert.equal(s.radiusKm, 50);
  assert.deepEqual(s.brands, ['GALP']);
  assert.equal(s.maxAgeDays, 3);
  assert.deepEqual(s.discountMilliByBrand, { GALP: 50 });
  assert.equal(s.manualPlace, 'Porto');
  const bad = sanitize({ fuelId: 1, sort: 'X', radiusKm: 7, consumptionLPer100Km: -2, fillLitres: 'a', maxAgeDays: 0 });
  assert.equal(bad.fuelId, DEFAULT_SETTINGS.fuelId);
  assert.equal(bad.radiusKm, 25);
  assert.equal(bad.consumptionLPer100Km, 6.5);
  assert.equal(bad.maxAgeDays, 7);
});

test('settings: save and load round trip, broken JSON gives defaults', () => {
  const mem = new Map();
  const storage = { getItem: (k) => mem.get(k) ?? null, setItem: (k, v) => mem.set(k, v) };
  assert.equal(loadSettings(storage).radiusKm, 25);
  saveSettings({ ...sanitize(null), radiusKm: 10 }, storage);
  assert.equal(loadSettings(storage).radiusKm, 10);
  mem.set('atestar.settings.v1', '{not json');
  assert.equal(loadSettings(storage).radiusKm, 25);
});
