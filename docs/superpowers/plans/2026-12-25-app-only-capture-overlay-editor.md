# App-only Capture and Overlay Editor Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Share only Bolt where Android supports it, make short tap always recalculate, and show the number editor as an in-place overlay on long press.

**Architecture:** Keep the proven OCR pipeline and change only capture scope and overlay interaction. Add pure interaction components for testable gesture routing, then render the existing correction model in a WindowManager overlay.

**Tech Stack:** Kotlin, Android MediaProjection, WindowManager overlays, JUnit 4, Jetpack Compose for setup only.

**Spec:** `docs/superpowers/specs/2026-12-25-app-only-capture-overlay-editor.md`

## Global Constraints

- Keep `minSdk = 28` and `targetSdk = 36`.
- Do not add Accessibility service permissions.
- Short tap always recalculates; long press alone opens the editor.
- Complete valid Bolt values display a rate even when OCR confidence is low.
- Preserve on-device-only OCR and the existing legacy capture fallback.

## Review Focus

- Android 14+ must request user-choice capture, not force the whole display.
- A stored result must not turn a short tap into an edit action.
- A drag must cancel both short-tap and long-press actions.
- The editor must not open before a successful or reviewable recognition result exists.
- Closing the editor after valid changes must show the recalculated compact result.

---

### Task 1: App-only capture policy

**Files:**
- Modify: `app/src/main/java/com/chetsada/boltrate/capture/ScreenCaptureRequestPolicy.kt`
- Modify: `app/src/main/java/com/chetsada/boltrate/capture/ProjectionFrameSource.kt`
- Modify: `app/src/main/java/com/chetsada/boltrate/capture/CaptureForegroundService.kt`
- Modify: `app/src/test/java/com/chetsada/boltrate/capture/ScreenCaptureRequestPolicyTest.kt`
- Create: `app/src/test/java/com/chetsada/boltrate/capture/CaptureSurfaceSizeTest.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-th/strings.xml`

**Interfaces:**
- Produces: `ScreenCaptureRequestPolicy.scopeForSdk(Int): CaptureScope` returning `USER_CHOICE` on SDK 28–36.
- Produces: `CaptureSurfaceSize.update(Int, Int)` so app-only resize callbacks replace whole-display dimensions and reject invalid sizes.
- Produces: `PendingFrameRequest.deliverIfUsable` so an initial blank app-sharing frame does not consume the request.
- Produces: `CaptureStartSequence.start` that arms frame delivery before invoking `hideOverlay`.
- Produces: `LatestFrameStore<Bitmap>` so static single-app projections can fall back to the latest clean frame without transferring ownership of the cached bitmap.

- [ ] Write the failing SDK 34/36 assertions and run `ScreenCaptureRequestPolicyTest` to see the old whole-display policy fail.
- [ ] Write a failing surface-size test proving valid app dimensions replace display dimensions and invalid/duplicate callbacks are ignored.
- [ ] Write a failing pending-frame test proving a blank frame is skipped and the following content frame is delivered.
- [ ] Change the capture-sequence test to require frame arming before overlay hiding, then wire the frame source's `onArmed` callback.
- [ ] Write a failing latest-frame store test for replacement, copying, and cleanup; use it after a short fresh-frame wait.
- [ ] Change the policy to user choice, wire captured-content resize into the frame source, and update copy to tell the driver to select Bolt only.
- [ ] Run the focused test and commit.

### Task 2: Tap, long-press, and drag routing

**Files:**
- Create: `app/src/main/java/com/chetsada/boltrate/overlay/OverlayInteraction.kt`
- Create: `app/src/test/java/com/chetsada/boltrate/overlay/OverlayInteractionTest.kt`

**Interfaces:**
- Produces: `OverlayGestureDetector` with `onDown`, `onMove`, `onLongPress`, and `onUp`.
- Produces: `OverlayInteractionRouter` with `remember`, `onShortTap`, and `onLongPress`.

- [ ] Write failing tests proving short tap recalculates with stored values, long press edits only with stored values, and drag produces no action.
- [ ] Implement the minimal pure Kotlin components.
- [ ] Run the focused tests and commit.

### Task 3: Complete low-confidence offers

**Files:**
- Modify: `app/src/main/java/com/chetsada/boltrate/recognition/BoltOfferProfile.kt`
- Modify: `app/src/test/java/com/chetsada/boltrate/recognition/BoltOfferProfileTest.kt`

**Interfaces:**
- Produces: a complete coherent Bolt group as `OfferRecognition.Recognized`, while preserving review for ambiguity or uncertain currency markers.

- [ ] Change the low-confidence regression test to require the exact parsed fare and distances as a recognized result, then run it red.
- [ ] Remove low confidence as a standalone review reason for complete coherent values.
- [ ] Run the focused recognition tests and commit.

### Task 4: In-place correction overlay

**Files:**
- Create: `app/src/main/java/com/chetsada/boltrate/correction/CorrectionOverlayController.kt`
- Modify: `app/src/main/java/com/chetsada/boltrate/overlay/RateOverlayController.kt`
- Modify: `app/src/main/java/com/chetsada/boltrate/capture/CaptureForegroundService.kt`
- Modify: `app/src/main/java/com/chetsada/boltrate/overlay/OverlayState.kt`
- Modify: `app/src/test/java/com/chetsada/boltrate/overlay/OverlayStateTest.kt`

**Interfaces:**
- Consumes: `CorrectionViewModel`, `OverlayGestureDetector`, and `OverlayInteractionRouter`.
- Produces: `CorrectionOverlayController.show(OfferValues, (OfferValues) -> Unit)` and `dismiss()`.

- [ ] Add a failing state-machine assertion for correction mode.
- [ ] Implement the focusable editor overlay with fare, pickup/trip or total, live rate, and Done.
- [ ] Wire short tap to capture and long press to the editor; remove Activity launching from the service path.
- [ ] Run focused tests and commit.

### Task 5: Release verification

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: `dist/update.json`
- Modify: `dist/SHA256SUMS.txt`

- [ ] Bump to the next version and run clean unit tests, lint, and APK assembly.
- [ ] Manually verify short tap, long press editor, drag, and app-only capture on the emulator.
- [ ] Build the release assets, verify SHA-256 and APK metadata, push, publish, and re-download the public assets for byte comparison.
