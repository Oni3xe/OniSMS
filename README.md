# OniSMS

A lean, private SMS and MMS app for Android with a cyberpunk HUD look.

OniSMS is part of the **Oni suite**, a set of Android apps built on [ChromeKit](https://github.com/Oni3xe/ChromeKit), so it shares its look and themes with OniLauncher and the other Oni apps.

<p align="center"><img src="docs/screenshots/inbox.webp" alt="OniSMS inbox" width="260"> &nbsp; <img src="docs/screenshots/thread.webp" alt="OniSMS conversation" width="260"></p>

## Features

- **Conversations** grouped by thread, newest first, with contact names and photos, unread badges and search.
- **Favorites, All and Archive tabs**. Long-press a conversation to pin, archive or delete it.
- **Fast startup**: the conversation list is cached and shows instantly, then refreshes in the background.
- **SMS and 1:1 MMS**: long texts split automatically, and photos are scaled to your carrier's MMS limit. Failed sends can be retried.
- **Photos** show inline at their own shape. Tap to zoom, long-press to save to your gallery.
- **Default SMS app support**: receive and store messages, quick replies from the call screen, and `sms:` links.
- **Themes, glass, shadow and button styles** in Settings, or follow the theme of OniLauncher.

Not supported: group MMS, RCS, and video or audio attachments.

## Privacy

- No internet permission. MMS goes through the phone's own carrier connection. No ads, analytics or crash reporting.
- Contacts access is optional and read-only, for names and photos.
- App data is excluded from backups.

## Install

Download the latest APK from the [GitHub releases page](https://github.com/Oni3xe/OniSMS/releases/latest). F-Droid and Play Store releases are planned.

Runs on Android 8.0+ (minSdk 26). To send and receive, set OniSMS as your default SMS app when it asks.

## Build

Requirements: JDK 21 and Android SDK platform 37.

```bash
git clone --recurse-submodules https://github.com/Oni3xe/OniSMS.git
cd OniSMS
./gradlew assembleDebug         # APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest     # unit tests
./gradlew lintDebug             # lint
```

Already cloned without submodules? Run `git submodule update --init`.

### ChromeKit

[ChromeKit](https://github.com/Oni3xe/ChromeKit) is a git submodule at `chromekit/`, pinned to v1.6.0. It provides the design tokens, themes, fonts and shared HUD components. The token files listed in [`chromekit.json`](chromekit.json) are generated, so don't edit them by hand:

```bash
python3 chromekit/tools/gen_tokens.py --config chromekit.json --root .            # regenerate
python3 chromekit/tools/gen_tokens.py --config chromekit.json --root . --check    # verify
python3 chromekit/tools/check_standard.py --config chromekit.json --root .        # design rules
```

## License

OniSMS is free software under the [GNU General Public License v3.0](LICENSE).

The Rajdhani and JetBrains Mono fonts come with ChromeKit under the SIL Open Font License 1.1 (see `chromekit/fonts/`).

The OniSMS name and logo are not covered by the licence. If you publish a fork, please give it a different name and icon.
