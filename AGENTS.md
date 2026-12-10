# AGENTS.md

Guidance for AI agents and humans working on **WiFi Doctor**, an Android app that scans nearby Wi-Fi
networks and shows which frequencies each one occupies on 2.4, 5 and 6 GHz.

Read this file before changing code. CI (`CI_CD.md`) enforces most of it; the rest is review policy.

## Stack

| Area | Choice |
| --- | --- |
| Language | Kotlin 2.5 (K2, built-in Kotlin of AGP 9), JVM target 21 |
| Build | Gradle 9 Kotlin DSL, version catalog (`gradle/libs.versions.toml`), convention plugins in `build-logic/` |
| Android | AGP 9.5, `compileSdk` 37.2, `targetSdk` 37, `minSdk` 32 (Android 12L) |
| UI | Jetpack Compose (BOM), Material 3 + adaptive navigation suite, edge-to-edge, predictive back |
| Navigation | Navigation 3 (`NavDisplay`, `@Serializable` `NavKey` routes) |
| Architecture | Clean Architecture + MVVM, unidirectional data flow, `StateFlow` UI state |
| Async | Kotlin Coroutines and Flow |
| DI | Koin 4 (`viewModelOf`, `factoryOf`, `koinViewModel`) |
| Persistence | DataStore Preferences (user settings only) |
| Tests | JUnit 4, kotlin.test, kotlinx-coroutines-test, Turbine, MockK, fakes in `:core:testing`; Robolectric + Roborazzi screenshots |
| Quality | ktlint (Android Studio style) + Compose rules, Android Lint, Kover (≥ 80 % lines) |
| Release | R8 full mode (minify, obfuscate, shrink resources), Gradle Play Publisher |

Always use the **latest stable** version of a dependency that does not clash with the others, and
bump it in the version catalog only (Dependabot opens weekly PRs). Never hard-code versions in a
module's build file.

## Modules and layers

```
app                    Application, MainActivity, navigation shell, Koin start-up
feature/dashboard      Spectrum dashboard (band gauges, all-bands spectrum with overlays, channel congestion)
feature/mynetworks     "My Wi-Fi": pick the networks the user controls, score and optimisation tips
feature/networks       Network list (search, filter, sort), network detail (signal quality, beacon details, frame inspector) and scan log
feature/devices        Devices on your network: subnet sweep + mDNS/SSDP/NetBIOS/reverse DNS, types guessed from names
feature/settings       Theme, dynamic colour, auto-scan
feature/signal         Signal meter (live dBm, estimated SNR, history) and the non-Wi-Fi interference check
feature/survey         Site survey: readings tapped on a floor plan, coverage heatmap, router placement simulation
feature/tracker        Signal tracker: walk towards an access point (with Wi-Fi RTT distance) or a Bluetooth LE device
feature/router         Your router: opt-in login to MEO/Vodafone/NOS routers (clients, Wi-Fi, line) + slow Wi-Fi checks
core/model             Pure Kotlin domain models (WifiBand, WifiChannels, WifiNetwork, …)
core/domain            Pure Kotlin repository interfaces + use cases
core/data              Repository implementations, Android Wi-Fi data sources, mappers, DataStore
core/designsystem      Theme (colours, type, shapes, motion) and generic animated components
core/ui                Domain-aware shared UI (SpectrumChart + overlays, BandsOverview, tip cards, permission gate)
core/testing           Fakes, test data builders, MainDispatcherRule, flow helpers
core/screenshot-testing Robolectric + Roborazzi base class (`ScreenshotTest`) and sample networks
```

Dependency rules (enforced by module dependencies, keep them that way):

- `feature:*` → `core:domain`, `core:model`, `core:ui`, `core:designsystem`. **Never** `core:data` and
  **never** another feature. Cross-feature navigation goes through callbacks wired in `:app`.
- `core:domain` and `core:model` are pure Kotlin/JVM modules: no Android imports.
- `core:data` is the only module that touches `WifiManager`, `ConnectivityManager`, `WifiRttManager`,
  `BluetoothLeScanner`, sockets or DataStore.
  Framework objects are converted to plain `Raw*` data classes at the edge, so mapping logic stays
  unit-testable.
- `:app` is the only module that knows every module; it assembles the Koin graph (`appModules`).

### A new feature

1. Create `feature/<name>` with `plugins { alias(libs.plugins.wifidoctor.android.feature) }` and include
   it in `settings.gradle.kts`.
