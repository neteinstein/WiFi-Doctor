# WiFi Doctor

See exactly which radio frequencies every Wi-Fi network around you occupies on **2.4, 5 and 6 GHz**,
how congested each channel is, and which channel would be quieter for your router.

## Features

- **Spectrum dashboard**: per-band congestion gauges, an animated spectrum chart where every access
  point is drawn over the frequencies it occupies (20 to 320 MHz, including 80+80 MHz), an occupancy
  strip of the whole band and per-channel congestion bars with the recommended channel highlighted.
- **Your connection**: the band, channel and signal of the network you are on, how busy that channel is
  and a quieter alternative when one exists.
- **Networks**: searchable, filterable (band) and sortable (signal, name, channel) list; a detail page
  with signal gauge, channel and frequency info, and the networks that overlap it.
- **Auto-scan** while the app is visible, within Android's scan throttling limits.
- Material 3 with light and dark themes (optional dynamic colour), animations throughout,
  edge-to-edge, predictive back, adaptive navigation (bar on phones, rail on tablets).
- Private by design: no internet permission and no data collection
  ([privacy policy](store-listing/privacy-policy/index.html)).

## Tech stack

Kotlin, Jetpack Compose, MVVM, Coroutines/Flow, Clean Architecture with one module per feature, Koin,
Navigation 3, DataStore, Gradle Kotlin DSL with convention plugins. `targetSdk` 37, `minSdk` 32.
See [AGENTS.md](AGENTS.md) for the architecture and conventions, and [CI_CD.md](CI_CD.md) for the
pipeline.

```
app ─┬─ feature:dashboard ─┐
     ├─ feature:networks  ─┼─ core:ui ─ core:designsystem
     ├─ feature:settings  ─┘     │
     └─ core:data ─ core:domain ─ core:model
```

## Building

Requirements: JDK 21 and the Android SDK (platform `android-37.2`).

```bash
./gradlew assembleDebug
```

Checks run on every pull request (in parallel: ktlint + Android Lint, compile, minified release with
R8 verification, unit + screenshot tests, coverage):

```bash
./gradlew ktlintCheck :app:lintDebug
./gradlew testDebugUnitTest :core:model:test :core:domain:test verifyRoborazziDebug :koverVerify
./gradlew assembleRelease && ./scripts/verify-obfuscation.sh
```

Releases are built, signed and published from `main` by `.github/workflows/release.yml`.
