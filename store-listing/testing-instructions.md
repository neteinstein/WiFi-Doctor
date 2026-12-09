# Testing instructions for Google Play

This document has two audiences, since Play Console asks for each separately: **App content →
App access** (what a Google reviewer needs to reach every feature) and the **internal testing
track** (what a tester on your team checks before a release is promoted further).

## 1. App content → App access

Play Console asks whether any part of the app is restricted (login, membership, location).

**Answer: All functionality is available without special access.** `org.neteinstein.wifidoctor`
has no account, no login and no paid tier. A reviewer needs only a device with Wi-Fi and the
Location setting on. If Play asks for a note anyway, use something like:

> No login is required. On first launch WiFi Doctor asks for precise location, because Android only
> gives Wi-Fi scan results to apps with it; the app never reads the location. Keep the phone's
> Location setting on. The dashboard then shows the networks around you. "Devices on your network"
> and the router ping ask for Nearby devices / local network access on Android 17 and later. The
> signal tracker asks for Nearby devices only when you tap "Show distance" or open its Bluetooth tab.
> Everything works on any Wi-Fi network; no special hardware is required. The distance in meters
> needs an access point and phone with Wi-Fi RTT (802.11mc/az); without it the tracker uses the
> signal strength. The optional "Your router" screen logs in to the user's own router (MEO,
> Vodafone or NOS in Portugal) with that router's admin password; it is not an account in the app,
> and without such a router it shows the login form and a clear error.

No video is needed: nothing is behind a login, and no permission the app uses needs a Permissions
declaration form (see [README.md](README.md#permissions-and-declarations)).

## 2. Internal testing track (pre-release QA)

PR Checks and Release (`.github/workflows/pr.yml`, `release.yml`) run ktlint, Android Lint, unit
tests, Roborazzi screenshots, coverage and the R8 check, but **nothing in CI runs the app on a
device**: real scans, Android's scan throttling, permissions, Wi-Fi RTT and Bluetooth all need a
phone. Run this checklist against the `internal` track build before promoting it.

### Setting up testers

1. [Play Console](https://play.google.com/console) → the app → **Testing → Internal testing**.
2. **Testers** tab → create or edit the email list, add each tester's Google account.
3. Share the **opt-in URL** from that tab: testers must open it and tap "Become a tester" before the
   app shows up for them in the Play Store.
4. A build reaches this track automatically on every push to `main` once
   `ANDROID_PUBLISHER_CREDENTIALS` is set (see [CI_CD.md](../CI_CD.md)); testers get it as a normal
   Play Store update.

### Manual test script

**Permissions and first launch**
- [ ] Fresh install: the dashboard explains why location is needed before Android's prompt.
- [ ] Grant **approximate** only: the app asks for precise location again ("Precise location
      needed"), and shows nothing until it is granted.
- [ ] Deny twice ("don't ask again"): the button opens the app's settings page.
- [ ] Location setting off: the app says so and opens the system Location setting.
- [ ] Wi-Fi off: the dashboard shows "Wi-Fi is turned off" with a button to turn it on.

**Dashboard and spectrum**
- [ ] Networks nearby, the connected network (band, channel, standard, link speed, signal) and
      the band gauges match what the router's own page shows.
- [ ] The spectrum shows each access point over its frequencies; switching bands and overlays (your
      networks, best channel, channel guide, suggestions) animates and is interruptible.
- [ ] Pull a scan more than 4 times in 2 minutes: the throttling is reported gracefully, no crash.
- [ ] Auto-scan on (Settings): scans repeat while the app is on screen, and stop when it is in the
      background (no scans in the background).

**Ping**
- [ ] Router and internet round trip, jitter and loss update every second with a sparkline.
- [ ] Pause: nothing is measured; kill and reopen the app: still paused. Resume works.
- [ ] Android 17+: deny local network access: the router ping is skipped and the internet ping
      keeps running.
- [ ] Speedtest opens the Speedtest app when installed, the website otherwise; the bufferbloat test
      opens in the browser.

**My Wi-Fi and networks**
- [ ] Mark your own network(s) as yours: suggestions appear for them only; neighbours get none.
- [ ] Mark a hidden network as yours: it stays marked after a restart.
- [ ] Networks: search, filter by band and by yours, sort by signal, name and channel; the detail
      page shows the overlapping networks and the "this is my network" switch.

**Devices on your network**
- [ ] Android 17+: without local network access the screen shows the "Allow" card instead of
      scanning; allowing it starts the scan.
- [ ] The router comes first, then this phone; TVs, printers and speakers show a name and a guessed
      type. Leaving the screen and coming back starts from an empty list (nothing is kept).

**Your router** (needs a MEO FiberGateway, a Vodafone Huawei Smart Router or a NOS Sagemcom router;
see [docs/router-support.md](../docs/router-support.md))
- [ ] Dashboard tile and the devices screen's "Log in to your router" both open the screen.
- [ ] Android 17+: deny local network access: "Allow" appears; allowing it connects.
- [ ] Wrong password: "Wrong username or password", and no second attempt (the router must not
      lock you out). Right password: model, firmware, uptime, line, Wi-Fi radios, clients and checks.
- [ ] The MEO (Telnet) and HTTP models warn that the login is unencrypted before connecting.
- [ ] Without "Remember this login", reopening the app asks for the password again. With it, the
      app reconnects by itself, on that Wi-Fi network only; "Forget saved login" clears it.
- [ ] Switch to another Wi-Fi network while connected: the session ends ("You changed networks").
- [ ] Every model marked "Untested" that you have: note what works in an issue.

**Signal tracker**
- [ ] Access point: the connected network updates about every second; another one about every
      30 s (every 3 s with *Developer options → Wi-Fi scan throttling* off).
- [ ] "Show distance" asks for Nearby devices; with an RTT access point the distance in meters
      appears, without one the tracker keeps using signal strength.
- [ ] Bluetooth tab asks for Nearby devices; devices nearby appear strongest first; following one
      updates several times a second. Nothing is paired (check Android's Bluetooth settings).

**Look and feel**
- [ ] Light and dark themes, dynamic colour on and off.
- [ ] Gesture and 3-button navigation, portrait and landscape, a tablet or foldable (navigation
      rail), and predictive back from every screen.

**Privacy**
- [ ] With a traffic monitor (e.g. a router's connection list or PCAPdroid), the only traffic is
      the ping to the router and `1.1.1.1`, the local discovery while the devices screen is open,
      and, while the router screen is open and connected, traffic to the router's address only.
- [ ] With "Remember this login" ticked, `adb shell bmgr backupnow org.neteinstein.wifidoctor`
      backs up only `user_preferences` (no `router_login`).