2. Add a `@Serializable data object/class <Name>Route : NavKey` in `navigation/`.
3. ViewModel + immutable `UiState` + `<Name>Route` composable (state holder) + stateless `<Name>Screen`.
4. A Koin module in `di/`, registered in `app/…/di/AppModules.kt`.
5. Add an entry in `WifiDoctorApp.kt`, `kover(projects.feature.<name>)` in the root `build.gradle.kts`,
   and the route to `scripts/verify-obfuscation.sh`.

### Use cases and repositories

- One use case per class, named `<Verb><Noun>UseCase`, exposing `operator fun invoke`. Use cases hold
  business rules (occupancy scoring, channel recommendation, filtering, optimisation) and are pure.
- Interference is scored in one place (`Interference` in `core:domain`), shared by band occupancy and
  the optimisation engine, so the dashboard and the tips never disagree about how busy a channel is.
- Advice never rests on the latest scan alone: one scan reads signals a few dB off and misses access
  points, which flips suggestions between scans. Tips, channel advice, best channels and the occupancy
  shown next to them come from `GetSteadyScanUseCase`, which averages `WifiScanState.recentScans` (kept
  in memory by the repository) for as long as the signals show the phone has not moved. Every screen that
  shows advice uses it, so they agree; live readings (network list, signal meter, tracker, survey) keep
  the latest scan. Until `ScanStability.isSettled`, say so (`MeasuringCard`). Channels within 0.05
  congestion of the quietest are ties, broken by a fixed order and never by which is ahead by a hair.
- Only networks the user owns (`OwnedNetworks`, keyed by SSID, or BSSID when hidden) get suggestions;
  every other network is fixed interference. Keep that rule in `GetOptimizationReportUseCase`.
- Repositories are interfaces in `core:domain` and implementations in `core:data`. They expose
  `Flow`/`StateFlow` for observable data and `suspend` functions for one-shot actions.
- Inject a `TimeProvider` / dispatcher instead of calling `System.currentTimeMillis()` or hard-coding
  `Dispatchers.IO`, so everything is testable.

## ViewModels and Compose

- ViewModels expose a single `StateFlow<UiState>` built with `stateIn(viewModelScope,
  SharingStarted.WhileSubscribed(5_000), initial)`, and one-off events through a `Channel` as `Flow`.
- UI state classes are `@Immutable` data classes / sealed interfaces. Collect with
  `collectAsStateWithLifecycle()`.
- Split each screen into a stateful `…Route` (gets the ViewModel with `koinViewModel()`) and a
  stateless `…Screen(state, callbacks, modifier)` that is previewable.
- Composable parameters: required first, then `modifier: Modifier = Modifier`, then optional ones,
  then the trailing content lambda. Lambdas are present tense (`onSelectBand`, not `onBandSelected`).
- No hard-coded user-facing strings: use `stringResource` with resources prefixed by module
  (`dashboard_…`, `core_ui_…`). Colours come from `MaterialTheme.colorScheme` or
  `WifiDoctorTheme.extendedColors`, never literals in feature code.
- Animations use the tokens in `core/designsystem/theme/Motion.kt`. Keep them interruptible and
  respect state changes (use `animate*AsState`, `AnimatedContent`, `animateItem`).
- Light and dark themes must both look right; dynamic colour is optional and off by default.

## Android platform and Play Store policies

- **Edge-to-edge** is mandatory (`enableEdgeToEdge()`; targetSdk 35+ enforces it). Every screen
  handles insets through `Scaffold`/`WindowInsets.safeDrawing`; never pad with fixed status-bar
  heights. Test with gesture and 3-button navigation, and in landscape and on tablets
  (`NavigationSuiteScaffold` switches to a rail).
- **Predictive back** is enabled (`android:enableOnBackInvokedCallback="true"`); do not intercept Back
  without `BackHandler`/Navigation 3.
- **Permissions**: fine + coarse location on every API level, with no `maxSdkVersion`: Android still
  needs `ACCESS_FINE_LOCATION` for `getScanResults()`/`startScan()` on 13+, and redacts the connected
  SSID without it, so `NEARBY_WIFI_DEVICES` alone returns no networks. Request at the point of use with
  a rationale (`WifiPermissionGate`), ask again when only approximate location was granted, send the
  user to the system Location setting when it is off, and handle "don't ask again" by sending the user
  to the app settings.
