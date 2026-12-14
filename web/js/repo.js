// Local cache + refresh policy (same rules as the Android app):
//  - the UI always reads the cache; a refresh replaces it only when the whole download succeeded;
//  - automatic refresh at most once an hour, manual refresh debounced by one minute;
//  - station details (hours, services) are cached for 24 hours.
import { fetchSnapshot, fetchDetail } from './dgeg.js';

export const AUTO_INTERVAL_MS = 60 * 60 * 1000;
export const MANUAL_INTERVAL_MS = 60 * 1000;
export const DETAIL_TTL_MS = 24 * 60 * 60 * 1000;

/** IndexedDB key-value store with an in-memory fallback (private mode, old browsers). */
export class KeyValueStore {
  constructor(name = 'atestar') {
    this.name = name;
    this.memory = new Map();
    this.dbPromise = null;
  }

  db() {
    if (!this.dbPromise) {
      this.dbPromise = new Promise((resolve) => {
        if (typeof indexedDB === 'undefined') return resolve(null);
        const req = indexedDB.open(this.name, 1);
        req.onupgradeneeded = () => req.result.createObjectStore('kv');
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => resolve(null);
        req.onblocked = () => resolve(null);
      });
    }
    return this.dbPromise;
  }

  async get(key) {
    const db = await this.db();
    if (!db) return this.memory.get(key);
    return new Promise((resolve) => {
      const req = db.transaction('kv').objectStore('kv').get(key);
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(this.memory.get(key));
    });
  }

  async set(key, value) {
    const db = await this.db();
    if (!db) { this.memory.set(key, value); return; }
    await new Promise((resolve) => {
      const tx = db.transaction('kv', 'readwrite');
      tx.objectStore('kv').put(value, key);
      tx.oncomplete = () => resolve();
      tx.onerror = () => { this.memory.set(key, value); resolve(); };
      tx.onabort = () => { this.memory.set(key, value); resolve(); };
    });
  }
}

export class Repository {
  constructor({ store = new KeyValueStore(), snapshotSource = () => fetchSnapshot(), detailSource = fetchDetail, clock = Date.now } = {}) {
    this.store = store;
    this.snapshotSource = snapshotSource;
    this.detailSource = detailSource;
    this.clock = clock;
    this.busy = false;
    this.listeners = new Set();
    this.state = { refreshing: false, error: null };
  }

  onChange(fn) { this.listeners.add(fn); return () => this.listeners.delete(fn); }
  emit() { for (const fn of this.listeners) fn(this.state); }

  /** @returns {Promise<{snapshot, lastRefresh, dataDate}|undefined>} the cached data, if any. */
  load() { return this.store.get('snapshot'); }

  /** Automatic refresh on open / when the tab comes back: only if the cache is at least an hour old. */
  refreshIfStale() { return this.refresh(AUTO_INTERVAL_MS); }
  /** User-triggered refresh: only debounced by a minute. */
  refreshNow() { return this.refresh(MANUAL_INTERVAL_MS); }

  /** @returns 'REFRESHED' | 'SKIPPED_FRESH' | 'SKIPPED_BUSY' | 'FAILED' */
  async refresh(minAgeMs) {
    if (this.busy) return 'SKIPPED_BUSY';
    this.busy = true;
    try {
      const cached = await this.load();
      if (cached && this.clock() - cached.lastRefresh < minAgeMs) return 'SKIPPED_FRESH';
      this.state = { refreshing: true, error: null };
      this.emit();
      try {
        const snapshot = await this.snapshotSource();
        if (snapshot.stations.length === 0 || snapshot.prices.length === 0) throw new Error('Empty data received');
        const dataDate = snapshot.prices.reduce((m, p) => Math.max(m, p.updatedAt), 0);
        await this.store.set('snapshot', { snapshot, lastRefresh: this.clock(), dataDate });
        this.state = { refreshing: false, error: null };
        return 'REFRESHED';
      } catch (e) {
        // Keep the old cache untouched; the UI shows it with its date.
        this.state = { refreshing: false, error: e?.message ?? String(e) };
        return 'FAILED';
      } finally {
        this.emit();
      }
    } finally {
      this.busy = false;
    }
  }

  /** Hours/services of one station: cached 24 h; on network failure an older copy is still returned. */
  async detail(stationId) {
    const key = `detail:${stationId}`;
    const cached = await this.store.get(key);
    if (cached && this.clock() - cached.at < DETAIL_TTL_MS) return cached.detail;
    try {
      const detail = await this.detailSource(stationId);
      await this.store.set(key, { detail, at: this.clock() });
      return detail;
    } catch {
      return cached?.detail ?? null;
    }
  }
}
