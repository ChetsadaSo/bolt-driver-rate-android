# Bolt Driver Rate Android Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build an installable Android utility that lets a Bolt driver tap a floating button and see net fare divided by pickup plus trip kilometres.

**Architecture:** A standalone Kotlin Android app keeps calculation and OCR interpretation as pure tested code. A foreground MediaProjection service captures a frame, a bundled ML Kit adapter returns positioned text elements, a Bolt profile selects fare and route values conservatively, and a restricted `WindowManager` overlay displays the result. The setup screen is Jetpack Compose; captured frames and OCR output are never persisted.

**Tech Stack:** Kotlin 2.1, Gradle/AGP 8.7.3, Android SDK 36 (min SDK 28), Jetpack Compose, coroutines, bundled ML Kit Text Recognition 16.0.1, JUnit 4, AndroidX Test.

**Spec:** `docs/superpowers/specs/2026-12-15-driver-baht-per-km-design.md`

## Global Constraints

- New standalone project at `bolt-rate-android`; do not modify `jnplay-android` or other workspace projects.
- Application ID `com.chetsada.boltrate`; Thai app name `เรทคนขับ`.
- Android 9/API 28 minimum; compile/target SDK 36; Java 17 bytecode.
- Release APK supports `arm64-v8a` and `armeabi-v7a`; bundled OCR cannot require Google Play Services at runtime.
- No network, storage, location, Accessibility Service, account, analytics, screenshot persistence, or automatic ride actions.
- First APK verifies Bolt only; Grab remains an unclaimed profile extension point.
- A rate is `net fare / (pickup km + trip km)`, rounded half-up to two decimals.
- MediaProjection consent is per capture session; Android 14+ tokens are never reused to create multiple virtual displays.

## Review Focus

- A promotional `+฿322.64` beside `฿872.45` must not become the fare; Task 2 pins this with a competing-currency test.
- A map bubble repeating `73 km` must not be added to the two card distances; Task 2 pins this with region and duplicate tests.
- Two similarly plausible offer groups must produce `NeedsReview`, never a confident number; Task 2 pins ambiguity handling.
- Projection revocation or an already-used Android 14 token must stop capture and request fresh consent; Task 5 pins the coordinator state transition.
- Overlay drag attempts toward Reject/Accept controls must clamp to the safe side rail; Task 4 pins boundary geometry.

---

### Task 1: Project scaffold and rate calculation

**Files:**
- Create: `bolt-rate-android/settings.gradle.kts`
- Create: `bolt-rate-android/build.gradle.kts`
- Create: `bolt-rate-android/gradle.properties`
- Create: `bolt-rate-android/gradle/libs.versions.toml`
- Create: `bolt-rate-android/app/build.gradle.kts`
- Create: `bolt-rate-android/app/src/main/AndroidManifest.xml`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/domain/OfferValues.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/domain/RateCalculator.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/domain/RateCalculatorTest.kt`

**Interfaces:**
- Produces: `OfferValues(fare: BigDecimal, pickupKm: BigDecimal?, tripKm: BigDecimal?, explicitTotalKm: BigDecimal?)`.
- Produces: `RateResult(totalKm: BigDecimal, bahtPerKm: BigDecimal)` and `RateCalculator.calculate(values: OfferValues): Result<RateResult>`.

- [ ] Write `RateCalculatorTest` for all three approved examples: 5.75, 6.78, and 11.74 baht/km; explicit total precedence; zero/negative/missing values; half-up rounding.
- [ ] Run `./gradlew :app:testDebugUnitTest --tests '*RateCalculatorTest'`; expect failure because production classes do not exist.
- [ ] Add the Gradle Android project plus the minimal domain types and calculator.
- [ ] Re-run the focused test; expect all calculator cases to pass.
- [ ] Commit only the Task 1 files with message `feat: scaffold Bolt rate calculator`.

### Task 2: Conservative Bolt OCR interpretation

**Files:**
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/OcrElement.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/NumericNormalizer.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/OfferRecognition.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/OfferProfile.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/BoltOfferProfile.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/recognition/NumericNormalizerTest.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/recognition/BoltOfferProfileTest.kt`

