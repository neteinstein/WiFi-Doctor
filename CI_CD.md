# CI/CD

The pipeline mirrors the project owner's standard Android pipeline as used by
[Android-Private-DNS-Changer](https://github.com/neteinstein/Android-Private-DNS-Changer): PR checks
in parallel jobs, and signed releases from `main` to GitHub Releases and the Play Console. Where this
project deviates from it, the last section says why.

## Workflows

| Workflow | File | Trigger |
| --- | --- | --- |
| PR Checks | `.github/workflows/pr.yml` | Pull requests into `main` or `develop` (opened, synchronised, reopened) |
| Release | `.github/workflows/release.yml` | Pushes to `main`; manual run |
| PR title | `.github/workflows/pr-title.yml` | Pull requests (opened, edited, updated) |
| Dependabot | `.github/dependabot.yml` | Weekly `gradle` and `github-actions` update PRs |

All workflows use Temurin JDK 21, `actions/setup-java` with the Gradle cache, `gradle/actions/setup-gradle`,
and run Gradle with `--no-daemon --stacktrace`. PR Checks cancels superseded runs of the same PR.

### PR Checks (parallel jobs)

| Job | Command | Artifacts |
| --- | --- | --- |
| `ktlint` | `./gradlew ktlintCheck`, then `./gradlew :app:lintDebug` | `lint-reports` |
| `Compile` | `./gradlew assembleDebug` | `debug-apk` |
| `Minified Release` | `./gradlew assembleRelease` + `./scripts/verify-obfuscation.sh` | `r8-mapping-files` |
| `Unit Tests` | `./gradlew testDebugUnitTest :core:model:test :core:domain:test verifyRoborazziDebug` | `unit-test-results`; results posted on the PR as "🧪 Unit Test Results"; `screenshot-diffs` on failure |
| `Code Coverage` | `./gradlew testDebugUnitTest :core:model:test :core:domain:test :koverXmlReport :koverHtmlReport :koverVerify` | `coverage-reports`; uploaded to Codecov |

- **ktlint** runs on every module and the Gradle scripts, in Android Studio style plus the Compose
  rules (`io.nlopez.compose.rules`); `./gradlew ktlintFormat` fixes most findings. **Android Lint**
  runs once on `:app`, which has `checkDependencies = true`, so it covers every core and feature
  module; `abortOnError` is on.
- **Minified Release** catches broken R8 keep rules before they reach `main` (`assembleDebug`
  never runs R8). The script checks that app classes were renamed, that the manifest components
  (`WifiDoctorApplication`, `MainActivity`) kept their names, and that every Navigation 3 route kept
  the `serializer()` the saved back stack is restored with after process death.
- **Unit Tests** are JVM tests (JUnit 4, kotlinx-coroutines-test, Turbine, fakes from
  `:core:testing`) for the use cases, mappers, repositories, ViewModels, the navigator and the Koin
  graph (`verify()`). `verifyRoborazziDebug` also runs the **screenshot tests**: Robolectric renders
  every screen with Compose (native graphics) in light and dark, on a phone and a tablet, and
  Roborazzi compares each render with the golden PNG checked in under
  `feature/*/src/test/screenshots/`. A mismatch fails the job and uploads `screenshot-diffs`
  (`*_compare.png`: golden, diff, new render). Re-record intended changes with
  `./gradlew recordRoborazziDebug` and commit the PNGs.
- **Code Coverage** is aggregated by Kover at the root over every module, and `koverVerify` fails
  below **80 % line coverage**. UI (`@Composable`), DI wiring, theme/design-system components,
  generated code and the thin `Android*DataSource` wrappers around framework services are excluded
  (`build-logic/convention/src/main/kotlin/CoverageConventionPlugin.kt` and
  `.../buildlogic/Quality.kt`). The Codecov upload never fails the job; set `CODECOV_TOKEN` once the
  repo is added on codecov.io.

### Release

On every push to `main`:

1. Fails fast unless the four signing secrets exist.
2. Runs `ktlintCheck`, Android Lint, the unit tests, the screenshot verification and `koverVerify` again on the exact commit being
   released (a squash or rebase merge lands a commit PR Checks never built).
3. Decodes the keystore and builds the signed `assembleRelease` APK and `bundleRelease` App Bundle,
   with `versionCode` = run number and `versionName` = `1.0.<run number>`.
4. Runs `scripts/verify-obfuscation.sh` again.
5. Creates the GitHub Release `v1.0.<run number>` with `WiFiDoctor_version1_0_<n>.apk`, the `.aab`
   and the R8 `-mapping.txt`, SHA-1s in the notes, plus generated notes.
6. If `ANDROID_PUBLISHER_CREDENTIALS` is set, uploads the bundle to the Play Console with
   `publishReleaseBundle` (Gradle Play Publisher) to the `internal` track, or `PLAY_TRACK`.
   Otherwise it logs a notice and skips.

### Privacy policy

No workflow: the policy is published on the author's site with the other apps' policies, at
https://www.pedrovicente.pt/privacy/wifi-doctor (the page `src/content/pages/privacy/wifi-doctor.mdx`
in [neteinstein/neteinstein.org](https://github.com/neteinstein/neteinstein.org), deployed by that
repository). Google Play requires a privacy policy for apps that request location; that URL goes into
the Play Console (*App content → Privacy policy*) and the store listing.
`store-listing/privacy-policy/en-US.md` is a copy kept in sync with it.

### PR title

Rejects titles that are not Conventional Commits (`type(scope): subject`, with type one of feat,
fix, docs, style, refactor, perf, test, build, ci, chore or revert).

## Secrets and variables

| Name | Kind | Used by | Purpose |
| --- | --- | --- | --- |
| `KEYSTORE_BASE64` | secret | Release | Upload keystore (`.jks`/`.keystore`), base64-encoded: `base64 -w0 release.keystore` |
| `KEYSTORE_PASSWORD` | secret | Release | Keystore password |
| `KEY_ALIAS` | secret | Release | Key alias |
| `KEY_PASSWORD` | secret | Release | Key password |
| `ANDROID_PUBLISHER_CREDENTIALS` | secret, optional | Release | The JSON of a Play Console service account key with release permission for this app, pasted into the secret as is (not a file path). `scripts/play-credentials.py` also accepts it base64-encoded, quoted or with a BOM, validates it and writes it to a temporary file for the publish step |
| `PLAY_TRACK` | variable, optional | Release | Play track to publish to (default `internal`) |
| `CODECOV_TOKEN` | secret, optional | PR Checks | Codecov upload token |

Until the four signing secrets are set, **Release fails on every push to `main`** at its first
step. PR Checks need no secrets: the minified build falls back to debug signing.

`app/build.gradle.kts` reads `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`,
`APP_VERSION_CODE`, `APP_VERSION_NAME`, `PLAY_TRACK` and `PLAY_SERVICE_ACCOUNT_FILE` from the
environment the workflow sets, falling back to debug signing and `1` / `1.0.0` locally.

### Creating the upload keystore

```sh
keytool -genkeypair -v -keystore release.keystore -alias upload \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.keystore   # paste into KEYSTORE_BASE64
```

Keep `release.keystore` and its passwords somewhere safe outside the repository (`*.keystore` and
`*.jks` are git-ignored).

## Play Console

The Play Developer API can only update an app that already has one release, so the **first
upload is manual**: download the `.aab` from the GitHub Release and upload it under Play Console →
the app → Testing or Production → Create release. Every release after that is automated by
`publishReleaseBundle`.

The listing itself (title, descriptions, release notes, icon, feature graphic, phone and tablet
screenshots) and the *App content* answers are in [`store-listing/`](store-listing/README.md); CI
does not upload them, so paste and upload them by hand. `store-listing/data-safety.md` maps the
Data safety form and `store-listing/testing-instructions.md` the App access answer and a pre-release
checklist for the internal track.

For the *App content* declarations: the app collects no data. Its network use is the dashboard ping (a
zero-filled ICMP echo, or a bare TCP connect, to the router and `1.1.1.1`), while the devices screen
is open, device discovery on the local Wi-Fi subnet only (connection probes, mDNS, SSDP, NetBIOS and
reverse DNS through the router), and, only when the user logs in on the opt-in "Your router" screen,
the router's admin login and status pages, sent to the Wi-Fi gateway (or a typed address inside the
Wi-Fi subnet) and nowhere else. None of it carries user data to the developer or a third party; what
devices and the router answer (and what the Bluetooth tracker hears) stays in memory on the phone, and
a router login the user asks to remember is stored encrypted with an Android Keystore key and excluded
from backups, so the Data safety form is "no data collected or shared". The signal meter, interference
check, scan log and site survey keep their readings in memory only, and the site survey's floor plan
picture, chosen through the system photo picker, is only displayed. App access stays "all
functionality available without special access": the router login is for the user's own router, not
an account in the app (see `store-listing/testing-instructions.md`). Precise location is requested on
every Android version because Android only returns
Wi-Fi scan results to apps that hold it; `NEARBY_WIFI_DEVICES` and `BLUETOOTH_SCAN` are only asked for
from the signal tracker. The app never reads the location itself.

