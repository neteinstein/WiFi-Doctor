# WiFi Doctor

See exactly which radio frequencies every Wi-Fi network around you occupies on **2.4, 5 and 6 GHz**,
how congested each channel is, and what to change on your own router to make it faster.

## Features

- **Spectrum dashboard**: per-band congestion gauges, and an animated spectrum chart where every access
  point is drawn over the frequencies it occupies (20 to 320 MHz, including 80+80 MHz). See every band
  at once or filter to one, and switch overlays on and off: your networks, the best channel, the
  non-overlapping channel guide (with DFS ranges) and suggested moves, previewed as dashed "ghost"
  hills. An occupancy strip of the whole band and per-channel congestion bars complete the picture.
- **My Wi-Fi**: tick the networks you control (your router, mesh or hotspot); everything else is a
  neighbour whose settings are taken as fixed. WiFi Doctor then scores your setup and suggests exactly
  what to change on your networks only: a quieter channel (planned so your own access points do not
  collide), a narrower or wider channel width, stronger security, enabling a band, or moving the router
  when the signal is weak. Your choice is stored on the device.
- **Your connection**: the band, channel and signal of the network you are on, how busy that channel is
  and a quieter alternative when one exists.
- **Networks**: searchable, filterable (band, yours) and sortable (signal, name, channel) list; a detail
  page with signal gauge, channel and frequency info, the networks that overlap it, a "this is my
  network" switch and, for your networks, the suggestions with their effect on the chart.
- **Auto-scan** while the app is visible, within Android's scan throttling limits.
- Material 3 with light and dark themes (optional dynamic colour), animations throughout,
  edge-to-edge, predictive back, adaptive navigation (bar on phones, rail on tablets).
- **Ping**: live round-trip time, jitter and packet loss to your router and to the internet (1.1.1.1),
  every second while you are connected, with a sparkline of the last half minute. A pause button stops
  it, and stays paused across restarts. Shortcuts open Speedtest (the Ookla app when installed) and
  Waveform's bufferbloat test for a full test under load. On Android 17 the router ping asks for local
  network access first.
- **Devices on your network**: who else is on your Wi-Fi. Every address of the network is checked, and
  devices are asked for their names over mDNS (Bonjour), SSDP (UPnP), NetBIOS and reverse DNS through
  the router. Each one is shown with its address, name, a guessed type (phone, TV, printer, speaker…)
  and maker, the services it announces and how fast it answers. Android hides other devices' hardware
  (MAC) addresses, so types and makers come from those names and services.
- **Signal tracker**: find an access point or a Bluetooth device by walking towards its signal. Pick an
  access point (or tap "Find this access point" on its detail page), or a Bluetooth Low Energy device in
  the Bluetooth tab, and walk around: a radar, the signal in dBm, a proximity label (right here … very
  far), a closer/further trend and a history chart with your strongest reading guide you to it. When an
  access point supports Wi-Fi RTT (802.11mc/az), the tracker also shows its distance in metres, to about
  a metre or two. Wi-Fi readings arrive every second while you are connected to that access point;
  otherwise they follow Android's scan throttling (about one every 30 s, or every 3 s with "Wi-Fi scan
  throttling" turned off in Developer options). Bluetooth readings arrive several times a second.
- Private by design: no data collection; the only traffic is that ping and the device discovery, which
  stays on your own network ([privacy policy](store-listing/privacy-policy/index.html)).

## Tech stack

Kotlin, Jetpack Compose, MVVM, Coroutines/Flow, Clean Architecture with one module per feature, Koin,
Navigation 3, DataStore, Gradle Kotlin DSL with convention plugins. `targetSdk` 37, `minSdk` 32.
See [AGENTS.md](AGENTS.md) for the architecture and conventions, and [CI_CD.md](CI_CD.md) for the
pipeline.

```
app ─┬─ feature:dashboard  ─┐
     ├─ feature:mynetworks ─┤
     ├─ feature:networks   ─┤
     ├─ feature:devices    ─┼─ core:ui ─ core:designsystem
     ├─ feature:tracker    ─┤
     ├─ feature:settings   ─┘     │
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