**Interfaces:**
- Consumes: `OfferValues` from Task 1.
- Produces: `OcrElement(text: String, bounds: NormalizedRect, confidence: Float)` and `OfferRecognition` sealed results `Recognized(values, confidence)`, `NeedsReview(suggestion, reason)`, `NotFound(reason)`.
- Produces: `OfferProfile.recognize(elements: List<OcrElement>): OfferRecognition` implemented by `BoltOfferProfile`.

- [ ] Write normalisation tests for currency marks, thousands separators, integers/decimals, whitespace, OCR-confused markers, and invalid numbers.
- [ ] Run the normaliser tests; expect missing-class failures.
- [ ] Implement `NumericNormalizer` and its data types; re-run until normalisation tests pass.
- [ ] Write Bolt profile tests representing all three supplied layouts using positioned OCR elements, including bonus currency, map duplicates, light/dark cards, ambiguous groups, missing fare, and unsupported Thai-only numeric fields.
- [ ] Run `BoltOfferProfileTest`; expect failure because the profile does not exist.
- [ ] Implement region grouping, candidate scoring, duplicate rejection, and conservative confidence outcomes in `BoltOfferProfile`.
- [ ] Run all Task 2 and Task 1 unit tests; expect pass.
- [ ] Commit Task 2 files with message `feat: parse Bolt offer values`.

### Task 3: Thai setup screen and session settings

**Files:**
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/MainActivity.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/setup/SetupViewModel.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/setup/PermissionState.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/settings/AppSettings.kt`
- Create: `bolt-rate-android/app/src/main/res/values/strings.xml`
- Create: `bolt-rate-android/app/src/main/res/values-th/strings.xml`
- Create: `bolt-rate-android/app/src/main/res/values/themes.xml`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/setup/SetupViewModelTest.kt`

**Interfaces:**
- Produces: `SetupViewModel` state containing overlay permission, capture state, button size, result duration, and start/stop intents.
- Produces: `AppSettings` backed by private SharedPreferences for button size, duration, and overlay position only.

- [ ] Write view-model tests for missing overlay permission, ready-to-request-capture, running, stopped, and projection-revoked states.
- [ ] Run the focused tests; expect missing-class failures.
- [ ] Implement settings, state model, and view model with injectable permission/session gateways.
- [ ] Re-run focused tests; expect pass.
- [ ] Implement the Thai-first Compose screen with permission explanation, start/stop, button size, duration, reset-position, privacy notice, and safe-use notice.
- [ ] Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`; expect build and tests to pass.
- [ ] Commit Task 3 files with message `feat: add setup and settings screen`.

### Task 4: Safe floating overlay

**Files:**
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/overlay/SafeRail.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/overlay/OverlayState.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/overlay/RateOverlayController.kt`
- Create: `bolt-rate-android/app/src/main/res/drawable/overlay_button.xml`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/overlay/SafeRailTest.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/overlay/OverlayStateTest.kt`

**Interfaces:**
- Produces: `SafeRail.clamp(point, displayBounds, overlaySize): Point`.
- Produces: `RateOverlayController.showIdle()`, `hideForCapture(onHidden)`, `showAnalysing()`, `showResult(RateResult, OfferValues)`, `showError(message)`, and `remove()`.
- Produces: overlay tap callback `onAnalyzeRequested` consumed by Task 5.

- [ ] Write geometry tests for left/right snapping, top/bottom exclusion, rotation, small displays, and drag attempts over action zones.
- [ ] Write state tests for idle → hidden → analysing → result/error → idle and result auto-collapse.
- [ ] Run both overlay tests; expect missing-class failures.
- [ ] Implement pure rail/state logic and re-run tests until green.
- [ ] Implement the `WindowManager` overlay with drag, tap, compact result, four-second default collapse, and correction launch intent.
- [ ] Assemble debug and run unit tests; expect pass.
- [ ] Commit Task 4 files with message `feat: add safe floating rate overlay`.

### Task 5: MediaProjection capture and bundled OCR

**Files:**
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/capture/CaptureSessionState.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/capture/CaptureSessionCoordinator.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/capture/CaptureForegroundService.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/capture/ProjectionFrameSource.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/MlKitOcrEngine.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/recognition/OfferRecognizer.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/capture/CaptureSessionCoordinatorTest.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/recognition/OfferRecognizerTest.kt`

