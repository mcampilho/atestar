// DGEG public API client. The API answers with `Access-Control-Allow-Origin: *` for plain GET requests,
// so the browser can call it directly (no own server). Requests carry no custom headers on purpose:
// that keeps them "simple" CORS requests, with no preflight.
import { FUELS, isInPortugal, parsePriceMilli, parseDgegDate } from './domain.js';

export const BASE_URL = 'https://precoscombustiveis.dgeg.gov.pt/api/PrecoComb';
export const PAGE_SIZE = 5000;

export const searchUrl = (fuelId, page, baseUrl = BASE_URL) =>
  `${baseUrl}/PesquisarPostos?idsTiposComb=${fuelId}&idMarca=&idTipoPosto=&idDistrito=&idsMunicipios=&qtdPorPagina=${PAGE_SIZE}&pagina=${page}`;

async function getJson(url, fetchFn) {
  const res = await fetchFn(url, { cache: 'no-store' });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

/** All rows of one fuel, paging until `Quantidade` rows were read or a page is empty. */
export async function fetchRows(fuelId, { fetchFn = fetch, baseUrl = BASE_URL } = {}) {
  const rows = [];
  for (let page = 1; ; page++) {
    const body = await getJson(searchUrl(fuelId, page, baseUrl), fetchFn);
    if (!body.status) throw new Error(`DGEG error: ${body.mensagem}`);
    const result = body.resultado ?? [];
    if (result.length === 0) break;
    rows.push(...result);
    if (rows.length >= result[0].Quantidade) break;
  }
  return rows;
}

/** Turns the raw rows of every fuel into {stations, prices}. Bad rows (position, price, date) are skipped. */
export function toSnapshot(rowsByFuel) {
  const stations = new Map();
  const prices = [];
  for (const [fuelId, rows] of rowsByFuel) {
    for (const r of rows) {
      const lat = r.Latitude, lon = r.Longitude;
      if (typeof lat !== 'number' || typeof lon !== 'number' || !isInPortugal(lat, lon)) continue;
      const priceMilli = parsePriceMilli(r.Preco);
      const updatedAt = parseDgegDate(r.DataAtualizacao);
      if (priceMilli === null || updatedAt === null) continue;
      if (!stations.has(r.Id)) {
        const t = (v) => String(v ?? '').trim();
        stations.set(r.Id, {
          id: r.Id, name: t(r.Nome), brand: t(r.Marca), type: t(r.TipoPosto), district: t(r.Distrito),
          municipality: t(r.Municipio), locality: t(r.Localidade), address: t(r.Morada), postcode: t(r.CodPostal),
          lat, lon,
        });
      }
      prices.push({ stationId: r.Id, fuelId, priceMilli, updatedAt });
    }
  }
  return { stations: [...stations.values()], prices };
}

/** Downloads every fuel in parallel; throws if any fails, so a half snapshot is never stored. */
export async function fetchSnapshot(options = {}) {
  const all = await Promise.all(FUELS.map(async (f) => [f.id, await fetchRows(f.id, options)]));
  return toSnapshot(all);
}

/** Opening hours, services and payment methods of one station. */
export async function fetchDetail(stationId, { fetchFn = fetch, baseUrl = BASE_URL } = {}) {
  const body = await getJson(`${baseUrl}/GetDadosPosto?id=${stationId}`, fetchFn);
  if (!body.status || !body.resultado) throw new Error(`DGEG error: ${body.mensagem}`);
  const r = body.resultado;
  const names = (list) => (list ?? []).map((x) => String(x.Descritivo ?? '').trim()).filter(Boolean);
  return {
    weekdays: r.HorarioPosto?.DiasUteis ?? null,
    saturday: r.HorarioPosto?.Sabado ?? null,
    sunday: r.HorarioPosto?.Domingo ?? null,
    holidays: r.HorarioPosto?.Feriado ?? null,
    services: names(r.Servicos),
    payments: names(r.MeiosPagamento),
  };
}
