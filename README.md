# Kcalendar Lists for Android

A home screen widget for your [Kcalendar](https://github.com/kyleken/umbrel-apps/tree/main/kyle-kcalendar)
lists. Pick a list (Grocery, a to-do list, anything you made in Kcalendar), put it on your home
screen, and tick items off right there. Ticks go straight to Kcalendar, so the wall display, the
web app and Alexa all see the same list.

The widget lays the list out the same way the wall display does: items grouped under aisle
headings in store order, and ticked items folded away in an "In the cart" section.

## Features

- **One widget per list.** Add as many as you like, each showing a different list. Resize freely;
  long lists scroll.
- **Tick from the home screen.** The tick shows at once and is saved to Kcalendar, now or as soon
  as there's a connection.
- **Same layout as the wall display.** Aisle headings, the same item order, "2 lb" / "×3" amounts,
  and a foldable "In the cart (n)" section.
- **Stays current.** Refreshes when you tap ↻, tick something or open the app, and about every
  30 minutes on its own.
- **Works with no signal.** Shows the last copy of the list, keeps every tick you make, and sends
  them to Kcalendar on its own once you're back in range. Handy in stores with bad reception.
- **A small companion app** to sign in, browse your lists, add items ("2 lb chicken"), clear
  ticked items and put a list on your home screen.
- **No changes to Kcalendar.** It uses the same API as Kcalendar's web app.

## Quick start

1. Get the APK: download it from the latest **Build APK** run under
   [Actions](../../actions) (artifact `kcalendar-lists-apk`), or build it yourself
   ([docs/building.md](docs/building.md)).
2. Install it on your phone (allow "Install unknown apps" when Android asks).
3. Open **Kcalendar Lists** and sign in with your Kcalendar address
   (for example `http://192.168.1.20:18070`) and your usual email and password.
4. Open a list and tap **Put on home screen**, or add **Kcalendar list** from your home screen's
   Widgets menu and choose a list.

## Documentation

| Guide | For |
| --- | --- |
| [User guide](docs/user-guide.md) | Signing in, adding and using widgets, the app, troubleshooting |
| [Building](docs/building.md) | Android Studio, the command line, Windows `build.bat`, GitHub Actions, signing |
| [How it works](docs/how-it-works.md) | Architecture, the Kcalendar API calls, sign-in and CSRF, widget refresh, sorting |
| [Changelog](CHANGELOG.md) | What changed in each version |

## Requirements

- Android 8.0 (API 26) or newer.
- A running Kcalendar (0.6 or newer, with lists) that the phone can reach: on your home network,
  or over Tailscale when away.
- A Kcalendar account. Children's accounts can tick items if their role allows adding to lists.

## Project layout

| Path | What it holds |
| --- | --- |
| `app/src/main/java/com/kyleken/kcalendar/data/` | Kcalendar API client, saved sign-in, list models and sorting, offline queue and background sync |
| `app/src/main/java/com/kyleken/kcalendar/widget/` | The Glance widget, its tick/refresh/fold actions, widget sync |
| `app/src/main/java/com/kyleken/kcalendar/ui/` | Sign-in, lists and list screens; the "choose a list" screen for new widgets |
| `app/src/main/res/xml/list_widget_info.xml` | Widget size, refresh period, reconfigure setting |
| `.github/workflows/build-apk.yml` | Builds the APK on every push |
| `build.bat` | One-click build on Windows using Android Studio's tools |

## Tech

Kotlin, Jetpack Compose (Material 3) for the app, Jetpack Glance for the widget, WorkManager for
background sync, OkHttp for networking. minSdk 26, targetSdk 35.