**Interfaces:**
- Consumes: overlay callbacks from Task 4 and recognition/calculation interfaces from Tasks 1–2.
- Produces: `ProjectionFrameSource.captureNextFrame(): Bitmap?` within one active virtual display session.
- Produces: `MlKitOcrEngine.recognize(bitmap: Bitmap): List<OcrElement>`.
- Produces: `OfferRecognizer.analyze(elements): AnalysisResult` combining profile selection and calculation.

- [ ] Write coordinator tests for consent accepted/denied, active capture, one virtual display per token, projection callback revocation, blank frame, and stop notification action.
- [ ] Write recognizer tests for confident Bolt result, ambiguous result, missing fields, and calculator failure propagation.
- [ ] Run the focused tests; expect missing-class failures.
- [ ] Implement the pure coordinator and recognition orchestration; re-run focused tests until green.
- [ ] Implement MediaProjection foreground service, notification channel/actions, ImageReader frame capture, rotation/resize callback handling, and immediate bitmap/frame release.
- [ ] Implement bundled ML Kit adapter using `com.google.mlkit:text-recognition:16.0.1` and convert bounding boxes to normalised coordinates without retaining recognised text.
- [ ] Wire overlay tap to hide, capture one current frame, OCR, parse, calculate, display, and discard; never create a second virtual display from the same Android 14+ token.
- [ ] Run unit tests and assemble debug; expect pass with no manifest merger or foreground-service permission errors.
- [ ] Commit Task 5 files with message `feat: capture and analyze Bolt offers`.

### Task 6: Correction UI, end-to-end hardening, and APK

**Files:**
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/correction/CorrectionActivity.kt`
- Create: `bolt-rate-android/app/src/main/java/com/chetsada/boltrate/correction/CorrectionViewModel.kt`
- Test: `bolt-rate-android/app/src/test/java/com/chetsada/boltrate/correction/CorrectionViewModelTest.kt`
- Create: `bolt-rate-android/README.md`
- Modify: `bolt-rate-android/app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `OfferValues` and `RateCalculator` from Task 1.
- Produces: correction flow where pickup/trip are editable for summed totals and explicit total is editable/authoritative when supplied.

- [ ] Write correction tests for summed-total edits, explicit-total edits, invalid/zero input, decimal formatting, and recalculation.
- [ ] Run focused tests; expect missing-class failures.
- [ ] Implement correction view model and compact Thai Compose activity; re-run tests until green.
- [ ] Add manifest declarations for overlay, foreground service, Android 13+ notifications, media-projection service type, exported components, and launch activity; confirm no network/storage/location/accessibility permissions exist.
- [ ] Add README installation, permission, privacy, Android 9+, Bolt-first scope, OEM troubleshooting, and known secure-window limitation.
- [ ] Run `./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`; expect all tasks successful.
- [ ] Inspect the merged manifest and APK permissions; expect only overlay, foreground-service/media-projection, notification, and required platform permissions.
- [ ] Copy the generated debug APK to `bolt-rate-android/dist/bolt-rate-debug.apk`, generate SHA-256, and record it in `bolt-rate-android/dist/SHA256SUMS.txt`.
- [ ] Commit Task 6 files with message `build: package Bolt driver rate APK`.

