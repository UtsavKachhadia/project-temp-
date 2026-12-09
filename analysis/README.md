# Metro Survey Analysis (Dec 2026)

Correlation of 5 field survey trips against reference station coordinates in `imports/metro-survey-recorder/collector/app/src/main/assets/stations/ahmedabad_metro_stations.json`, plus inter-station hop durations and speeds.

## Files

- [`hop-analysis-map.html`](./hop-analysis-map.html) — Self-contained interactive HTML map with trip filters, DB offset vectors (`>50 m` geofence misses), and hover tooltips for hop durations, distances, and speeds.
- [`correlated_trips.json`](./correlated_trips.json) — Extracted station correlations, DB offsets, inter-trip GPS spreads, and hop timings.

## Trips Analyzed

1. **GNLU → APMC** (`gnlu to apmc`): `50m 35s` (`3035.0 s`), 22 station-to-station hops
2. **APMC → Old High Court** (`apmc-old highcourt`): `14m 41s` (`880.7 s`), 6 hops
3. **Old High Court → Thaltej Gam** (`old highcourt to thaltej gam`): `15m 01s` (`901.2 s`), 6 hops from SP Stadium (`126.2 s` from `session_started` at Old High Court)
4. **Thaltej Gam → Old High Court** (`thaltej gam - old highcourt`): `14m 50s` (`890.3 s`), 6 hops from Thaltej (`157.1 s` from `session_started` at Thaltej Gam)
5. **Old High Court → GNLU** (`old highcourt to gnlu`): `46m 02s` (`2762.4 s`), 15 valid hops (AEC stop not triggered, spanning `Sabarmati Railway Station → Sabarmati` in `318.0 s`; excludes final post-trip `GNLU → PDPU` movement)

## Key Findings

- **Phase-1 stations** match the reference DB with a **11.6 m median offset** (max `65.7 m` at Gandhigram).
- **Phase-2 stations (Motera Stadium → Koba Gam)** show a systematic **243–508 m offset** (median `267.5 m`) from DB coordinates, even though outbound and return GPS passes agree within **4.1–33.8 m**.
- **Hop durations (55 valid hops):** min `73.0 s`, median `128.0 s`, mean `137.0 s`, max `318.0 s`; median speed `28.7 km/h`.
