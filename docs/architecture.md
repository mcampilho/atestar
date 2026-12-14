# Atestar - architecture plan (for approval)

## Stack
Kotlin, Jetpack Compose (Material 3), single-module Gradle (Kotlin DSL, version catalog), min SDK 26,
target = latest stable. Coroutines + Flow, Room (SQLite), OkHttp + kotlinx.serialization,
osmdroid (OpenStreetMap, no key; Compose via AndroidView) , Play Services *not* required:
use the platform `LocationManager` (fused provider avoided to stay light and Google-free).
DI: manual (a small `AppContainer`), no Hilt/Koin. Tests: JUnit5/kotlin.test, Room in-memory
(Robolectric or androidTest), MockWebServer for the API.

## Data source (verified 2026-12-14)
- `GET /api/PrecoComb/GetTiposCombustiveis` -> fuel ids. Road fuels:
  3201 Gasolina simples 95, 3205 especial 95, 3400 Gasolina 98, 3405 especial 98,
  2101 Gasóleo simples, 2105 especial, 1120 GPL Auto, 1141/1142/1143 GNC/GNL (units differ:
  EUR/kg or EUR/m3 - show unit, do not mix with litre fuels).
  Not shown: 2150 colorido, 2155 aquecimento, 2115 biodiesel B15, 3210 mistura 2 tempos.
- `GET /api/PrecoComb/PesquisarPostos?idsTiposComb=<id>&qtdPorPagina=<n>&pagina=<p>` -> rows
  `{Id, Nome, TipoPosto, Municipio, Preco "1,639 €", Marca, Combustivel, DataAtualizacao
  "2026-12-08 10:25", Distrito, Morada, Localidade, CodPostal, Latitude, Longitude, Quantidade}`.
  `Quantidade` = total rows for that fuel (e.g. 2987 for gasoline 95): page until fetched.
  One row per station+fuel; `Id` is the station id.
- `GET /api/PrecoComb/GetDadosPosto?id=<Id>` -> **opening hours** (DiasUteis, Sabado, Domingo,
  Feriado), services, payment methods, all fuels with prices. Hours exist and look reliable,
  but only per station (no bulk endpoint): fetch on demand when opening the detail and cache it.
- `ListarDadosPostos` (~1.9 MB) lists stations without coordinates/hours: not needed.
- Fallback/summary only: `api.apiaberta.pt/v1/fuel/prices` (national avg/min/max).
- Open questions to test in phase 2: max `qtdPorPagina` accepted; response time of a full
  refresh (about 9 fuels x ~3000 rows); rate limits; coordinates swapped/outliers (filter to
  Portugal bounding box incl. Madeira and Azores).
- Licence: free reuse, must name DGEG as source and show the last-update date -> shown in UI.

## Layers (package `pt.mcampilho.atestar`, to confirm)
```
data/remote   DgegApi (OkHttp), dto (@Serializable), PriceParser ("1,639 €" -> 1639 milli-EUR)
data/local    Room: StationEntity, PriceEntity, StationDetailEntity, MetaEntity; DAOs
data/prefs    SettingsStore (DataStore): fuel, car consumption, litres, discounts, language, radius
data/repo     FuelRepository (single source of truth), LocationProvider
domain        models (Station, FuelPrice, FuelType), RankingCalculator, Haversine, Filters
ui            Compose screens + ViewModels (List, Map, Detail, Settings), theme, strings
```
Dependency rule: ui -> domain <- data. `domain` is pure Kotlin (fully unit-testable, no Android).

## Local cache (SQLite via Room)
- `station(id PK, name, brand, type, district, municipality, locality, address, postcode, lat, lon)`
- `price(stationId, fuelId, priceMilli INT, updatedAt TEXT/epoch, PK(stationId, fuelId))`
- `station_detail(stationId PK, hoursJson, servicesJson, paymentsJson, fetchedAt)`
- `meta(key PK, value)`: `lastSuccessfulRefresh`, `dataDate` (latest `DataAtualizacao` seen).
- Prices stored in thousandths of EUR (integers) to avoid float errors.
- Spatial queries: bounding box on indexed `lat`/`lon` in SQL, exact Haversine in Kotlin
  (3000 stations: trivial; no R-tree needed).

