import test from 'node:test';
import assert from 'node:assert/strict';
import {
  haversineKm, isInPortugal, effectiveCost, rank, placeCentre, priceText, moneyText, distanceText, ageOf, format,
  parsePositiveDecimal, parsePriceMilli, parseDgegDate, nowLisbon, parseHours, easter, holidays, isOpen, dayKind,
  FUELS,
} from '../../web/js/domain.js';

const near = (a, b, eps = 1e-6) => assert.ok(Math.abs(a - b) <= eps, `${a} != ${b}`);

test('haversine: Lisbon to Porto is about 274 km, same point is 0', () => {
  near(haversineKm(38.7223, -9.1393, 41.1579, -8.6291), 274, 2);
  assert.equal(haversineKm(38.7, -9.1, 38.7, -9.1), 0);
});

test('isInPortugal accepts the islands and rejects Spain-inland and zero', () => {
  assert.ok(isInPortugal(38.7, -9.1));
  assert.ok(isInPortugal(32.65, -16.9)); // Madeira
  assert.ok(isInPortugal(37.74, -25.67)); // Azores
  assert.ok(!isInPortugal(40.4, -3.7)); // Madrid
  assert.ok(!isInPortugal(0, 0));
});

test('effectiveCost counts the round trip burnt fuel', () => {
  const r = effectiveCost(1.7, 10, { consumptionLPer100Km: 6.5, fillLitres: 40 });
  near(r.tripCost, 1.3 * 1.7);
  near(r.totalCost, 41.3 * 1.7);
  near(r.effectivePerLitre, 1.7 * 41.3 / 40);
});

const st = (id, brand, lat, lon, municipality = 'Lisboa') =>
  ({ id, name: `S${id}`, brand, type: '', district: '', municipality, locality: '', address: '', postcode: '', lat, lon });
const NOW = Date.UTC(2026, 11, 14, 12, 0);
const pr = (stationId, priceMilli, ageDays = 0, fuelId = 3201) =>
  ({ stationId, fuelId, priceMilli, updatedAt: NOW - ageDays * 86_400_000 });
const origin = { lat: 38.7223, lon: -9.1393 };
const base = { fuelId: 3201, origin, sort: 'ECONOMICAL', car: { consumptionLPer100Km: 6.5, fillLitres: 40 }, radiusKm: 25, brands: [], discountMilliByBrand: {}, maxAgeDays: 7, now: NOW };
// ~1 km away (dear), ~12 km away (cheap), ~30 km away (outside radius)
const snap = {
  stations: [st(1, 'GALP', 38.7313, -9.1393), st(2, 'PRIO', 38.83, -9.1393), st(3, 'REPSOL', 39.0, -9.1393)],
  prices: [pr(1, 1899), pr(2, 1699), pr(3, 1500), pr(1, 1500, 0, 2101)],
};

test('rank: radius and fuel filter, sort modes', () => {
  const nearest = rank(snap, { ...base, sort: 'NEAREST' });
  assert.deepEqual(nearest.map((r) => r.station.id), [1, 2]);
  const cheapest = rank(snap, { ...base, sort: 'CHEAPEST' });
  assert.deepEqual(cheapest.map((r) => r.station.id), [2, 1]);
  const eco = rank(snap, base);
  assert.deepEqual(eco.map((r) => r.station.id), [2, 1]); // 12 km trip still pays off vs 20 cents dearer
});

test('rank: a tiny price gap does not justify a long trip', () => {
  const s = { stations: [st(1, 'A', 38.7313, -9.1393), st(2, 'B', 38.83, -9.1393)], prices: [pr(1, 1700), pr(2, 1695)] };
  assert.deepEqual(rank(s, base).map((r) => r.station.id), [1, 2]);
  assert.deepEqual(rank(s, { ...base, sort: 'CHEAPEST' }).map((r) => r.station.id), [2, 1]);
});

test('rank: saving versus the nearest', () => {
  const r = rank(snap, base);
  const nearest = r.find((x) => x.station.id === 1);
  const far = r.find((x) => x.station.id === 2);
  assert.equal(nearest.savingVsNearest, 0);
  near(far.savingVsNearest, (nearest.effectivePerLitre - far.effectivePerLitre) * 40);
  assert.ok(far.savingVsNearest > 4);
});

test('rank: brand filter, discount and stale prices', () => {
  assert.deepEqual(rank(snap, { ...base, brands: ['prio'] }).map((r) => r.station.id), [2]);
  const d = rank(snap, { ...base, sort: 'CHEAPEST', discountMilliByBrand: { GALP: 300 } });
  assert.equal(d[0].station.id, 1);
  assert.equal(d[0].priceMilli, 1599);
  const stale = { ...snap, prices: [pr(1, 1899, 8), pr(2, 1699, 1)] };
  assert.deepEqual(rank(stale, base).map((r) => r.station.id), [2]);
});

test('placeCentre averages the stations of a municipality', () => {
  const s = { stations: [st(1, 'A', 38, -9, 'X'), st(2, 'A', 40, -7, 'X'), st(3, 'A', 10, 10, 'Y')], prices: [] };
  assert.deepEqual(placeCentre(s, 'X'), { lat: 39, lon: -8 });
  assert.equal(placeCentre(s, 'Z'), null);
});

test('number formatting per language', () => {
  assert.equal(priceText(1639, 'pt'), '1,639');
  assert.equal(priceText(1639, 'es'), '1,639');
  assert.equal(priceText(1639, 'en'), '1.639');
  assert.equal(moneyText(70.384, 'pt'), '70,38');
  assert.equal(distanceText(3.14, 'pt'), '3,1');
  assert.equal(distanceText(12.6, 'en'), '13');
  assert.equal(format('%1$s km · %2$d', '3,1', 5), '3,1 km · 5');
});

