## Ticket

<!-- Link to the issue / ticket this PR resolves, e.g. "Closes #123". Write "None" for chores. -->

Closes #

## Description

<!-- What does this change do, and why? One or two sentences. -->

### Changes

<!-- Bullet list of the notable changes, grouped by area (model, domain, data, designsystem, ui,
     dashboard, networks, settings, app, build, CI, docs). -->

-

## How to test

<!-- Steps a reviewer can follow on a device or emulator, then what you ran and what it showed.
     State explicitly what you could NOT run and why (e.g. "no device with 6 GHz support"). -->

1.

- [ ] `./gradlew ktlintCheck :app:lintDebug`
- [ ] `./gradlew testDebugUnitTest :core:model:test :core:domain:test verifyRoborazziDebug`
- [ ] `./gradlew testDebugUnitTest :core:model:test :core:domain:test :koverVerify` (coverage ≥ 80%)
- [ ] `./gradlew assembleDebug`
- [ ] Release-affecting changes: `./gradlew assembleRelease && ./scripts/verify-obfuscation.sh`
- [ ] UI changes: checked in light **and** dark theme, edge-to-edge (gesture and 3-button navigation), phone and tablet
- [ ] UI changes: screenshots re-recorded (`./gradlew recordRoborazziDebug`) and the new PNGs reviewed
- [ ] No secrets or keys committed

**Not run, and why:**

## Risk

<!-- What could break (scanning, permissions, throttling, navigation state, R8)? How would we notice and roll back? -->