- **Local network access** (Android 17, targetSdk 37): reaching any LAN address, the router included,
  needs the runtime `ACCESS_LOCAL_NETWORK` permission (Nearby devices group). Without it TCP to the LAN
  times out and UDP fails with `EPERM`. The router ping and the device list use it: ask at the point of
  use (`rememberLocalNetworkAccessRequest()`), skip the router while it is denied
  (`LatencyRepository.hasLocalNetworkAccess()`) and keep the internet ping running; the devices screen
  shows an "Allow" card instead of scanning (`NetworkDevicesRepository.hasLocalNetworkAccess()`).
- **Nearby devices**: `NEARBY_WIFI_DEVICES` (API 33+; fine location below) only for Wi-Fi RTT ranging,
  `BLUETOOTH_SCAN` only for the tracker's Bluetooth tab, each asked from the button that needs it
  (`rememberWifiRangingPermissionRequest`, `rememberBluetoothScanPermissionRequest`). `BLUETOOTH_SCAN`
  has no `neverForLocation`, which would filter beacons out. Never connect or pair to a Bluetooth
  device, and never persist sightings or discovered devices: they live in memory while on screen.
- **Device discovery** only talks to addresses inside the Wi-Fi subnet (capped at a /24), and the
  reverse DNS server only when it is itself on that subnet. Android hides other devices' MAC
  addresses (targetSdk 30+): never try to read the ARP table or work around that.
