# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Baseline Profile generator module (`:baselineprofile`), run from any OS with `tools/baseline_profile.py`.
- Debug builds: in-app EVIOCGRAB test; `tools/dpadmouse-test.sh` does the same over adb.
- Diagnostics report in Settings, in release builds too.
- "Device language" option, now the default when no language was picked.
- Home, Keys and Settings tabs (navigation rail on TV and tablets, bar on phones).
- Slow cursor key.
- Optional hold-to-toggle for the on/off key.
- Operating mode setting and a second, skippable setup step.
- Acceleration and scroll speed settings.
- Experimental: read the wireless-debugging pairing code automatically.

### Changed

- Baseline profiles are generated from a first ADB connection and replayed input.
- The EVIOCGRAB mode is now called "Direct capture" in the app.
- UI text moved to string resources.
- Home, Back and volume keys go through the virtual HID device while it is connected.
- Back, Home, Recents and screenshot are instant in accessibility mode.
- License changed from Apache 2.0 to GPL 3.0.
- Removed the on-screen note on the key mapping page.

### Fixed

- EVIOCGRAB picks up a Bluetooth remote again after it reconnects.
- EVIOCGRAB failed with "no allowed device found" when a key was learned from Android's virtual keyboard.
- OK can no longer be mapped as the on/off key, and a key only has one action.
- Apps no longer receive a key press without its release when mouse mode changes.
- Releasing one scroll key no longer stops scrolling in the opposite direction.
- Switching the connection method while connecting.
- A long shell command could release the EVIOCGRAB grab.
- TalkBack can use the on-screen controls.
- The OK key no longer activates the focused item while the mouse is on.
- A new release could stay unnoticed for hours, even after restarting the app.
- EVIOCGRAB mode: stuck or lost keys when grabbing, unplugging a remote or dropping events.