**`MalformedJsonException ... line 1 column 1`** means the secret's value was not plain JSON (a
byte-order mark, quotes or base64 from the paste). The "Prepare Play publisher credentials" step
normalises those and fails with a description of the value's shape (never its content) when it
is not a service account key at all; re-create the secret from the downloaded key file if so.

**Troubleshooting a `403 PERMISSION_DENIED` from `publishReleaseBundle`:** the failing call is the
first `POST .../applications/org.neteinstein.wifidoctor/edits`, so the cause is the service
account's standing, not this repo. Check, in order: (1) the service account (`client_email` in the
JSON) is invited under Play Console → Users and permissions with access to this app and release
permission; (2) a first release was uploaded manually; (3) the Google Play Android Developer API is
enabled on the key's Google Cloud project; (4) new permissions can take a few hours to propagate,
so re-run later.

## Obfuscation and shrinking

`release` is minified, obfuscated and resource-shrunk (`isMinifyEnabled`, `isShrinkResources`,
`android.enableR8.fullMode=true`), and repackages every obfuscated class into the root package.
`app/proguard-rules.pro` keeps almost nothing: only add a `-keep` for something reached **by name at
runtime**, with a comment saying what resolves it (today: the `@Serializable` navigation routes).
Library modules put rules their consumers need in their own `consumer-rules.pro`. Manifest
components are kept by AGP; Compose, Koin, Navigation 3, DataStore, kotlinx.serialization and
coroutines ship their own rules. Traces keep line numbers (`-keepattributes SourceFile,LineNumberTable`)
and are decoded with the release's `mapping.txt` (`retrace mapping.txt trace.txt`).

