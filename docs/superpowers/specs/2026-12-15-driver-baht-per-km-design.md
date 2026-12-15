# Driver Baht-per-Kilometre Android App — Design

## Intent and why

Build a small Android utility for ride-hailing drivers who need to decide quickly whether a job is worthwhile. Grab and Bolt show fare and route distances but do not consistently show the driver's effective baht per kilometre. The utility will place a small floating button over the driver app. One tap captures the visible offer, reads the numbers on-device, and shows:

`net fare / (distance to pickup + passenger-trip distance)`

The result is decision support only. It must never accept, reject, or otherwise interact with an offer on the driver's behalf.

## Goals

- Calculate the effective baht/km before the driver accepts a job.
- Include both the distance to pickup and the passenger-trip distance.
- Prefer an explicit total distance when the offer clearly provides one; otherwise sum the two route distances.
- Return a readable result within roughly two seconds of tapping the floating button on a typical supported phone.
- Work with light and dark offer screens and tolerate banners, map labels, duplicated map distance labels, bonuses, and decimal separators.
- Keep screenshots and OCR fully on the phone. Do not save captured frames or require an account, server, analytics SDK, or network connection.
- Allow the driver to inspect and correct extracted values when OCR confidence is insufficient or the result looks wrong.
- Structure recognition as per-app profiles plus a conservative generic fallback so Grab and Bolt layouts can evolve independently.

## Non-goals for the first release

- Claiming verified Grab support before representative Grab fixtures are available. The architecture includes a Grab profile boundary, but the first APK is verified for Bolt.
- Automatically accepting or rejecting jobs.
- Continuous automatic reading of every screen or use of Android Accessibility Service.
- Estimating fuel, toll, time, deadhead after drop-off, or profit after expenses.
- Keeping trip history, synchronising data, or uploading screenshots.
- Reading customer names or addresses; those fields are irrelevant and must not be retained.
- Publishing to Google Play as part of the initial build. The first deliverable is an installable, locally testable APK.

## Anti-goals

- Do not display a plausible-looking number when extraction is ambiguous.
- Do not let the overlay cover the driver app's Accept or Reject controls.
- Do not capture continuously when the driver has not started an analysis session.
- Do not rely on hard-coded screen pixels for one phone resolution.
- Do not parse the first currency or kilometre value blindly; banners and the map contain competing values.

## User experience

### First run

1. The app explains, in Thai, that it needs permission to draw over other apps and permission to capture the screen.
2. The user grants overlay permission.
3. The user taps **Start floating button** and approves Android's screen-capture prompt.
4. A foreground-service notification remains visible while capture is available. It includes a **Stop** action.

### Analysing an offer

1. The driver opens a Grab or Bolt offer.
2. The floating circular button shows `฿/km` and can be dragged within a safe side rail. It snaps to the left or right edge but is clamped away from the upper reject area and lower accept area.
3. The driver taps it once.
4. The overlay hides for the capture frame, then OCR runs locally.
5. On success the overlay expands for about four seconds, for example: `11.74 ฿/km`. A second line may show `฿872.45 / 74.3 km` so the driver can sanity-check the result.
6. Tapping the expanded result opens a compact correction sheet with Fare, Pickup km, Trip km, Total km, and the recalculated rate. When total distance came from pickup plus trip, Total is read-only and those two inputs are editable. When a verified explicit total was used, Total is editable and authoritative. The sheet never places an action over the source app's Accept button.
7. The result collapses back to the draggable button automatically.

### Failure and ambiguity

- If there is no coherent fare/distance group, show `อ่านข้อมูลไม่ครบ` rather than a calculated rate.
- If one candidate is weak or two candidates are similarly likely, show `กรุณาตรวจสอบ` and open the correction sheet.
- If screen capture is no longer authorised, take the user back to the capture-consent flow.
- If the protected source app returns a blank frame, explain that the screen cannot be captured rather than retrying indefinitely.

## Calculation rules

All internal calculations use decimal values and the displayed result rounds to two decimal places with normal half-up rounding.

1. Parse the displayed net fare, not a bonus badge, surge badge, or map label.
2. If the offer explicitly labels a total route distance that is known for that app profile to include pickup and trip distance, use that total.
3. Otherwise calculate `total distance = pickup distance + trip distance`.
4. Calculate `rate = net fare / total distance`.
5. Reject zero, negative, non-finite, or implausible values instead of displaying them.

