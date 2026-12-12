# Edge navigation (ChromeKit chromekit-edge)

OniSMS is the first app to use the opt-in ChromeKit edge components.

- **Command strip (top level):** `01 CHATS`, `02 PINNED`, `03 ARCHIVE`. Swipe or tap. These are the old FAV / ALL / ARC tabs, now panes.
- **Chats** opens straight on search + the thread list (no sub-tabs). **Settings** is in the deck bar's `≡` menu; it opens over the Chats pane with its own close, and Back returns to the list.
- **Deck bar = active-thread / compose bar**, on the top-level panes only. It never appears on detail pages (thread, new message, image viewer).
  - It shows the last opened thread while that thread is listed. Otherwise it shows the newest unread thread, then the newest thread. Tap or swipe up opens it.
  - With no threads it becomes a compose bar ("New message").
  - Actions: `+` Create (new message), `≡` menu (Settings, then Grant, Set default, Contact photos, Not now while they still apply).
- **System Back:** a detail page closes first (and asks before dropping an unsent draft). Settings or the Pinned/Archive pane goes home to Chats. On Chats, a HUD `EXIT ONISMS?` confirm appears, and Back on that prompt means Stay.
- **Menus and dialogs:** one HUD sheet (`HudSheet.kt`): header with title and close icon, full-width icon rows split by rules; scrim tap, the close icon and Back all dismiss. Confirms (delete, DISCARD CHANGES?, EXIT ONISMS?) share one layout: icon + one line, then dismiss and a filled confirm.
- **Composer / search** (`HudInput.kt`): chamfer input frame (2dp cyan when focused, dashed when disabled), icon buttons for attach and send (filled only when it can send), an attachment chip with remove, and a GSM-7 / UCS-2 counter (`SmsCounter`: `48/160`, `90/134 · UCS-2 · 2 SMS`, `MMS`). Search has an icon and a clear (x).
- **Icons** are ChromeKit `HudIcons` (edge/hud-icons). Avatars without a photo show a monogram: name initials, `#` for bare numbers, a stable theme colour.
- **Controls:** HudChamferButton (banners, confirms), HudChamferIconButton (composer, close), HudBadge (unread), HudCheckBox (Settings > Alerts). No screen has a continuous value, so HudSlider is not used yet.

## Notifications

- One MessagingStyle notification per conversation on the "Messages" channel. It shows the sender and a preview, and a tap opens the thread. The lock screen shows only "New message".
- **Reply** is an inline RemoteInput. It sends through the normal SMS send path and appends the sent reply (or `!! NOT SENT: …`) to the notification. Its PendingIntent is the only mutable one, and it is explicit to a non-exported receiver.
- `POST_NOTIFICATIONS` (API 33+) is asked once, after OniSMS becomes the default SMS app. Settings > Alerts shows the state and re-asks once or opens the system page.
