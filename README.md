# Atestar

Light, ad-free Android app with fuel prices for Portugal: map, geolocation, and the nearest,
cheapest and most economical stations (price + the cost of getting there).

Portuguese version: [README.pt.md](README.pt.md)

| List | Map | Station detail |
|---|---|---|
| ![List](docs/images/list-pt.png) | ![Map](docs/images/map-pt.png) | ![Detail](docs/images/detail-pt.png) |

## Features
- Official prices from DGEG (Direção-Geral de Energia e Geologia), cached locally (SQLite/Room)
  and refreshed when the app opens (at most once per hour). The data date is always shown and the
  cache keeps working offline.
- Sorting by distance, price or **most economical**: price plus the fuel burnt going and coming back,
  using your car's consumption and litres per fill-up.
- Filters: fuel (gasoline 95/98, diesel, LPG, CNG/LNG), brand, radius; per-brand discounts.
- Map based on OpenStreetMap (no Google API key): colour-coded price bubbles, tap for a card.
- Station detail: opening hours with "open now" (holidays included), services, payment methods,
  navigation through your maps app.
- No ads, no account, no analytics, no own server. Location is used only on the device.
- Languages: English, Portuguese (Portugal), Spanish. Android 8.0+ (API 26).

## Data and credits
- Prices and stations: DGEG public API (`precoscombustiveis.dgeg.gov.pt`). DGEG allows free reuse
  provided DGEG is named as the source and the date of the last update is shown (the app does both).
  This project is not affiliated with DGEG. Prices come from station operators: always confirm at the pump.
- Map: © OpenStreetMap contributors, rendered with [osmdroid](https://github.com/osmdroid/osmdroid)
  (Apache-2.0). Tiles come from the public OpenStreetMap servers, which are meant for light use.
- Interface ideas: inspired by the iOS app PortuGAS; no assets or texts were copied.
- `docs/postos-sample.csv` is a sample export of the DGEG data, used for analysis.

## Web version
Online: <https://mcampilho.github.io/atestar/> (works on desktop in landscape and on phones in portrait; installable as an app).

`web/` is the same app as plain HTML/CSS/JavaScript (no build step, no server of its own): it calls the
DGEG API straight from the browser (the API allows it), keeps its cache and settings in the browser and
works offline with the saved data. The layout adapts: on a computer or tablet in landscape the list and the
map sit side by side (settings in a side drawer); on a phone in portrait there are three tabs (Stations,
Map, Settings). English, Portuguese and Spanish, texts generated from the Android `strings.xml`
(`python3 web/tools/xml2i18n.py`). It can be installed as an app (PWA) when served over https.

Try it locally (location works on `localhost`; elsewhere it needs https):
```
python3 -m http.server 8080 --directory web
```
then open <http://localhost:8080>. Tests (Node 22+, no dependencies): `node --test "tests/web/*.test.mjs"`.
Map: [Leaflet](https://leafletjs.com) (BSD-2-Clause, vendored in `web/vendor/leaflet`) with OpenStreetMap tiles.

## Documentation
- [docs/design.md](docs/design.md) - interface design
- [docs/architecture.md](docs/architecture.md) - layers, cache, "most economical" formula

## Build and test (Windows)
Needs JDK 21 and the Android SDK (`JAVA_HOME`, `ANDROID_HOME`; `src/local.properties` with `sdk.dir`).
```
cd src
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```
Unit tests live in `tests/` (wired into the Gradle test source set). The Room DAO itself has no
on-device test yet. A release build (R8) is about 1.7 MB unsigned; signing keys are not part of the repository.

## Layout
- `src/` - Gradle project (Kotlin, Jetpack Compose)
- `web/` - web version (HTML/CSS/JavaScript)
- `tests/` - unit tests (`unit`, `android`, `web`)
- `docs/` - design, architecture, images, data sample
- `builds/` - build outputs (git-ignored)

## License
MIT, see [LICENSE](LICENSE).
