# User guide

## Install

1. Get `Kcalendar Lists.apk` (from the **Build APK** workflow's artifact on GitHub, or by
   [building it](building.md)).
2. Copy it to your phone and open it. Android asks to allow installs from that app (your file
   manager or browser) the first time; allow it.
3. To update later, install the new APK over the old one. Your sign-in and widgets are kept.

## Sign in

Open **Kcalendar Lists** and enter:

| Field | What to type |
| --- | --- |
| Kcalendar address | At home: `http://umbrel.local:18070`, or your Umbrel's IP, like `http://192.168.1.20:18070`. If `umbrel.local` doesn't work on your phone, use the IP. Away: your Umbrel's Tailscale address with `:18070`. |
| Email / Password | The same ones you use for Kcalendar. |

The sign-in lasts 30 days and is renewed every time the widget or app talks to Kcalendar, so in
normal use you stay signed in. The phone appears in Kcalendar under **Settings > Wall displays >
Signed-in browsers** as "browser on Android"; you can sign it out from there.

## Put a list on your home screen

Either:

- In the app, open a list and tap **Put on home screen**, then confirm. The widget shows that list.

Or:

1. Long-press an empty spot on your home screen and tap **Widgets**.
2. Find **Kcalendar Lists** and drag **Kcalendar list** onto the screen.
3. Choose which list it shows.

You can add several widgets, each showing a different list. Drag the widget's edges to resize it.

To show a different list, long-press the widget and tap the pencil / **Reconfigure** (Android 12
and newer), or remove the widget and add it again.

## Use the widget

| To | Do this |
| --- | --- |
| Tick an item off (or put it back) | Tap its checkbox. |
| See what's in the cart | Tap **▸ In the cart (n)** at the bottom. Tap again to fold it. |
| Refresh now | Tap **↻** in the top corner. |
| Open the list in the app | Tap the list's name. |

The layout matches the wall display's list section:

- Items you still need are grouped under aisle headings (Produce, Bakery, Deli…), in the aisle
  order set for that list in Kcalendar. Within an aisle, items are in the order they were added.
- Items with no aisle are under **Other** at the end.
- Ticked items move to **In the cart** (or **Checked off** on lists that aren't grocery lists),
  most recently ticked first. The section is folded until you open it.
- Amounts read like the display: "Chicken 2 lb", "Eggs ×3". A note appears after a dot:
  "Bread · whole wheat".

### When does it update?

- Right away when you tick something on the widget.
- When you tap ↻, or open the app.
- On its own about every 30 minutes (the most often Android allows a widget to update itself).

Changes made elsewhere (the wall display, the web app, Alexa) show up on the next of these.

### At the store with no signal

You can keep ticking items with no signal at all.

- Every tick is saved on the phone straight away and stays ticked on the widget.
- A grey line under the title shows what's happening: **No signal · list from 6:42 PM · 3 ticks
  will sync**, or **2 ticks waiting to sync** while they're being sent.
- When the phone has a connection to Kcalendar again (home Wi-Fi, or Tailscale), the ticks are
  sent on their own in the background. You don't need to open the app or touch the widget.
- If you tick and then untick the same item offline, nothing is sent for it.
- Ticked items stay saved even if the phone restarts.

Make sure the list has loaded once with a connection before you go (opening the app or tapping ↻
at home does it). The widget then shows that copy in the store.

Adding items and **Clear ticked** need a connection; they say so if there isn't one.

On mobile data without Tailscale the phone is online but can't reach Kcalendar, so ticks wait
until you're home (or until Tailscale is on). The widget tries again every few minutes.

### Errors

A red line under the title means something needs you:

| Message | Meaning |
| --- | --- |
| Signed out. Tap to sign in. | The sign-in ran out or was removed in Kcalendar. Tap the message to sign in again. Ticks made meanwhile are kept and sent after you sign in. |
| That list was deleted. | The list no longer exists. Tap the widget to choose another. |
| Kcalendar's own message | Kcalendar refused a change, for example for a role that can't change lists. That tick is dropped. |

## Use the app

- **Your lists** shows every list with how many items are left. Tap one to open it.
- In a list:
  - Type an item in the box and tap **Add**. Kcalendar reads amounts and picks the aisle, so
    "2 lb chicken" becomes "Chicken, 2 lb" under Meat & seafood.
  - Tap an item or its checkbox to tick it. This works offline too, the same as on the widget.
  - **Clear n ticked** removes ticked items (needs a role that can edit content in Kcalendar).
  - **Put on home screen** adds a widget for this list.
- **Sign out** is in the top bar of the lists screen.

Anything you change in the app also updates the widgets showing that list.

## Troubleshooting

**"No signal" at home.**
Check the address in a browser on the phone. If `umbrel.local` doesn't load, use the Umbrel's IP
address instead (your router's list of connected devices shows it). Make sure the address includes the port,
`:18070`.

**It works at home but not away.**
Turn on Tailscale on the phone and sign in with your Umbrel's Tailscale address and `:18070`.
Kcalendar is not meant to be opened to the internet.

**The widget looks out of date.**
Tap ↻. Some phones' battery savers delay widget updates; exempting Kcalendar Lists from battery
optimization helps the 30-minute refresh run on time.

**"Put on home screen" does nothing.**
Some launchers don't allow apps to place widgets. Add it from the Widgets menu instead.

**The widget says "Tap to choose a list".**
It hasn't been given a list yet (or its list was deleted). Tap it and pick one.