Expected results for the three supplied Bolt screenshots:

| Screenshot | Net fare | Pickup | Trip | Total | Result |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 | ฿1,520.20 | 0.5 km | 264.1 km | 264.6 km | 5.75 ฿/km |
| 2 | ฿953.63 | 5.4 km | 135.2 km | 140.6 km | 6.78 ฿/km |
| 3 | ฿872.45 | 1.3 km | 73.0 km | 74.3 km | 11.74 ฿/km |

The `+฿322.64` banner in screenshot 3 is specifically not the fare. The `264.1 km`, `135.2 km`, and `73 km` map bubbles duplicate the trip distance and must not be added again.

The latest copies of the source fixtures currently live at:

- `.codex-attachments/9613296e-5817-4c68-a72c-52da4cce8f9b/0e40057e-9899-4940-9174-96a398a58aed/1000003661.jpg`
- `.codex-attachments/9613296e-5817-4c68-a72c-52da4cce8f9b/7c495427-2b30-454b-8c8f-228558452d95/1000003662.jpg`
- `.codex-attachments/9613296e-5817-4c68-a72c-52da4cce8f9b/fd6141df-bd92-4f21-9ea7-491bdf8e7361/1000003663.jpg`

They cover Basic, Wait and Save, and Priority-style Bolt offers at approximately 591–597 × 1280 pixels. The user identifies them as Android Bolt examples. Some visible system chrome resembles iPhone conventions, so the recogniser must continue to use relative relationships rather than rely on status-bar type or exact screen geometry.

## Recognition design

- Use the bundled, on-device ML Kit Text Recognition API. No image or recognised text leaves the device.
- Analyse OCR text blocks together with their bounding boxes, order, size, and neighbourhood rather than plain text alone.
- Detect an offer-card region as a coherent lower-screen group containing a dominant currency value and route rows. Do not assume exact pixels; use screen-relative geometry and relationships between elements.
- Fare candidates are scored by currency marker, font/bounding-box prominence, expected card location, and nearby numeric structure. Small promotional currency badges receive a penalty. Correctness must not depend on recognising Thai wording such as `ยอดสุทธิ`.
- Distance candidates are rows containing a decimal/integer number followed by `km`, `กม.`, or common OCR variants. App profiles determine which row is pickup, trip, or a verified total.
- Duplicate distance values outside the offer-card region are discarded.
- Normalise Arabic digits, commas, decimal points, narrow spaces, OCR-confused currency markers, and case before parsing. The initial recogniser uses geometry plus Arabic-digit values and Latin `km`, because the selected bundled ML Kit recogniser does not provide a Thai-script model. A layout that expresses essential numeric fields only in Thai script is unsupported until another fully offline recogniser is deliberately added.
- Recognition returns typed candidates plus confidence and evidence. The calculation layer only accepts a result when the selected fare and distance group exceeds conservative confidence thresholds.
- Keep Grab and Bolt recognition rules behind separate profile interfaces. A generic geometric profile may provide a correction-sheet suggestion but must not silently claim full support for an unverified layout.
- Run all applicable recognition profiles against the same OCR result. Select a profile only when it wins by a clear confidence margin; otherwise request user confirmation. Do not infer the foreground package through Accessibility Service.

## Android architecture

- Kotlin Android app using Jetpack Compose for the setup/settings activity and correction UI.
- A foreground service owns the MediaProjection session and the overlay lifecycle.
- `WindowManager` renders the draggable overlay using `TYPE_APPLICATION_OVERLAY`.
- The overlay defaults to the middle-left rail. Dragging is restricted to side rails covering approximately the middle half of the display; profile-defined exclusion zones can narrow this further. Expanded results open inward from the rail and never downward over the offer action area.
- MediaProjection captures frames into an `ImageReader`. Capture begins only after the user starts a session; frames are discarded immediately after analysis.
- Modules/layers:
  - capture and overlay lifecycle
  - OCR adapter
  - app-specific offer recognisers
  - pure value parsing, candidate scoring, and rate calculation
  - settings and correction UI