- **SNR and interference are estimates**: Android reports neither the noise floor nor non-Wi-Fi energy.
  `NoiseFloor` (`core:model`) derives the noise from the channel width, and the interference check reasons from
  clues (channel load the visible networks don't explain, link speed vs. signal, drops) plus the user's
  appliance on/off test. Say "estimated" in the UI; never claim a measurement the platform can't make.
- **Site survey** readings, router position and the floor plan live in memory only (`SiteSurveyRepository`).
  The plan is picked with the system photo picker (`PickVisualMedia`, no storage permission) and only
  displayed: never copy, persist or upload it without a privacy policy update.
- **Router login** (`feature/router`, `core/data/.../router/`) is opt-in and only talks to the Wi-Fi
  gateway or a typed address inside the Wi-Fi subnet (`RouterAddressPolicy`), over the Wi-Fi network's
  own sockets, with the same local network permission. Credentials are never logged (redact them in
  every `toString`), stay in memory unless the user ticks "Remember", and are then encrypted with an
  Android Keystore key in the `router_login` DataStore, which stays out of the backup rules. Never retry
  a rejected password (routers lock out), pin HTTPS certificates on first use and never fall back to HTTP
  once pinned, and keep what the router answers in memory only. Supported models and protocols are in
  `docs/router-support.md`; tests use fixture responses, never a real router.
- Wi-Fi scanning is throttled by Android (4 scans / 2 minutes in the foreground). Only scan while a
  screen is visible (`LifecycleStartEffect` → `onStart/onStop`) and surface throttling gracefully.
- `INTERNET` is used **only** for the dashboard ping (zero-filled ICMP echo, or a bare TCP connect, to the
  router and `1.1.1.1`), which the user can pause (persisted in DataStore), for device discovery on
  the local subnet while the devices screen is open, and for the router login above. No analytics and no
  other traffic: the privacy policy
  and the Play Data safety form state that nothing is collected. Any new network use or analytics needs a
  policy update first (see "Privacy policy" below).
- The Play listing lives in `store-listing/` (text, graphics, screenshots, `data-safety.md`). Its
  text must not claim anything the privacy policy contradicts: change both, and the Data safety
  answers, in the same PR. When a screen in the listing changes, re-record the goldens and run
  `store-listing/scripts/store_assets/build.sh` (it also runs `store-listing/scripts/check_listing.py`).
- Keep the splash screen API, adaptive + themed (monochrome) icon, per-app language config and
  backup rules (`data_extraction_rules.xml`) in place.

## Privacy policy

The privacy policy is published on pedrovicente.pt, with the author's other apps:
**https://www.pedrovicente.pt/privacy/wifi-doctor**. Its source is
`src/content/pages/privacy/wifi-doctor.mdx` in
[neteinstein/neteinstein.org](https://github.com/neteinstein/neteinstein.org) (follow that repo's
CLAUDE.md); `store-listing/privacy-policy/en-US.md` here is a copy. The Play Console and the store
listing link to that URL. There is no GitHub Pages copy: do not add one.

- **Whenever a change alters anything the policy describes, update the policy on pedrovicente.pt in
  the same piece of work.** That includes a permission added or removed (manifest or a library's),
  any new network traffic or destination, data stored or backed up, a new SDK, and a feature that
  reads, keeps or sends data. Open a PR in neteinstein/neteinstein.org that edits `wifi-doctor.mdx`
  and bumps its *Last updated* date, update `store-listing/privacy-policy/en-US.md` here to match,
  and link the two PRs. Do not merge an app change that the published policy contradicts.
- Keep the Play Data safety answers in `CI_CD.md` in line with the policy, and tell the user when
  the Play Console form needs to change too.
- Never move or rename the policy URL: the Play Console links to it. If it ever must change, ask the
  user first (neteinstein.org's CLAUDE.md, "Privacy policy URLs").

## Testing and coverage

- Every use case, mapper, repository and ViewModel has unit tests. New logic ships with tests in the
  same PR.
- Prefer fakes from `:core:testing` over mocks. Use `MainDispatcherRule`, `runTest`, Turbine for
  event flows and `collectInBackground(flow)` to keep `WhileSubscribed` state hot. Create ViewModels
  inside the test (or `by lazy`), after the rule has replaced `Dispatchers.Main`.
- Kover's aggregated line coverage must stay **≥ 80 %** (currently ~99 % of the measured code).
  Exclusions are limited to UI, DI wiring, generated code and framework wrappers; never exclude logic
  to make the gate pass. Annotate an unavoidable framework-only class with `@ExcludeFromCoverage`.
- `KoinModulesTest` verifies the dependency graph: keep it passing when adding definitions.

### Screenshot tests

- Every screen has a Roborazzi test in its feature module (`*ScreenshotTest`, extending
  `ScreenshotTest` from `:core:screenshot-testing`). `snapshotLightAndDark(name) { Screen(state) }`
  renders the stateless screen in both themes with a fixed clock (`SCREENSHOT_NOW_MILLIS`) and a
  paused animation clock, so goldens are deterministic. Use `@Config(qualifiers = TABLET)` for the
  expanded layout. Build states from `sampleNetworks()` and the real use cases, not hand-made numbers.
- Goldens live in `feature/<name>/src/test/screenshots/` and are reviewed like code: open the PNGs
  you changed before committing.
- `./gradlew recordRoborazziDebug` re-records, `./gradlew verifyRoborazziDebug` compares (CI runs it).
  When a screen shown in the README changes, refresh its images with `scripts/readme-screenshots.py`
  (crops the goldens into `docs/images/`).
  Time-dependent UI must read the clock through `LocalCurrentTimeMillis`, never directly.

## Lint and formatting

- `./gradlew ktlintFormat` before committing; `ktlintCheck` must pass (Android Studio style, trailing
  commas, max line 140, Compose rules).
- `./gradlew :app:lintDebug` must pass with `abortOnError`. Fix warnings instead of suppressing; if a
  suppression is unavoidable, scope it to the declaration and explain why.
- No new compiler warnings.

## R8 / obfuscation

- Release builds are minified, obfuscated and resource-shrunk. Only add a `-keep` for code reached by
  name at runtime, with a comment explaining what resolves it. Library modules put rules for their
  consumers in `consumer-rules.pro`.
- `./gradlew assembleRelease && ./scripts/verify-obfuscation.sh` must pass for any change touching
  routes, manifest components, serialization or proguard files.

## Commands

```bash
./gradlew ktlintFormat ktlintCheck :app:lintDebug                                     # style + lint
./gradlew testDebugUnitTest :core:model:test :core:domain:test                        # unit tests
./gradlew verifyRoborazziDebug                                                         # screenshots (recordRoborazziDebug to update)
./gradlew testDebugUnitTest :core:model:test :core:domain:test :koverHtmlReport :koverVerify  # coverage
./gradlew assembleDebug                                                                # debug APK
./gradlew assembleRelease && ./scripts/verify-obfuscation.sh                           # R8 release
```

In a sandboxed agent container, run `scripts/setup-android-sdk.sh --maven-mirror` first.

## Git and PRs

- Branch from `main` (or `develop`); PR titles follow Conventional Commits
  (`feat(dashboard): …`, `fix(data): …`), enforced by `pr-title.yml`.
- Fill in the PR template: ticket, description, how to test (including what you could not run).
- Never commit keystores, `local.properties`, `keystore.properties` or service account keys.
