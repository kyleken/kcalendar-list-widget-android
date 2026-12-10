# How it works

## Overview

```
 Home screen widget (Glance)          Companion app (Compose)
 ├─ ListWidget          ──┐           ├─ MainActivity: sign in, lists, one list
 ├─ ToggleItemAction      │           └─ WidgetConfigActivity: "which list?"
 ├─ RefreshAction         │                         │
 └─ ToggleCartAction      ▼                         ▼
                     WidgetSync  ───────────►  Kc (saved sign-in)
                                                    │
                                                 KcApi (OkHttp)
                                                    │  http(s)://<kcalendar>/api/v1
                                                    ▼
                                               Kcalendar server
```

| File | Role |
| --- | --- |
| `data/KcApi.kt` | The HTTP client for Kcalendar's API. Sends the session and CSRF cookies by hand, turns errors into readable messages. |
| `data/Kc.kt` | The saved sign-in (server address, session token, the app's CSRF token) in private SharedPreferences. |
| `data/Offline.kt` | Ticks waiting to reach Kcalendar (`Pending`), the saved copy of each list (`ListCache`), and the background sender (`SyncWorker`). |
| `data/Models.kt` | List and item models parsed from Kcalendar's JSON; aisle grouping and sorting that mirror the wall display. |
| `widget/ListWidget.kt` | The widget's UI and its receiver. Decides when to refresh before drawing. |
| `widget/WidgetSync.kt` | Per-widget saved state, fetching a list into a widget, refreshing all widgets. |
| `widget/WidgetActions.kt` | What happens when you tap a checkbox, ↻, or "In the cart". |
| `ui/Screens.kt` | Compose screens: sign-in, lists, one list. |
| `ui/MainActivity.kt` | The app's entry point and simple navigation. |
| `ui/WidgetConfigActivity.kt` | Opened by the launcher when a widget is added or reconfigured. |

## Talking to Kcalendar

The app uses Kcalendar's own REST API under `/api/v1`, the same one Kcalendar's web app uses, so
Kcalendar needs no changes.

| What | Call | Notes |
| --- | --- | --- |
| Sign in | `POST /auth/login` `{ email, password }` | Answers with a `kc_session` cookie. A wrong password is `401 wrong_login`. |
| Sign out | `POST /auth/logout` | |
| All lists | `GET /lists` | `[{ id, name, kind, icon, open, done }]` |
| One list | `GET /lists/:id` | The summary plus `categories` (aisles) and `items`. |
| Tick / untick | `PATCH /list-items/:id` `{ checked }` | |
| Add | `POST /lists/:id/items` `{ text }` | Kcalendar parses "2 lb chicken" into name, amount and aisle. |
| Clear ticked | `POST /lists/:id/clear-checked` | Needs the `content.edit` permission. |

### Sign-in and CSRF

Kcalendar is built for browsers: it signs people in with an HTTP-only session cookie
(`kc_session`) and protects every change with a **double-submit token**. Any `POST`, `PATCH`,
`PUT` or `DELETE` must carry a `kc_csrf` cookie and an `x-csrf-token` header with the same value.

A native app has no cookie jar to do this for it, so `KcApi` does it by hand:

1. On first use the app generates a random 48-character hex token and saves it.
2. Every request sends `Cookie: kc_csrf=<token>; kc_session=<session>` and
   `x-csrf-token: <token>`.
3. On sign-in it reads `kc_session` from the `Set-Cookie` response header and saves it.

The session lasts 30 days and is renewed whenever it's used, so a widget that refreshes every
30 minutes keeps it alive. A `401` from any call other than sign-in means the session is gone:
the app forgets it and asks to sign in again.

> **Outside access (Kcalendar 0.7.0, Tailscale Funnel) is not supported yet.** Requests from
> outside use different cookie names (`__Secure-kc_*`) and a one-time code from home for new
> devices, which this app doesn't handle. Use the home address or the Tailscale address.

Requests carry the user agent `KcalendarLists/0.3 (Android)`, which Kcalendar shows as
"browser on Android" in its list of signed-in browsers.

### Plain http

`android:usesCleartextTraffic="true"` is set because Kcalendar runs on an Umbrel and is reached
over the home network or Tailscale at `http://…:18070`. Tailscale traffic is already encrypted.
`https://` addresses work too.

## The widget

The widget is built with [Jetpack Glance](https://developer.android.com/develop/ui/compose/glance).
Each widget instance has its own saved state (Glance's Preferences state), so two widgets can show
two different lists:

| Key | Holds |
| --- | --- |
| `listId` | The Kcalendar list the widget shows. |
| `listJson` | The last copy of that list from Kcalendar, used to draw the widget and when offline. |
| `triedAt` | When the widget last asked Kcalendar (ms). |
| `error` | A message to show under the title, if any. |
| `showDone` | Whether the "In the cart" section is open (folded by default). |
| `fetchedAt` | When the list was last fetched successfully (ms), shown when offline. |
| `offline` | True while Kcalendar can't be reached. |
| `pending` | How many ticks on this list are waiting to be sent. |

### Refreshing

Android redraws a widget when it's added, every `updatePeriodMillis` (30 minutes, the minimum
Android allows), and whenever the app asks. Each time it redraws, `ListWidget.provideGlance`:

1. Gives a widget that has no list yet the list chosen with **Put on home screen**, if any.
2. If the saved copy is more than 60 seconds old, fetches the list again (`WidgetSync.refresh`).
3. Draws from the saved state.

The app also refreshes every widget when it opens and after any change made in the app.

### Ticking an item (and offline)

Ticks never wait on the network, so they work with no signal:

1. `ToggleItemAction` saves the tick in `Pending` (the app's private storage), changes the
   widget's copy and redraws. That's all it does, because a widget tap must finish quickly.
2. It asks WorkManager to run `SyncWorker` as soon as the phone has a connection
   (`ExistingWorkPolicy.REPLACE`, so a new tick sends right away).
3. `SyncWorker` sends the waiting ticks oldest first (`PATCH /list-items/:id`), then refreshes
   every widget. If Kcalendar still can't be reached, it queues itself again in 3 minutes, which
   covers being on mobile data without Tailscale (online, but Kcalendar unreachable).

`Pending` keeps only the latest wanted state per item, so tick-then-untick offline sends nothing
new (the `PATCH` is idempotent anyway). A change made while one is being sent is never lost: an
entry is removed only if it hasn't changed since it was read.

Every refresh (widget or app) first sends what's waiting, then fetches the list and lays the
still-waiting ticks over Kcalendar's copy (`Pending.overlay`), so the screen always shows what you
ticked. If sending finds no connection, the fetch is skipped and the widget is marked offline,
showing its saved copy.

What happens to a waiting tick:

| Kcalendar answers | Result |
| --- | --- |
| OK | Removed from the queue. |
| No connection / timeout | Kept; sending stops until next time. |
| 401 (signed out) | Kept; sent after you sign in again. |
| 404 (item deleted meanwhile) | Dropped quietly. |
| Anything else (for example 403 for a role that can't change lists) | Dropped, and the reason is shown. |

`ListCache` saves the last copy of every list fetched by a widget or the app, so the app's list
screen also works offline. Adding items and clearing ticked items are not queued; they need a
connection.

### "Tap to choose a list"

A widget with no list opens `WidgetConfigActivity` with its own widget ID, so choosing works the
same whether the launcher opened the configure screen, the widget was pinned from the app, or the
widget's list was deleted.

## Sorting (matching the wall display)

`ListDetail.aisleGroups()` and `checkedItems()` copy Kcalendar's web code
(`packages/core/src/lists.ts` `sortItems` and `apps/web/src/lists/ListView.tsx` `groupByAisle`):

- Items still to get are grouped by aisle, aisles in `sortOrder`.
- Within an aisle: by aisle order, then `createdAt`, then name.
- Items whose aisle is missing or unknown go in a final **Other** group.
- A list with no aisles is one group with no heading.
- Ticked items use the same sort, reversed, under **In the cart** (grocery lists) or
  **Checked off** (other lists).
- Amounts follow `formatAmount`: `2 lb`, or `×3` when there's no unit, rounded to 2 decimals.

If the display's layout changes in Kcalendar, change these two functions to match.

## Ideas for later

- Live updates: Kcalendar pushes changes to the wall display over a websocket. A widget can't hold
  a connection open, but a short-lived WorkManager job or push messages could shorten the delay.
- Adding items from the widget (a small "+" that opens a text box).
- Showing who added each item, as the display does.
