# Dpad Mouse

Turns the D-pad of a TV remote or controller into a mouse on Android TV and Android boxes. No root needed.

## Features

- System-wide virtual HID mouse: native cursor, wheel and horizontal scroll, created through shell access.
- First-run setup in two skippable steps: shell access, then operating mode. Two ways to get shell access:
  - ADB (adb-kt): finds local ADB by itself and asks for permission, pairs with the wireless-debugging code, or takes a manual address.
  - Experimental: an optional accessibility service reads the pairing code from the system dialog (Android 11+).
  - Shizuku: only needs the Shizuku permission.
- Ready check on the home screen: ticks what is in place (shell access, key capture, background, on/off key) and fixes the rest on select.
- Adaptive layout for TV, boxes, tablets and phones.
- Smooth cursor with eased acceleration, diagonal movement, and adjustable sensitivity, acceleration and scroll speed.
- Left, right and middle click; hold a click key to drag.
- Slow cursor key for small targets and optional hold-to-toggle.
- Vertical and horizontal scroll that speeds up while the key is held.
- Every key is remappable, including the mouse on/off key. Keys are learned from the remote you press.
- Two operating modes, switchable any time:
  - Accessibility service, enabled and repaired automatically.
  - Direct capture (EVIOCGRAB): no accessibility service, only the mouse keys are blocked and everything else passes through.
- Protected keys (power, home, back, volume and your own list) are never blocked.
- Mouse mode resumes on launch; the shell session is released when idle and reconnects on demand.
- English and Vietnamese interface, following the device language by default.
- Update check through GitHub Releases.

## Requirements

Android 8.0 (API 26) or later. Pairing with a wireless-debugging code needs Android 11 or later.

| Needed for | The device must |
|---|---|
| Everything | offer ADB or Shizuku |
| The virtual mouse | let the shell open `/dev/uhid` |
| Accessibility mode | deliver remote keys to accessibility services |
| Direct capture mode | expose the remote in `/dev/input` (not a virtual device) and let the shell open `/dev/uinput` |

Phone remote apps and HDMI-CEC keys usually work only in accessibility mode. **Settings > Diagnostics** saves a report to attach to bug reports.

## License

[GNU General Public License v3.0](LICENSE)