test('parsers', () => {
  assert.equal(parsePriceMilli('1,639 €'), 1639);
  assert.equal(parsePriceMilli('1,639 €/litro'), 1639);
  assert.equal(parsePriceMilli('2.100'), 2100);
  assert.equal(parsePriceMilli('0,000 €'), null);
  assert.equal(parsePriceMilli('n/d'), null);
  assert.equal(parsePriceMilli(null), null);
  assert.equal(parseDgegDate('2026-12-08 10:25'), Date.UTC(2026, 11, 8, 10, 25));
  assert.equal(parseDgegDate('lixo'), null);
  assert.equal(parsePositiveDecimal('6,5'), 6.5);
  assert.equal(parsePositiveDecimal(' 6.5 '), 6.5);
  assert.equal(parsePositiveDecimal('-1'), null);
  assert.equal(parsePositiveDecimal('abc'), null);
});

test('nowLisbon follows Lisbon summer and winter time', () => {
  assert.equal(nowLisbon(Date.UTC(2026, 6, 1, 12, 0)), Date.UTC(2026, 6, 1, 13, 0)); // WEST = UTC+1
  assert.equal(nowLisbon(Date.UTC(2026, 11, 14, 12, 0)), Date.UTC(2026, 11, 14, 12, 0)); // WET = UTC
  assert.equal(nowLisbon(Date.UTC(2026, 6, 1, 23, 30)), Date.UTC(2026, 6, 2, 0, 30)); // crosses midnight
});

test('ageOf picks minutes, hours or days', () => {
  assert.deepEqual(ageOf(NOW - 5 * 60_000, NOW), { unit: 'minutes', value: 5 });
  assert.deepEqual(ageOf(NOW - 3 * 3_600_000, NOW), { unit: 'hours', value: 3 });
  assert.deepEqual(ageOf(NOW - 2 * 86_400_000, NOW), { unit: 'days', value: 2 });
  assert.deepEqual(ageOf(NOW + 60_000, NOW), { unit: 'minutes', value: 0 }); // clock skew never negative
});

test('parseHours understands the DGEG formats', () => {
  assert.deepEqual(parseHours('07:00-23:00'), { kind: 'ranges', ranges: [[420, 1380]] });
  assert.deepEqual(parseHours('Aberto 24 horas'), { kind: 'open24' });
  assert.deepEqual(parseHours('00:00-00:00'), { kind: 'open24' });
  assert.deepEqual(parseHours('Fechado'), { kind: 'closed' });
  for (const x of ['', null, undefined, 'Desconhecido', 'bla']) assert.deepEqual(parseHours(x), { kind: 'unknown' });
  assert.deepEqual(parseHours('06:00-01:00'), { kind: 'ranges', ranges: [[360, 1500]] }); // crosses midnight
  assert.deepEqual(parseHours('07:00-12:00 / 14:00-20:00'), { kind: 'ranges', ranges: [[420, 720], [840, 1200]] });
});

test('Portuguese holidays: Easter 2026 is 5 April', () => {
  assert.equal(easter(2026), Date.UTC(2026, 3, 5));
  assert.equal(easter(2024), Date.UTC(2024, 2, 31));
  const h = holidays(2026);
  for (const d of ['2026-01-01', '2026-04-03', '2026-04-05', '2026-04-25', '2026-06-04', '2026-06-10', '2026-12-25']) {
    assert.ok(h.has(d), d);
  }
  assert.equal(h.size, 13);
});

test('dayKind and isOpen', () => {
  assert.equal(dayKind(Date.UTC(2026, 11, 14)), 'weekdays'); // Monday
  assert.equal(dayKind(Date.UTC(2026, 11, 12)), 'saturday');
  assert.equal(dayKind(Date.UTC(2026, 11, 13)), 'sunday');
  assert.equal(dayKind(Date.UTC(2026, 11, 25)), 'holidays');
  const d = { weekdays: '07:00-23:00', saturday: '08:00-20:00', sunday: 'Fechado', holidays: '', services: [], payments: [] };
  assert.equal(isOpen(d, Date.UTC(2026, 11, 14, 12, 0)), true);
  assert.equal(isOpen(d, Date.UTC(2026, 11, 14, 23, 0)), false);
  assert.equal(isOpen(d, Date.UTC(2026, 11, 14, 6, 59)), false);
  assert.equal(isOpen(d, Date.UTC(2026, 11, 13, 12, 0)), false); // Sunday closed
  assert.equal(isOpen(d, Date.UTC(2026, 11, 25, 12, 0)), null); // holiday unknown
  assert.equal(isOpen({ weekdays: 'Aberto 24 horas' }, Date.UTC(2026, 11, 14, 3, 0)), true);
});

test('isOpen: a range that crosses midnight is still open after midnight', () => {
  const d = { weekdays: '06:00-01:00', saturday: 'Fechado', sunday: 'Fechado', holidays: 'Fechado' };
  assert.equal(isOpen(d, Date.UTC(2026, 11, 15, 0, 30)), true); // Tuesday 00:30, opened Monday
  assert.equal(isOpen(d, Date.UTC(2026, 11, 15, 1, 30)), false);
  assert.equal(isOpen(d, Date.UTC(2026, 11, 12, 0, 30)), true); // Saturday 00:30, opened Friday
});

test('fuel list matches the DGEG ids used by the Android app', () => {
  assert.deepEqual(FUELS.map((f) => f.id), [3201, 3205, 3400, 3405, 2101, 2105, 1120, 1143, 1142]);
});
