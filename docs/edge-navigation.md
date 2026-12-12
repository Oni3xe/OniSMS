# Edge navigation (ChromeKit chromekit-edge)

OniSMS is the first app to use the opt-in ChromeKit edge components.

- **Command strip (top level):** `01 CHATS`, `02 PINNED`, `03 ARCHIVE`. Swipe or tap. These are the old FAV / ALL / ARC tabs, now panes.
- **Settings** is the Chats pane's last sub-tab (far right), never a strip segment. More > Settings and the Settings sub-tab open the same page.
- **Deck bar = active-thread / compose bar**, on the top-level panes only. It never appears on detail pages (thread, new message, image viewer).
  - It shows the last opened thread while that thread is listed. Otherwise it shows the newest unread thread, then the newest thread. Tap or swipe up opens it.
  - With no threads it becomes a compose bar ("New message").
  - Actions: `+` Create (new message), `≡` More (Grant, Set default, Contact photos, Not now). These were the old dock's Create and More.
- **System Back:** a detail page closes first (and asks before dropping an unsent draft). Settings or the Pinned/Archive pane goes home to Chats. On Chats, a HUD `// EXIT?` prompt appears, and Back on that prompt means Stay.
- **Controls:** HudChamferButton (banners, menus, compose bar), HudBadge (unread, PIN), HudCheckBox (Settings > Alerts). No screen has a continuous value, so HudSlider is not used yet.

## Notifications

- One MessagingStyle notification per conversation on the "Messages" channel. It shows the sender and a preview, and a tap opens the thread. The lock screen shows only "New message".
- **Reply** is an inline RemoteInput. It sends through the normal SMS send path and appends the sent reply (or `!! NOT SENT: …`) to the notification. Its PendingIntent is the only mutable one, and it is explicit to a non-exported receiver.
- `POST_NOTIFICATIONS` (API 33+) is asked once, after OniSMS becomes the default SMS app. Settings > Alerts shows the state and re-asks once or opens the system page.