## Running the checks locally

The same Gradle commands work locally. In sandboxed agent containers, first run
`scripts/setup-android-sdk.sh --maven-mirror`: it installs the Android SDK and a Gradle init script
that routes Maven Central through Google's mirror, because Maven Central intermittently answers
404/429 there.

## Deviations from the reference pipeline

| Reference | Here | Why |
| --- | --- | --- |
| Single `:app` module | Multi-module (`:app`, `:core:*`, `:feature:*`) | Clean architecture, one module per feature. Unit tests run `testDebugUnitTest` in every Android module plus `test` in the pure Kotlin `:core:model` and `:core:domain`. |
| Kover on `:app` (`koverVerifyDebug`) | Kover aggregated at the root (`:koverVerify`) | Coverage has to span every module; the filters and the 80 % gate live in the `wifidoctor.coverage` convention plugin. |
| Roborazzi screenshot tests in `:app` | Roborazzi in every feature module (applied by the `wifidoctor.android.feature` convention), with shared helpers in `:core:screenshot-testing` | Each feature owns its screens and goldens; the shared base class fixes the clock, theme, device qualifiers and animation timing so renders are deterministic. |
| `verify-obfuscation.sh` checks manifest components and classes instantiated by name | Checks manifest components and the route serializers | Those are what this app resolves at runtime. |
| Release re-runs ktlint, Lint and tests | Also re-runs `koverVerify` | The coverage gate applies to the released commit too. |
