<div align="center">

<img src="docs/icon.svg" width="128" height="128" alt="WiFi Doctor icon">

# WiFi Doctor

**See who shares your Wi-Fi channels, what is connected to your network, and where your router is.**

[![Get it on Google Play](https://img.shields.io/badge/Google%20Play-Get%20it-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=org.neteinstein.wifidoctor)
[![PR Checks](https://github.com/neteinstein/WiFi-Doctor/actions/workflows/pr.yml/badge.svg)](https://github.com/neteinstein/WiFi-Doctor/actions/workflows/pr.yml)
![Android 12L+](https://img.shields.io/badge/Android-12L%2B-3DDC84?logo=android&logoColor=white)
![Kotlin 2.5](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack-Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Wi-Fi 2.4 · 5 · 6 GHz](https://img.shields.io/badge/Wi--Fi-2.4%20%C2%B7%205%20%C2%B7%206%20GHz-006A60)
![No data collected](https://img.shields.io/badge/no%20data-collected-14B8A6)

<a href="https://github.com/neteinstein/WiFi-Doctor/raw/main/docs/video/wifi-doctor.mp4">
  <img src="docs/video/wifi-doctor.webp" width="860" alt="WiFi Doctor in 21 seconds: in the spectrum chart, Home, Vodafone-7F21 and MEO-WiFi pile up on channel 6; the dashboard with 13 networks nearby; tapping Move Home to channel 1 opens My Wi-Fi, and the chart previews the move as a dashed ghost hill on channel 1; the devices on your network appear one by one; the signal tracker following the router and a pair of earbuds; no account, no ads, nothing collected">
</a>

<sub>▶ <a href="https://github.com/neteinstein/WiFi-Doctor/raw/main/docs/video/wifi-doctor.mp4">Watch with sound</a> · 21 seconds · made with <a href="https://github.com/latent-spaces/brag">/brag</a></sub>

</div>

---

Wi-Fi analyser for Android. It shows which radio frequencies every network around you occupies
on **2.4, 5 and 6 GHz**, how busy each channel is, and what to change on **your own** router to make
it faster. It **measures your signal and its noise margin** as you move, **maps coverage on your floor
plan**, looks for **non-Wi-Fi interference**, shows what each **access point announces** in its beacons,
lists the **devices connected to your network**, and helps you **walk to an access point or a Bluetooth
device** by following its signal. The look is Material 3: soft aurora
backgrounds, frosted cards, animated gauges and charts, and a light and a dark theme.

**Get it on [Google Play](https://play.google.com/store/apps/details?id=org.neteinstein.wifidoctor)**, or build it from source (below).

<p align="center">
  <img src="docs/images/dashboard_tablet_light.webp" width="860" alt="WiFi Doctor on a tablet: networks nearby, the connected network, the live ping to the router and the internet, and the 5 GHz spectrum with each access point drawn over the channels it occupies">
</p>

<p>
  <img src="docs/images/dashboard_light.webp" width="250" alt="Dashboard (light): networks nearby, the connected network, ping, My Wi-Fi score and the tools">
  <img src="docs/images/dashboard_dark.webp" width="250" alt="Dashboard (dark)">
  <img src="docs/images/settings_dark.webp" width="250" alt="Settings (dark): theme, dynamic colour and automatic scanning">
</p>

**Measure, map and inspect**

<p>
  <img src="docs/images/signal_meter_light.webp" width="250" alt="Signal meter: -66 dBm with an estimated SNR of 22 dB, rated for calls and video, browsing and messages, and the live history">
  <img src="docs/images/survey_heatmap_light.webp" width="250" alt="Site survey: signal readings tapped on a floor plan, a coverage heatmap and the router position">
  <img src="docs/images/interference_result_dark.webp" width="250" alt="Interference check (dark): interference is likely, and the clues behind it: a busy channel few networks explain, a slow link, sudden drops">
</p>
<p>
  <img src="docs/images/network_detail_connected_light.webp" width="250" alt="Network detail of the connected access point: its signal, and what it is good enough for where you are">
  <img src="docs/images/scan_log_light.webp" width="250" alt="Scan log: networks that appeared, disappeared, got stronger or weaker between scans">
  <img src="docs/images/survey_simulation_dark.webp" width="250" alt="Site survey (dark): the router simulated in another spot, with the coverage it would give">
</p>

**Find what is around you**

<p>
  <img src="docs/images/devices_light.webp" width="250" alt="Devices on your network: router, this phone, a TV, a printer, a laptop and a speaker, each with its address, maker and response time">
  <img src="docs/images/devices_scanning_dark.webp" width="250" alt="Devices on your network while the scan is running (dark)">
  <img src="docs/images/tracker_connected_light.webp" width="250" alt="Signal tracker on an access point: -61 dBm, same area, about 6.4 m away, moving away, with the signal history">
</p>
<p>
  <img src="docs/images/tracker_picker_light.webp" width="250" alt="Signal tracker: pick an access point">
  <img src="docs/images/tracker_bluetooth_picker_light.webp" width="250" alt="Signal tracker: pick a Bluetooth device">
  <img src="docs/images/tracker_bluetooth_dark.webp" width="250" alt="Signal tracker following a Bluetooth device (dark)">
</p>

**Your networks**

<p>
  <img src="docs/images/networks_light.webp" width="250" alt="Networks: search, filter by band and sort">
  <img src="docs/images/network_detail_owned_light.webp" width="250" alt="Network detail for one of your networks, with its suggestions">
  <img src="docs/images/my_networks_light.webp" width="250" alt="My Wi-Fi: the networks you control, their score and suggestions">
</p>

**Your router** (optional)

<p>
  <img src="docs/images/router_connected_light.webp" width="250" alt="Your router: a Vodafone Smart Router Wi-Fi 6 with its firmware and uptime, and a health check for slow Wi-Fi: 40 MHz on 2.4 GHz, a device with a weak signal, 802.11b on, a radar channel">
  <img src="docs/images/router_wrong_password_dark.webp" width="250" alt="Your router (dark): pick MEO, Vodafone or NOS and the router model, then log in; a wrong password is reported and never retried">
</p>

## Features

| | | Asks for |
| --- | --- | --- |
| **Spectrum dashboard** | Congestion gauges per band, and an animated chart where every access point is drawn over the frequencies it occupies (20 to 320 MHz, 80+80 MHz included). All bands at once or one at a time, with overlays you switch on and off: your networks, the best channel, the non-overlapping channel guide (with DFS ranges) and suggested moves, previewed as dashed "ghost" hills. An occupancy strip and per-channel congestion bars complete it | Precise location |
| **Your connection** | Band, channel, standard, link speed and signal of the network you are on, how busy its channel is and a quieter one when there is one | Precise location |
| **My Wi-Fi** | Tick the networks you control (router, mesh, hotspot); every other network is a neighbour whose settings are fixed. A score, and suggestions for your networks only: a quieter channel (planned so your own access points do not collide), a narrower or wider channel, stronger security, enabling a band, or moving the router when the signal is weak. Suggestions are averaged over the last few scans taken in one spot, and flagged as still measuring until three of them agree, so they do not change with every scan | — |
| **Networks** | Search, filter (band, yours) and sort (signal, name, channel); a detail page with a signal gauge, channel and frequencies, the networks that overlap it, a "this is my network" switch and its suggestions on the chart | Precise location |
| **Signal quality** | Every network's signal rated for calls and video (−67 dBm or better) and for browsing (−70 dBm or better), with an **estimated SNR** from the noise floor of its channel width, and what to do about it: too weak, a loud neighbour on the channel, a better band, roaming between access points of the same name | Precise location |
| **Access point details** | What the access point announces in its beacons: connected devices and channel load, country, Wi-Fi generation, **security** (WPA3/WPA2, ciphers, protected management frames, WPS, transition mode) and **roaming** (802.11k/v/r), with warnings, the other access points of the same network, and a **beacon frame inspector** listing every information element and its bytes | Precise location |
| **Scan log** | Each scan compared with the one before: networks that appeared or disappeared, and those that got stronger or weaker | Precise location |
| **Signal meter** | A live dial for your connection, once a second: dBm, estimated SNR, link speeds, whether it is good enough for calls and for browsing, a two-minute history chart of signal and SNR, and advice as you move | Precise location |
| **Site survey** | Take a photo of your floor plan (or use a grid), tap where you stand, and a **coverage heatmap** fills in. Mark the router, see the weak spots and the share of the plan ready for calls and browsing, **simulate the router** somewhere else, or let the app suggest the spot that covers the most. Kept in memory only | Precise location |
| **Interference check** | Phones cannot see non-Wi-Fi energy, so the app looks for its traces: a channel busier than its networks explain, a link slower than the signal allows, a jumpy signal. A verdict, the likely sources (microwave, baby monitor, Bluetooth, cordless phone, video sender…), and an **appliance test** that compares readings with the suspect switched off and on | Precise location |
| **Ping** | Round trip, jitter and loss to your router and to the internet (`1.1.1.1`), every second, with a sparkline of the last half minute. A **pause** button that stays paused across restarts, and shortcuts to Speedtest and Waveform's bufferbloat test for a test under load | Local network access, Android 17+, for the router only |
| **Devices on your network** | Every address of your Wi-Fi is checked, and devices are asked for their names over mDNS (Bonjour), SSDP (UPnP), NetBIOS and reverse DNS through the router. Each one with its address, name, a **guessed type** (phone, TV, printer, speaker, console…) and maker, the services it announces, how it was found and how fast it answers. Router first, then this phone | Local network access, Android 17+ |
| **Your router** (optional) | Log in to the router MEO, Vodafone or NOS gave you (FiberGateway, Huawei Smart Router, Sagemcom Giga Router; see [router support](docs/router-support.md)) to see every device it serves with its band, signal and speed, the Wi-Fi channels, widths and power, the fibre or DSL line, firmware and uptime, and **checks for slow Wi-Fi** (weak devices, too wide or fixed channels, 5 GHz off, weak fibre signal, long uptime). Talks only to your router; the password stays in memory unless you ask to remember it, then it is encrypted with a key that never leaves the phone | Local network access, Android 17+ |
| **Signal tracker: access points** | Pick an access point and walk: a radar, the signal in dBm, a proximity label (right here … very far), closer / further, and a history chart with your strongest reading. With an access point that supports Wi-Fi RTT (802.11mc/az), the **distance in metres**, to a metre or two | Nearby devices, only for the distance |
| **Signal tracker: Bluetooth** | Bluetooth Low Energy devices around you (earbuds, watches, trackers…) with their name and maker, strongest first; pick one and follow its signal, several readings a second | Nearby devices |
| **Auto-scan** | Scans again while the app is on screen, within Android's limits, and never in the background | — |
| **Look and feel** | Material 3, light and dark (optional dynamic colour), animations throughout, edge-to-edge, predictive back, a navigation bar on phones and a rail on tablets | — |
| **Data storage** | Only your settings, the networks you marked as yours and, if you ask, your router login (encrypted, never backed up), on the device | — |

### What Android does not let apps do

WiFi Doctor works within Android's privacy rules. What they rule out, and what stands in:

- **Wi-Fi scans are throttled** to 4 every 2 minutes while the app is open. The tracker gets a
  reading every second from the network you are connected to; for any other access point, about
  one every 30 s, or every 3 s with *Developer options → Wi-Fi scan throttling* turned off.
- **Scans need precise location** and the Location setting on, on every Android version, because
  nearby networks can reveal where you are. The app never reads your location.
- **Other devices' hardware (MAC) addresses are hidden** since Android 10, so the maker and type
  of a device on your network are guessed from the names and services it announces. A device that
  is asleep, ignores pings and stays silent may not show up.
- **Android does not report the noise level**, so the SNR is an estimate from the thermal noise floor
  of the channel width, and the phone cannot see non-Wi-Fi energy (microwaves, baby monitors): the
  interference check reads its traces instead. Apps cannot capture packets either; beacon details come
  from the information elements Android passes on with each scan.
- **Distance in metres needs Wi-Fi RTT** on both sides: a phone that supports it and an access
  point that answers 802.11mc or 802.11az ranging. Without it, the tracker uses signal strength.
- **Bluetooth devices change their address** every few minutes (most phones and many accessories).
  When the one you follow goes quiet, pick it again from the list.
- **Android 17 asks before an app contacts devices on your network**, the router included. Without
  it, the router ping is skipped, the device list stays empty and the router login cannot connect;
  the internet ping still runs.

In English. No account and no server: nothing is collected, and the only traffic is the ping, the device discovery and, if you use
it, the login to your own router; the last two never leave your network ([privacy policy](https://www.pedrovicente.pt/privacy/wifi-doctor)).

## Build

Requires JDK 21 and the Android SDK, platform `android-37.2` (`scripts/setup-android-sdk.sh`
installs one).

```bash
./gradlew assembleDebug                                                              # debug APK
./gradlew ktlintCheck :app:lintDebug                                                 # style + lint
./gradlew testDebugUnitTest :core:model:test :core:domain:test verifyRoborazziDebug  # unit + screenshot tests
./gradlew assembleRelease && ./scripts/verify-obfuscation.sh                         # R8 release
```

Releases are built and published by CI on every push to `main` (GitHub Releases, and the Play
Console once configured); see [CI_CD.md](CI_CD.md). The images in this README are cropped from the
screenshot tests by `scripts/readme-screenshots.py`. The launch video is drawn from the same tests' dark
goldens; its scenes, music and render scripts are in [`docs/video/source`](docs/video/source).

Kotlin, Jetpack Compose, MVVM, Coroutines/Flow, Clean Architecture with one module per feature, Koin,
Navigation 3, DataStore; `targetSdk` 37, `minSdk` 32. Architecture, commands and conventions:
[AGENTS.md](AGENTS.md). Pipelines: [CI_CD.md](CI_CD.md). Play Store listing: [store-listing/](store-listing/README.md).
