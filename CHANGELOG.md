# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Operating mode setting and a second, skippable setup step.
- Acceleration and scroll speed settings.
- Experimental: read the wireless-debugging pairing code automatically.

### Changed

- License changed from Apache 2.0 to GPL 3.0.
- Removed the on-screen note on the key mapping page.

### Fixed

- The OK key no longer activates the focused item while the mouse is on.
- A new release could stay unnoticed for hours, even after restarting the app.
- EVIOCGRAB mode: stuck or lost keys when grabbing, unplugging a remote or dropping events.
