# Atestar - interface design

Reference: PortuGAS (iOS), https://portugas.app/#como-funciona (read on 2026-12-14).
We follow its essentials; we do not copy its branding, texts or assets.

## What PortuGAS does (essentials)
- Promise: "right fuel at the right price"; compare official prices, pick the station that suits you.
- Free, no ads, no account; favourites/preferences stay on the device (privacy).
- Official DGEG prices, 3000+ stations, 30-40+ brands compared without favouring any.
- Home list "prices near you": fuel chips (Gasolina 95 / Gasóleo / GPL Auto), cards with price
  per litre, station name, locality + postcode, approximate distance and "updated N days ago".
  Stale or incomplete data (older than 7 days) is excluded; selection by price and proximity.
- "Not always worth going to the nearest": compares the final price and the distance.
- Discounts: user adds card discounts (e.g. -12 cents/litre); list re-sorted by final price.
- Map of all Portugal with price pins, search in another area, station details.
- Station detail: open now, opening hours, payment methods, services, directions (navigation).
- Dark mode, widgets (native iOS). Community price photos (v2.0, needs a server: out of scope).

## What Atestar takes
| Feature | Atestar |
|---|---|
| Fuel chips on top | Yes (gasoline 95/98, diesel, GPL, GNC/GNL), remembers last choice |
| Price cards: price, name, place, distance, age | Yes |
| Sorting | Distance / Price / Most economical (price + trip cost) |
| Discount per litre | Yes, simple (per brand, cents/litre), applied before sorting |
| Map | OpenStreetMap, price pins coloured cheap -> expensive, tap = card |
| Station detail | Hours, services, payments (fetched on demand), "Navigate" via geo: intent |
| Stale data | Show age; hide/dim prices older than 7 days (setting) |
| Privacy | No account, no analytics, location only on device |
| Dark mode | Yes (Material 3 dynamic colour) |
| Community photos, widgets, ads | No |

## Screens
Bottom navigation with 3 tabs.

1. **List** (home)
   - Top: fuel chips; a one-line summary "Updated 08:12 - source DGEG" with a refresh button.
   - Sort selector (segmented): Nearest / Cheapest / Most economical.
   - Filter row: radius (5/10/25/50 km), brand multi-select sheet.
   - Cards: price (large), station name, brand, locality, distance, data age, and for
     "most economical" the real cost line ("30 L: 52.10 EUR incl. 0.80 EUR trip").
   - Empty/error states: no location permission (ask, or choose a place by hand), offline
     (shows cache and its date), no results (suggest a larger radius).
2. **Map**
   - OSM tiles, user dot, price pins for the current fuel; clustering when zoomed out.
   - Tap pin -> bottom card with the same info + "Details" and "Navigate".
   - "Search this area" is not needed (all data is local); a recentre-on-me button is.
3. **Settings**
   - Car: consumption (L/100 km), litres per fill-up, default fuel.
   - Discounts per brand (cents/litre).
   - Language (system / en / pt / es), stale-data limit, theme.
   - About: DGEG source and licence note, OSM attribution (required), version.

Station detail is a modal bottom sheet/screen: name, brand, address, all fuels with prices
and dates, hours (weekday/Saturday/Sunday/holiday), services, payment methods, Navigate.

## Visual style
- Material 3, clean, light and dark. Price is the hero element (large, tabular figures).
- Price colour scale on pins/cards: green (cheap) -> amber -> red, relative to the visible set.
- Texts only via string resources (en/pt/es).
- Accessibility: contrast AA, 48 dp touch targets, never colour-only (also rank/delta text).

## Out of scope (phase 1)
Community photos, accounts, widgets, route-based search, notifications, iOS.
