# Changelog

## 0.3.0 (2026-12-09)

- Works with no signal. Ticks made on the widget or in the app are saved on the phone straight away
  and sent to Kcalendar on their own once there's a connection again, in the background, even
  after a restart. Before, a tick with no signal was undone.
- The widget shows a grey status line when offline or while ticks are waiting:
  "No signal · list from 6:42 PM · 3 ticks will sync".
- The app's list screen shows the last saved copy of a list when offline.
- Adding items and clearing ticked items say they need a connection instead of failing silently.

## 0.2.0 (2026-12-03)

- The widget and the app now lay lists out like the wall display: items grouped under aisle
  headings in store order, items without an aisle under "Other", and ticked items in a folded
  "In the cart (n)" section (newest first) that opens with a tap.
- Amounts read like the display: "Eggs ×3" instead of "Eggs (3)".

## 0.1.0 (2026-12-03)

- First version.
- Home screen widget showing one Kcalendar list per widget, with checkboxes that save straight to
  Kcalendar, a refresh button and an offline copy.
- Companion app: sign in to Kcalendar, browse lists, add items, tick items, clear ticked items,
  put a list on the home screen.
- Choose or change a widget's list when adding it, or with Reconfigure on Android 12+.
- GitHub Actions workflow that builds the APK.
