# Native helpers

Two small C programs that run as the `shell` user, started by the app over ADB or Shizuku.
They talk to the app through stdin and stdout, one command or reply per line.

| Helper | Does | Needs |
|---|---|---|
| `uhid.c` | Creates the virtual mouse and consumer-control device | `/dev/uhid` |
| `evgrab.c` | Grabs the remote (Direct capture mode) and passes other keys through | `/dev/input`, `/dev/uinput` |

## Build and install

`tools/build_native.py` builds both for every ABI into `app/src/main/assets/` (set `ANDROID_NDK_HOME`).
The app copies the matching binary to `/data/local/tmp/dpadmouse-<name>-<hash>`, so a changed
binary replaces the old one on the next connect.

## uhid protocol

| Input | Meaning |
|---|---|
| `M <buttons> <dx> <dy> <wheel> <pan>` | Mouse report. Buttons: 1 left, 2 right, 4 middle. Other values -127..127 |
| `C <usage>` | Press and release one consumer usage (decimal), e.g. 547 for Home |
| `Q` | Quit |

Replies: `READY`, or `ERR <message>`. The device is removed on `Q`, end of input or a signal.

## evgrab protocol

| Input | Meaning |
|---|---|
| `DC`, `D <name>` | Clear the allowed devices, add one by its exact name (at most 8) |
| `K <code> ...` | Linux key codes to consume |
| `W <code> ...` | Extra codes that are never consumed |
| `G 1`, `G 0` | Grab, release |
| `P` | Heartbeat |

| Output | Meaning |
|---|---|
| `READY <n>` | Started |
| `OK` | Grab or release done |
| `E <code> <value>` | A consumed key: 1 down, 0 up |
| `REGRAB` | Grab restored after a watchdog release |
| `WARN <message>`, `ERR <message>` | Problem report |

Safety rules to keep when changing the code:

- **Fail open.** Without a command for 10 seconds the grab is released; the next `P` restores it.
- Power, sleep, wake up, home, back and volume keys are never consumed.
- Only allowed devices are opened. Virtual devices and our own `dpadmouse*` devices are skipped.
- A device with a key held is grabbed only after the key is released, so no key gets stuck.

## Try by hand

Use two shells, or type the lines into an interactive `adb shell`. Force-stop the app first.

```sh
adb shell -t /data/local/tmp/dpadmouse-uhid-<hash>
M 0 50 0 0 0
Q
```

For `evgrab`, send `D <name>`, `K 103`, `G 1`, press Up on the remote, then stop with `Ctrl+D`.
The grab is released by the watchdog if no `P` arrives.

To see what reaches the system, run `getevent -l`, or `tools/dpadmouse-test.sh <TV_IP>` with the app running.
