# App-only capture and overlay editor

## Goal

Keep the floating rate calculator usable without sharing banking apps, and let the driver inspect or edit recognized numbers without leaving the current job screen.

## User interaction

- On Android 14 and newer, screen-capture consent uses Android's app picker. The driver selects Bolt, so only that app is shared; the calculator must not force whole-display capture.
- On Android 13 and older, Android cannot isolate one app. Existing compatible whole-screen capture remains the fallback, and the ongoing notification can stop it before opening a banking app.
- A short tap on the floating button always captures and recalculates, including while a previous result is visible.
- When fare and distance values are complete and produce a valid rate, low OCR confidence alone must not force a review screen. Ambiguous fares, missing values, and conflicting OCR values may still require review.
- A long press opens an editable floating panel over the current app. It never launches `CorrectionActivity`.
- The editor uses the last recognized values, recalculates live, and returns to the compact result after Done. If no values have been recognized, long press does not open an empty editor.
- Dragging the button never triggers short-tap or long-press actions.

## Architecture

`ScreenCaptureRequestPolicy` selects user-choice capture for every supported SDK; on Android 14+ that is the single-app picker. `MediaProjection.Callback.onCapturedContentResize` resizes the virtual display and ImageReader to the selected app's real capture dimensions. `OverlayInteractionRouter` keeps the last recognized values and separates short tap from long press. `OverlayGestureDetector` distinguishes taps, long presses, and drags. `CorrectionOverlayController` renders the existing `CorrectionViewModel` in a focusable `TYPE_APPLICATION_OVERLAY` panel and reports confirmed values back to `RateOverlayController`.

The frame source arms its pending request before hiding the floating overlay and keeps the latest clean projection frame. It waits briefly for a fresh frame after hiding; when a single-app projection is static and therefore emits no new frame, it uses a copy of the latest frame. It also ignores blank frames and keeps the same request pending until usable content arrives or the existing 1.5-second timeout expires.

## Privacy and compatibility

All OCR remains on-device. No Accessibility service is added because many banking apps also reject enabled accessibility services. The legacy MediaProjection path remains for Android versions without app-only sharing.
