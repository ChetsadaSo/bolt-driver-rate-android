# Bolt Rate Android design system

## Product intent

Bolt Rate is a fast decision tool for drivers. Every screen must prioritize quick reading, one-handed use, and clear recovery when OCR is uncertain. Decoration is secondary to legibility.

## Visual direction

- Style: restrained, high-contrast, route-map inspired.
- Base background: `#0B1220`.
- Surface: `#151F32`; raised surface: `#1C2940`.
- Primary action / route blue: `#3B82F6`.
- Success: `#34D399`; warning: `#FBBF24`; error: `#F87171`.
- Primary text: `#F8FAFC`; secondary text: `#B8C4D6`; outline: `#334155`.
- Editor panel: `#F8FAFC`; editor field: `#E9EEF5`; editor text: `#0F172A`.
- Use system sans so Thai text keeps the device's optimized Thai glyphs and scaling.

## Layout and type

- Use a 4/8dp spacing rhythm: 4, 8, 12, 16, 20, 24, 32.
- Phone gutters are 20dp; content width is capped at 640dp on larger windows.
- Primary controls are at least 48dp high. Floating-button sizes are 52/62/72dp.
- Screen title uses the Material headline scale; card titles use title medium/large; supporting text uses body medium/small.
- Respect safe drawing insets and allow vertical scrolling at large font scales and in landscape.

## Main screen hierarchy

1. Product name, decision-focused title, one-line purpose.
2. Current service state and the single primary action.
3. Two-step use guide: tap to recalculate, hold to edit.
4. Display settings and reset action.
5. In-app update state.
6. Privacy and parked-use reminder.

## Floating overlay

- Idle is a blue circle labelled `฿/km`.
- Reading, result, review, and error are high-contrast rounded pills.
- Tap always recalculates. Long press edits the last recognized values. Drag only moves the control.
- Every state has visible text, TalkBack text, pressed feedback, and a touch target of at least 48dp.

## Number editor

- Keep the current job screen visible behind a strong scrim.
- Show the calculated `฿/km` first, then editable inputs, then actions.
- For pickup + trip offers, show fare, pickup, and trip; show total as a summary.
- For explicit-total offers, show only fare and total. Never show empty disabled pickup/trip fields.
- Invalid data produces an inline error and disables confirmation without clearing typed values.
- Cancel preserves the previous valid result; confirm returns to the compact result.

## Accessibility and quality gates

- Text contrast is at least 4.5:1; meaningful control boundaries are at least 3:1.
- Color is never the only state cue; every status also has text.
- Touch targets are at least 48×48dp and all interactive elements provide pressed feedback.
- Test compact portrait, landscape, 1.3× font scale, light and dark source apps, and Android 14 single-app capture.
- Keep OCR images and recognized text on device.
