# Dpad Mouse

Turns the D-pad of a TV remote or controller into a mouse on Android TV and Android boxes. No root needed.

## Features

- System-wide virtual HID mouse: native cursor, wheel and horizontal scroll, created through Shizuku or the device's own ADB (TCP or Android 11+ wireless debugging with pairing).
- First-run setup: automatic (just allow the permission request) or manual (method, address, port, pairing code).
- Smooth cursor with eased acceleration, diagonal movement and adjustable sensitivity.
- Left, right and middle click; hold a click key to drag.
- Vertical and horizontal scroll that speeds up while the key is held.
- Every key is remappable, including the mouse on/off key. Keys are learned from the remote you press.
- Two ways to capture keys:
  - Accessibility service, enabled and repaired automatically.
  - EVIOCGRAB helper: no accessibility service, only the mouse keys are blocked and everything else passes through.
- Protected keys (power, home, back, volume and your own list) are never blocked.
- Mouse mode resumes on launch; the shell session is released when idle and reconnects on demand.
- English and Vietnamese interface.
- Update check through GitHub Releases.
