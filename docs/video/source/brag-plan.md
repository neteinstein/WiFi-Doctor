# /brag plan — WiFi Doctor

**What it is:** an Android Wi-Fi analyser that shows which channels every network around you occupies on 2.4, 5 and 6 GHz, and what to change on *your own* router to make it faster. It also lists the devices on your network and walks you to an access point or a Bluetooth device by its signal.

**Who it's for:** anyone whose Wi-Fi is slow in a flat or a busy street, and who wants a straight answer ("move to channel 1"), not a wall of numbers.

**What sets it apart:** suggestions only for the networks you control (neighbours are fixed interference); spectrum hills for every access point up to 320 MHz wide; devices named over mDNS/SSDP/NetBIOS; a signal tracker with Wi-Fi RTT distance; no account, no ads, nothing collected; open source.

**Most impressive claim:** it reads the crowd on your channel and says, in one line, where to go: *"Channel 6 is moderate. Channel 1 is quieter."* → *"Move Home to channel 1."* (both are the app's own copy).

**Visual hook:** the app's spectrum chart, rebuilt at full screen from `SpectrumDrawing.kt` (same hill path, same per-BSSID colours from `chartPalette`, same spring): seven networks grow in, three of them pile onto channel 6 — yours among them.

**Real UI shown:** the Roborazzi goldens in `feature/*/src/test/screenshots/` (dark theme), rendered by the app's own Compose code: dashboard, My Wi-Fi, devices, signal tracker (access point + Bluetooth). They're animated as a live phone: scroll, tap, navigate, list rows appearing one by one, the signal history drawing in.

**Placeholder data:** every network, address and device on screen comes from the repo's sample fixtures (`SampleNetworks`, `SampleDevices`: "Home", "Vodafone-7F21", BSSIDs like `a0:00:00:00:00:01`, "Sam's MacBook Pro", "Ana's Buds2 Pro"). They are fictional and already public in the README. Nothing real is shown.

**Tone:** `default` — punchy, playful, clean. Dark "night sky" theme, as the app itself says, "so the coloured spectrum pops".

**Visual identity:** background `#081113` with a slow teal/violet aurora (primary `#5CE1CC`, tertiary `#DDB8FF`, like `AuroraBackground`); text `#DDE4E2`, muted `#BEC9C5`; band colours 2.4 GHz `#FFC266`, 5 GHz `#5CCBFF`, 6 GHz `#CF9BFF`; moderate `#FFD54F`, quiet `#5BE39A`. The icon from `docs/icon.svg`. Type: Inter Display / Inter (the app uses the system Roboto; Inter is the closest installed face and only carries the captions).

**Format:** landscape 1920×1080, 30 fps, 21.0 s (630 frames). Landscape fits both the README and the 16:9 card on pedrovicente.pt/my-apps.

## Music

120 BPM, A major, bar grid offset so bars start at 1.0, 3.0, 5.0 … (0–1 s is a two-beat pickup). Chords per bar: F#m · D · A · E · F#m · D · A · E · D · A. Drums drop at the reveal (3.0 s). Every cut lands on a beat; the big ones on a bar line.

## Storyboard

| # | Time | Scene | On screen | Readable text (words → hold) |
|---|---|---|---|---|
| 1 | 0.0–3.0 | **Hook** | Full-width 2.4 GHz spectrum: hills grow in on 8th notes; Home, Vodafone-7F21 and MEO-WiFi stack on channel 6; a "Ch 6 · Moderate" chip lands. | "Your Wi-Fi is sharing channel 6." (6 → 1.8 s; on screen 0.6–3.0) |
| 2 | 3.0–5.0 | **Reveal** | Drop. Icon springs in, "WiFi Doctor", "Wi-Fi analyser for Android", band chips 2.4 · 5 · 6 GHz. A phone rises on the right with the real dashboard ("13 networks nearby"), gently scrolling. | "Wi-Fi analyser for Android" (4 → 1.2 s; 3.5–5.0) |
| 3 | 5.0–9.0 | **The fix** | Phone scrolls to My Wi-Fi, taps "Move Home to channel 1", navigates to the real My Wi-Fi screen. Left: caption + the rebuilt spectrum with the app's suggested-move overlay: a dashed ghost hill marching onto channel 1, with the arrow and the best-channel star. | "It tells you what to change on your router." (9 → 2.7 s; 5.4–9.0) |
| 4 | 9.0–13.0 | **Devices** | Phone (left) on the real devices screen; the nine device rows drop in one by one on 16th notes. Right: caption. | "See every device on your Wi-Fi." (6 → 1.8 s) + "With its name, maker and type." (6 → 1.8 s) |
| 5 | 13.0–17.0 | **Signal tracker** | Two phones: the tracker on the router "Home" (about 6.4 m away, signal history drawing in) and on "Ana's Buds2 Pro" ("Right here"). Soft radar rings pulse behind them. | "Follow the signal to your router. Or your earbuds." (9 → 2.7 s) |
| 6 | 17.0–21.0 | **Outro** | Icon + name, "No account. No ads. Nothing collected.", "Open source · Android 12L+", the GitHub URL. The spectrum along the bottom now shows Home alone on channel 1 — the payoff. Final chord at 19.0, rings out. | 6 + 4 + URL → ~3.4 s; on screen 17.4–21.0 |

Transitions: old content out, then new in (no muddy crossfades); dips through the background between scenes 1→2, 3→4, 4→5, 5→6. The phone persists from 2 into 3.

**Poster:** a settled frame of scene 3 or the reveal (name + tagline + real dashboard), baked in as frame 0.

**Share caption:** see `share-copy.txt`.