## Refresh policy
- On app start/foreground: if `now - lastSuccessfulRefresh >= 1 h` (and network available),
  refresh in the background; the UI shows cached data immediately (cache first).
- Manual refresh button also respects a 1-minute debounce, not the 1 h rule.
- Refresh = for each road fuel, page through `PesquisarPostos`; upsert stations and prices in
  one transaction **only after all pages succeed** (never leave half-updated data); delete
  prices/stations absent from the new snapshot. On failure keep the old cache and show
  "offline - data from <date>".
- Data date in the UI: `lastSuccessfulRefresh` ("checked 08:12") and per-price age.
- No periodic background worker in v1 (battery, simplicity); optional later via WorkManager.

## Location
Permission `ACCESS_COARSE_LOCATION` (fine optional). Last known location + one fresh fix on
open. No background location. If denied: choose a place (municipality/search by locality from
cached data) - the app stays usable.

## "Most economical" calculation
Inputs: `price p` (EUR/L at the station, after brand discount), `distance d` (km from user,
straight line x detour factor 1.3 as road estimate; later optional routing), car consumption
`c` (L/100 km), fill-up `V` litres (L), price at reference station.
```
tripFuelL   = 2 * d * c / 100          // go and return
tripCost    = tripFuelL * p            // fuel burnt on the way, priced at this station
fillCost    = V * p
totalCost   = fillCost + tripCost
effective   = totalCost / V            // EUR per litre actually put in the car
```
Rank ascending by `effective`. Show saving vs the nearest station: `(effNearest - effThis) * V`.
Decision proposed: v1 uses this simple formula (trip fuel priced at the station's price):
transparent and monotonic. Alternatives (trip priced at the local median) can be revisited.
Edge cases: missing consumption -> default 6.5 L/100 km; GPL/GNC use their own consumption
multiplier (setting, default 1.0); stations with price older than the stale limit excluded;
`d` > radius excluded. All pure functions with unit tests (known example: p=1.70, d=10, c=7,
V=40 -> trip 1.4 L = 2.38 EUR, total 70.38 EUR, effective 1.7595 EUR/L).

## Hours (open now)
Parsed from `HorarioPosto` strings (`"08:00-20:00"`, possibly several ranges or empty); pick
weekday/Sat/Sun/holiday by date (Portuguese national holidays computed locally). Unparseable ->
"hours unknown". Never filter by "open" without data.

## i18n
Android string resources `values/` (en, base), `values-pt/` (pt-PT), `values-es/`. No literal
UI text in code. Per-app language via `LocaleManager`/AppCompat (system default or manual).
A unit test (JVM) parses the three XML files: every key in en; pt/es have no unknown keys.
One central list of supported languages (code, display name) in a single Kotlin object and
`res/xml/locales_config.xml`.

## Screens / state
Unidirectional data flow: `Repository Flow -> ViewModel (UiState StateFlow) -> Composable`.
ListViewModel combines: stations+prices (Room Flow), location, settings -> `RankingCalculator`.
MapScreen reuses the same ranked list for pins. Detail loads `station_detail` (cache then
network). Settings write to DataStore.

## Testing plan (from the start)
1. `PriceParser`, `Haversine`, `RankingCalculator`, hours parsing, holiday calc (JVM).
2. DTO parsing against `docs/postos-sample.csv` equivalent JSON fixtures.
3. Repository: refresh policy (fake clock, fake API), atomic swap, failure keeps cache.
4. Room DAO tests, i18n key test, a few Compose UI smoke tests; manual visual check by
   screenshots in `docs/images/` (emulator or device).

## Build and size
R8 + resource shrinking, only needed ABIs, no Google Play Services, no image libs beyond
osmdroid tile cache. Target APK well under 10 MB. Release signing key stays outside the repo.

## Phases
1. (this) Docs + skeleton + toolchain decision.
2. Toolchain installed, Gradle project in `src/`, domain + tests (ranking, parsing) and API client.
3. Room cache + repository + refresh policy.
4. List + settings screens, i18n.
5. Map + detail, polish, dark mode, screenshots, README update.
6. Release build and (if wanted) publication - separate approval.

## Decisions needed from the user
1. Min SDK 26 (Android 8+) acceptable? 2. Simple "most economical" formula acceptable?
3. Brand discounts in v1 (yes proposed)? 4. Physical phone or emulator for tests?
