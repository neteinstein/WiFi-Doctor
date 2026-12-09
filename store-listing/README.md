# Play Store listing assets

Everything needed to fill in the **Main store listing** (and the **App content** declarations,
**Data safety** included) for `org.neteinstein.wifidoctor` in the
[Google Play Console](https://play.google.com/console) lives in this folder. Nothing here is uploaded
by CI: the release workflow publishes the App Bundle only, and the listing is pasted and uploaded by
hand (see [Play Console fields](#suggested-play-console-fields-not-covered-by-a-file)).

## What's here

```
store-listing/
├── text/
│   └── en-US/   title.txt, short_description.txt, full_description.txt, release_notes.txt
├── graphics/
│   ├── icon-512.png                  512x512 hi-res icon
│   └── feature-graphic-1024x500.png  1024x500 feature graphic
├── screenshots/
│   ├── phone/                        8 captioned 1080x1920 screenshots
│   ├── sevenInchTablet/              same 8 moments, 1920x1080 "large screen" layout
│   └── tenInchTablet/                same 8 moments, 2560x1440 "large screen" layout
├── scripts/store_assets/build.sh     regenerates everything under graphics/ + screenshots/ (needs Playwright)
├── scripts/check_listing.py          checks every text length and image size against Play's limits
├── privacy-policy/en-US.md           copy of the published privacy policy (see below)
├── data-safety.md                    cheat-sheet for the Data safety questionnaire
└── testing-instructions.md           App access instructions + internal-track QA checklist
```

The app is in English only, so there is one locale, `en-US`, which is also the listing's default
language.

## Copy-pasting the text fields

| Play Console field | File | Limit | Current length |
|---|---|---|---|
| App name | `text/en-US/title.txt` | 30 chars | 27 |
| Short description | `text/en-US/short_description.txt` | 80 chars | 80 |
| Full description | `text/en-US/full_description.txt` | 4000 chars | 3669 |
| What's new (this release) | `text/en-US/release_notes.txt` | 500 chars | 381 |

Paste each file's contents verbatim into the matching field. The store title is
**"WiFi Doctor: Wi-Fi Analyzer"**, which says what the app is; the app's own name on the device
stays "WiFi Doctor" (`app_name`), and Play allows the two to differ. The listing is US English
(analyzer, neighbor, color, meters), unlike the app's British spelling in the README.

The text sticks to what the app does and what the [privacy policy](https://www.pedrovicente.pt/privacy/wifi-doctor) says:
no claim of collecting nothing that the policy does not also make, no feature the README does not
list, no emoji or keyword lists. When a feature or the policy changes, update
`full_description.txt` in the same PR.

Re-check lengths (and the images) after editing:

```bash
python3 store-listing/scripts/check_listing.py
```

## Graphics & screenshots

Everything here is ready to upload as-is.

**Icon** (`graphics/icon-512.png`, 512x512, 32-bit PNG). The real launcher glyph from
`app/src/main/res/drawable/ic_launcher_foreground.xml` (the two Wi-Fi arcs and the pulse line, path
for path) on the gradient of `docs/icon.svg`, full bleed. Play applies its own rounded mask, so the
corners are left square.

**Feature graphic** (`graphics/feature-graphic-1024x500.png`). The icon, the app name and the
promise ("See who shares your Wi-Fi channels"), next to two phones showing the band gauges and
spectrum, and the signal tracker.

**Screenshots.** Each one pairs a headline with a real screen in a phone frame, plus a floating
callout. Upload them in this order:

| # | File | Headline | Screen (golden) |
|---|---|---|---|
| 1 | `01-dashboard.png` | Your Wi-Fi, diagnosed at a glance | Dashboard: networks nearby, connection, ping, My Wi-Fi (`dashboard_light`; tablet: `dashboard_tablet_light`) |
| 2 | `02-spectrum.png` | See who shares your channels | Band gauges and the 2.4 GHz spectrum (`dashboard_new_user_light`, scrolled) |
| 3 | `03-my-wifi.png` | Tips for your router, not the neighbors' | My Wi-Fi: score and suggestion (`my_networks_light`; tablet: `my_networks_tablet_light`) |
| 4 | `04-network-detail.png` | Every network, in detail | Network detail of an owned network, dark (`network_detail_owned_dark`) |
| 5 | `05-devices.png` | What is on your network? | Devices on your network (`devices_light`) |
| 6 | `06-find-router.png` | Walk to your access point | Signal tracker with a Wi-Fi RTT distance (`tracker_connected_light`) |
| 7 | `07-bluetooth.png` | Find your lost earbuds | Signal tracker on a Bluetooth device, dark (`tracker_bluetooth_dark`) |
| 8 | `08-privacy.png` | No account. Nothing collected. | Settings, dark (`settings_dark`) |

Play shows up to 8 phone screenshots, so this fills every slot.

**How they are made.** The screens are not redrawn: `scripts/store_assets/store.html` crops the
Roborazzi goldens (`feature/*/src/test/screenshots/*.png`, 824x4000 phone and 1920x2100 tablet, full
scroll height) into the device frames with CSS, and `render.js` renders each asset with headless
Chromium. The goldens render the stateless screens from `sampleNetworks()` and the real use cases,
so every network name, address and number is fictional and the UI is exactly what the app draws.
They have no status or navigation bar (Robolectric draws none). The headlines use Inter, bundled in
`scripts/store_assets/fonts/` with its licence.

They meet Play's requirements:
- **Phone:** 1080x1920 (9:16), 24-bit PNG, no alpha, 8 images (Play needs at least 2, allows 8).
- **Tablets:** `screenshots/sevenInchTablet/` (1920x1080) and `screenshots/tenInchTablet/`
  (2560x1440) cover the **7-inch** and **10-inch tablet** slots under "Large screens" in Play
  Console. They are 16:9 landscape, 8 images each. The dashboard and My Wi-Fi use the real tablet
  layout (`NavigationSuiteScaffold` switches to a rail); the other screens have no tablet golden, so
  they show the phone screen beside the headline rather than a stretched UI.

To change copy, layout or which golden is shown, edit the `SHOTS` table in `store.html`, then
regenerate everything:

```bash
store-listing/scripts/store_assets/build.sh                       # all graphics and screenshots, then the checks
store-listing/scripts/store_assets/build.sh --only 02-spectrum    # one screenshot, all three sizes
```

`build.sh` needs Node with Playwright (Chromium), and Python 3 with Pillow. After a UI change,
re-record the goldens first (`./gradlew recordRoborazziDebug`), then run it, so the store images
follow the app the same way the README images do (`scripts/readme-screenshots.py`).

## Videos

There is no promo or navigation video yet. The **Video** field of the main listing is optional and
takes a YouTube URL, and App access needs no video (nothing is behind a login), and no permission
WiFi Doctor uses needs a declaration video. If you record one, upload it to YouTube (unlisted is
fine), paste the link, and add it under `video/` with a `video/README.md`, as SMS Toolbox does.

## Privacy policy

The policy is published on the author's site, with the other apps' policies:
**https://www.pedrovicente.pt/privacy/wifi-doctor** (source:
`src/content/pages/privacy/wifi-doctor.mdx` in
[neteinstein/neteinstein.org](https://github.com/neteinstein/neteinstein.org)).
`privacy-policy/en-US.md` is a copy kept identical to it; there is no GitHub Pages copy (see
"Privacy policy" in `AGENTS.md`).

Paste the policy URL into **App content → Privacy policy** and **Store settings → Store listing
contact details → Privacy policy**. It is load-bearing: the store text and
[`data-safety.md`](data-safety.md) must not contradict it, and any new network use or data
handling updates the published page and `privacy-policy/en-US.md` first (see `AGENTS.md`).

## Suggested Play Console fields not covered by a file

- **App or game:** App. **Free or paid:** Free.
- **App category:** Tools
- **Tags:** Wi-Fi analyzer, network tools (pick the closest ones Play offers)
- **Contact email:** required by Play and shown on the listing. The app has none yet: use an
  address you are happy to publish (a group or alias rather than a personal inbox), and add it to
  the privacy policy's Contact section in the same change if you want it there too.
- **Website:** `https://github.com/neteinstein/WiFi-Doctor`
- **Privacy policy URL:** `https://www.pedrovicente.pt/privacy/wifi-doctor`
- **Ads:** No, the app contains no ads.
- **App access:** All functionality is available without special access (see
  [`testing-instructions.md`](testing-instructions.md)).
- **Content rating:** run the questionnaire as a utility: no violence, sexual content, gambling or
  user-generated content, no sharing of the user's location with other users, no unrestricted web
  browsing (the Speedtest and bufferbloat buttons open an app or a page in the browser; they do not
  embed one). The expected result is Everyone / PEGI 3.
- **Target audience:** 13 and over (or 18 and over). The app is not directed at children; picking
  an under-13 group brings in the Families policy for no benefit.
- **News app:** No. **Government app:** No. **Financial features:** none.
  **Health:** No, despite the name: "Doctor" is about Wi-Fi.
- **Data safety:** see [`data-safety.md`](data-safety.md).

## Permissions and declarations

No permission WiFi Doctor requests needs a Play **Permissions declaration form**:

- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` are foreground only (no
  `ACCESS_BACKGROUND_LOCATION`), which Play does not review. Android needs them for Wi-Fi scan
  results; the app never reads the location.
- `NEARBY_WIFI_DEVICES`, `BLUETOOTH_SCAN` and `ACCESS_LOCAL_NETWORK` are runtime permissions in the
  "Nearby devices" group, asked from the button that needs them.
- No SMS, call log, accessibility, all-files, exact alarm, foreground service or
  `QUERY_ALL_PACKAGES` permission. If one is ever added, add its declaration notes here.

Every permission and what it is used for is listed in the privacy policy's *Permissions* section;
check that the release build's merged manifest (Android Studio's *Merged Manifest* tab, or the
`AndroidManifest.xml` under `app/build/intermediates/` after `assembleRelease`) still matches it
before each release that adds a dependency. The only `<queries>` entry is the Speedtest app's
package, to choose between the app and the website.
