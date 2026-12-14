# Atestar

Light, ad-free Android app with live fuel prices for Portugal: map, geolocation, and the
nearest, cheapest and most economical stations (price + cost of getting there).

> Status: planning (phase 1). No app code yet. See [docs/design.md](docs/design.md) and
> [docs/architecture.md](docs/architecture.md).

Portuguese version: [README.pt.md](README.pt.md)

## Goals
- Android only, Kotlin + Jetpack Compose, no ads, no account, no own server.
- Official prices from DGEG (Direcao-Geral de Energia e Geologia), cached locally (SQLite/Room),
  refreshed when the app opens (at most once per hour); the data date is always shown.
- Map based on OpenStreetMap (no Google API key).
- Sorting by distance, price or "most economical" (price + travel cost, using the car's
  consumption and the litres per fill-up).
- Filters: fuel, brand, radius. Languages: en, pt, es.

## Data source
DGEG public API (`precoscombustiveis.dgeg.gov.pt`), with `docs/postos-sample.csv` as a sample
export. DGEG requires naming DGEG as the source and showing the last update date.

## Layout
- `src/` - app code (Gradle project, to be created)
- `tests/` - tests
- `docs/` - design, architecture, images, data sample
- `builds/` - build outputs (git-ignored)

## License
MIT (to be added with the first publication).

## Build and test (Windows)
Needs JDK 21 and the Android SDK (`JAVA_HOME`, `ANDROID_HOME`; `src/local.properties` has `sdk.dir`).
```
cd src
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```
Unit tests live in `tests/` (wired into the Gradle test source set). Status: domain (models, Haversine, ranking), DGEG client, en/pt/es strings,
Room cache and repository (refresh at most once per hour, atomic swap) are done; the Room DAO
itself still needs an on-device test. The Stations list and Settings screens (fuel, sort, radius, brands, car, discounts, place; en/pt/es)
are working on the emulator (screenshots in `docs/images/`). The OpenStreetMap tab (colour-coded price bubbles, tap for a card) and the station detail sheet
(opening hours with "open now", services, payments, navigation intent) are working too.
Also done: launcher icon, in-app link to the per-app language setting (Android 13+), and a tested R8
release build (about 1.7 MB unsigned). The app is called **Atestar** (the repository folder is still `bomba`).