- Target the latest stable Android SDK and support Android 9.0/API 28 and later. This follows Bolt's published driver-phone requirement rather than attempting to maintain a model-name allowlist. Handle the different MediaProjection foreground-service and consent requirements across Android versions explicitly.
- Release builds support common physical-phone ABIs used by Bolt (`arm64-v8a` and `armeabi-v7a`) and all normal phone densities/aspect ratios. Emulator ABIs may be included in debug builds only.
- Do not require Google Play Services at runtime for OCR; use the bundled on-device recogniser so compatible Huawei and other non-GMS phones are not excluded solely for lacking GMS.
- Thai is the primary UI language. Keep strings in Android resources so English can be added without changing code.

## Settings

The first release keeps settings deliberately small:

- Start/stop floating button.
- Floating-button size: small, medium, large.
- Result display duration: three, four, or six seconds.
- Reset floating-button position.

Profitability colour thresholds are deferred. The first release shows the measured rate neutrally so it does not imply that a universal rate is profitable for every vehicle or route.

## Permissions, privacy, and safety

- `SYSTEM_ALERT_WINDOW` is required for the floating button.
- MediaProjection consent is requested through the Android system flow; the app must respect OS versions that require fresh consent for a new session.
- The capture service uses the required media-projection foreground-service type and persistent notification.
- No Accessibility Service, root access, VPN, remote server, account, or storage permission.
- Do not save screenshots, customer data, addresses, OCR text, or results by default.
- The app must make stopping capture obvious from both the main screen and notification.
- The user remains responsible for safe use while driving; setup and corrections should be performed while stationary.
- First-run diagnostics explain OEM-specific overlay, notification, and battery-management settings when the foreground service or floating button cannot remain active. The app must not ask users to disable protections pre-emptively when the device works normally.

## Verification strategy

- Unit tests for numeric normalisation, fare selection, distance selection, duplicate rejection, rounding, invalid inputs, and calculation.
- Bolt fixture tests against the three supplied screenshots with the exact expected values above.
- Additional fixture sets for dark/light themes, banners, whole-number distances, thousands separators, Thai/English labels, different aspect ratios, and OCR mistakes.
- Device/instrumentation tests for overlay drag/collapse, capture permission, service restart/stop, orientation changes, and Android foreground-service behaviour.
- Manual checks cover Android 9, one middle Android release, and the current Android release, with representative devices or device-lab coverage from Samsung, Xiaomi/Redmi, Oppo/Realme/OnePlus, Vivo, Pixel, and Huawei where available.
- Bolt support is considered verified only after these representative offer screenshots pass fixtures and a real-device Android check.
- Measure performance from button tap until the result becomes visible. The planning reference is a 1080p, 6 GB RAM, mid-range Android device; target a warm-run p95 of two seconds, while slower devices may display an immediate analysing state and finish later.

## Approaches considered

1. **Share/import a screenshot.** Lowest permission burden and easiest to publish, but too slow for expiring driver offers.
2. **Tap a floating button backed by MediaProjection — selected.** Gives the driver explicit control, requires only one tap per offer, avoids Accessibility Service, and keeps processing local. It requires overlay and capture consent plus an active foreground service.
3. **Continuously read the screen through Accessibility Service.** Potentially fastest but invasive, fragile, harder to distribute compliantly, and unnecessary for a manually requested calculation.

The user selected approach 2.

## Constraints and dependencies

- Source-app layouts can change without notice, so recognisers must fail conservatively and be fixture-driven.
- Some apps or devices may block screenshots with secure-window protection; this cannot be bypassed and must be reported clearly.
- The provided fixtures cover Bolt offers. Representative uncropped Android Grab screenshots are still required to tune and verify the Grab profile before Grab support can be called complete.
- The first APK therefore targets and verifies Bolt. Grab is added as a separately tested profile when screenshots become available; this should not require changing capture, overlay, calculation, or correction components.
- “All Bolt-supported Android phones” means Android 9.0+ phones on which Bolt Driver, `TYPE_APPLICATION_OVERLAY`, and MediaProjection all work. No fixed model list can guarantee compatibility because Bolt eligibility, OEM firmware, enterprise policies, and secure-window behaviour can change independently. Unsupported capability is detected and explained instead of failing silently.
- The initial project should be created as a new standalone directory in the workspace so it does not modify the unrelated existing Android project.

## Builder decisions left open

- Exact project and package names, provided they are clear and do not conflict with existing workspace apps.
- Dependency versions and Gradle catalogue layout.
- Exact confidence thresholds after measuring OCR output on fixtures.
- Internal class/file organisation within the architecture above.
- Visual styling beyond a high-contrast, compact, Thai-first overlay that stays away from offer actions.
