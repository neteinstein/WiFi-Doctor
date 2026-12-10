# Data safety cheat-sheet (Play Console → App content → Data safety)

This is a starting point for the **Data safety** questionnaire, derived from the
[privacy policy](https://www.pedrovicente.pt/privacy/wifi-doctor) (copy: [`privacy-policy/en-US.md`](privacy-policy/en-US.md)) and the app's actual code. It is **not legal advice**:
always complete the live questionnaire in Play Console yourself; wording and categories change
over time.

The key rule Google uses: **"collected" means transmitted off the device** to the developer or a
third party. Data the app only processes on the device, in memory or in its private storage, is
**not** collected for this form, even when Android makes the app ask for a runtime permission to
get it (location for Wi-Fi scans, Nearby devices for Bluetooth). **"Shared"** means transferred to a
third party; a transfer the user starts and expects (opening a link to another app or site) is not
sharing.

## Suggested answers

**Does your app collect or share any of the required user data types?**
→ **No.** Nothing about the user or the device is sent to the developer or to any third party.

With "No", Play skips the data-type and security-practice questions and the listing shows
"No data collected" and "No data shared with third parties".

### Why each feature does not change that answer

| What the app handles | Leaves the device? | Why it is not collection or sharing |
|---|---|---|
| Wi-Fi scan results (SSID, BSSID, channel, width, signal, security, standard, beacon information elements) and the connection's link speeds | No | Read from Android and processed in memory to draw the spectrum, score channels and assess the signal; discarded when the app closes. |
| Signal meter, interference check and scan log readings | No | Sampled from the connection and scans while the screen is open, kept in memory and discarded when the user leaves it. |
| Site survey (spots tapped on a floor plan with their signal, router position) and the floor plan picture | No | Kept in memory until the app closes. The picture is chosen with the system photo picker (no permission, access to that picture only) and only displayed: never copied, stored or uploaded, so *Photos and videos* is not collected. |
| Networks you mark as yours (SSID, or BSSID when hidden) and settings (theme, dynamic colour, auto-scan, ping paused) | No (see Android backup below) | Stored in the app's private DataStore only. |
| Location | No | The app holds location permission because Android requires it for scan results, and never asks the location services for a position. Nothing location-derived is sent. |
| Ping to the router and `1.1.1.1` | Packets go out, but carry no data | A zero-filled ICMP echo, or a TCP connect to port 80 that is closed without sending anything. Like any connection it reveals the public IP to Cloudflare, but no user data type is transmitted, and the user can pause it. |
| Devices on your network (addresses, names, makers, models, services) | No | Discovery traffic (connection probes, mDNS, SSDP, NetBIOS, reverse DNS through the router) stays on the local subnet, carries nothing about the user, and the answers stay in memory while the screen is open. |
| Router login and router data (opt-in "Your router" screen: admin user name and password; the router's clients with name, address, MAC, band, signal and rate; Wi-Fi settings; line status; model, firmware, uptime) | Only to the user's own router, on the local network | The user types the credentials and asks to connect; they go to the Wi-Fi network's gateway (or an address the user types inside the Wi-Fi subnet), never to the developer, a third party or the internet. What the router answers stays in memory while the screen is open. Like a browser logging in to the router's admin page, this is the user's own device talking to the user's own device. |
| Remembered router login (only if "Remember this login" is ticked) | No | Stored on the device, encrypted (AES-GCM) with an Android Keystore key, in its own DataStore file (`router_login`) that is excluded from cloud backup and device transfer. Deleted, with its key, by "Forget saved login". |
| Bluetooth devices nearby (name, address, maker ID, signal) | No | The app only listens to BLE advertisements; it never connects or pairs, and keeps what it hears in memory while the tab is open. |
| Wi-Fi RTT ranging | No | Timing frames between the phone and the access point, handled by Android; the distance stays on screen. |
| Speedtest / bufferbloat buttons | No | They open another app or a web page at the user's request; WiFi Doctor passes nothing to them. Those services' own policies apply. |
| Crash reports, analytics, ads | No | The app contains no analytics, advertising, crash reporting or other data-collecting SDK. |

**Android backup.** `data_extraction_rules.xml` lets Android back up the settings file
(`datastore/user_preferences.preferences_pb`) to the user's Google account and move it to a new
phone. Nothing else is included: the remembered router login (`datastore/router_login.preferences_pb`)
is left out of both, and its Keystore key could not be restored on another phone anyway. That transfer is done by Android under the user's own Google account, not by the app, and
the developer never receives it, so it is not collection by the app. The privacy policy says the
same in *What the app stores*. Re-check Google's current Data safety help on Android backup before
submitting; if its guidance changes, the closest data type is *App activity → Other actions*
(settings) and *Device or other IDs* (the BSSID of a hidden network marked as yours).

## Security practices section

Only shown if you answer "Yes" above. If a future version collects anything, answer these then:

- **Data encrypted in transit:** describe the new traffic (the ping carries no data, so it has no
  bearing). Note that the router login is not always encrypted in transit: MEO FiberGateways only
  offer Telnet and some Sagemcom firmwares plain HTTP, on the user's own local network; Huawei
  routers use HTTPS. Today this does not reach the form, because nothing goes to the developer or a
  third party.
- **Users can request data deletion:** there is no account or server record; users clear the app's
  storage or uninstall.

## When this form must change

Any new network use, SDK, analytics, crash reporting or ads changes these answers. `AGENTS.md`
requires a privacy policy update first; update this file and resubmit the Data safety form in the
same release.
