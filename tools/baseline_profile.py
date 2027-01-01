#!/usr/bin/env python3
"""Generate the baseline and startup profiles on an Android device.

Runs on the rooted device itself (through su) or on a computer with the
device connected over adb. API 28-32 needs root; API 33+ does not over adb.

Usage: python3 tools/baseline_profile.py APKS [--serial SERIAL]
APKS is the baseline-profile-apks.zip artifact, or a folder holding
app.apk and test.apk.
"""

import argparse
import os
import re
import shlex
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

APP = "app.dpadmouse.profile"
TEST = "app.dpadmouse.baselineprofile"
RUNNER = TEST + "/androidx.test.runner.AndroidJUnitRunner"
APKS = ("app.apk", "test.apk")
REMOTE = "/data/local/tmp/dpadmouse-profile"
REPO = Path(__file__).resolve().parent.parent
DEST = REPO / "app/src/release/generated/baselineProfiles"


class Device:
    def __init__(self, serial):
        self.local = os.path.exists("/system/bin/pm")
        if self.local:
            self.adb = []
        elif shutil.which("adb"):
            self.adb = ["adb"] + (["-s", serial] if serial else [])
            if subprocess.run(self.adb + ["get-state"], capture_output=True).returncode:
                sys.exit("No device: check 'adb devices' (use --serial if there are several)")
        else:
            sys.exit("adb not found on PATH")
        self.root = self.has_root()
        if self.local and not self.root:
            sys.exit("Root access is required when running on the device")

    def has_root(self):
        cmd = ["su", "-c", "id"] if self.local else self.adb + ["shell", "su -c id"]
        try:
            return subprocess.run(cmd, capture_output=True).returncode == 0
        except FileNotFoundError:
            return False

    def command(self, cmd):
        if self.local:
            return ["su", "-c", cmd]
        if self.root:
            cmd = "su -c " + shlex.quote(cmd)
        return self.adb + ["shell", cmd]

    def run(self, cmd, check=True, quiet=False):
        result = subprocess.run(
            self.command(cmd), capture_output=True, encoding="utf-8", errors="replace"
        )
        if check and result.returncode:
            sys.exit(f"Failed: {cmd}\n{result.stdout}{result.stderr}")
        if not quiet:
            print(result.stdout, end="")
        return result

    def install(self, folder):
        self.run(f"rm -rf {REMOTE}")
        if self.local:
            sources = " ".join(shlex.quote(str(folder / name)) for name in APKS)
            self.run(f"mkdir -p {REMOTE} && cp {sources} {REMOTE}/")
        else:
            # Created without su, so that adb push can write into it.
            subprocess.run(self.adb + ["shell", f"mkdir -p {REMOTE}"], check=True)
            for name in APKS:
                subprocess.run(self.adb + ["push", str(folder / name), f"{REMOTE}/{name}"], check=True)
        self.run(f"pm install {REMOTE}/app.apk && pm install -t {REMOTE}/test.apk")
        if self.run(f"pm path {APP}", check=False, quiet=True).returncode:
            sys.exit(f"app.apk is not {APP}: build it from this branch")

    def instrument(self):
        cmd = f"am instrument -w -e targetAppId {APP} {RUNNER}"
        lines = []
        with subprocess.Popen(
            self.command(cmd), stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            encoding="utf-8", errors="replace",
        ) as process:
            for line in process.stdout:
                print(line, end="", flush=True)
                lines.append(line.rstrip("\r\n"))
        # am exits with 0 even when tests fail.
        return any(line.startswith("OK (") for line in lines)

    def cleanup(self):
        media = "/data/media/0" if self.root else "/sdcard"
        for cmd in (f"pm uninstall {APP}", f"pm uninstall {TEST}",
                    f"rm -rf {REMOTE} {media}/Android/media/{TEST}"):
            self.run(cmd, check=False, quiet=True)


def merge(text):
    """Return one line per rule, with the union of its H, S and P flags."""
    rules = {}
    for line in text.splitlines():
        line = line.strip()
        if line:
            flags, rule = re.match(r"([HSP]*)(.*)", line).groups()
            rules.setdefault(rule, set()).update(flags)
    return "".join(
        "".join(f for f in "HSP" if f in flags) + rule + "\n"
        for rule, flags in sorted(rules.items())
    )


def extract(source, folder):
    """Return the folder holding the two APKs."""
    if source.is_dir():
        found = source.resolve()
    elif zipfile.is_zipfile(source):
        with zipfile.ZipFile(source) as archive:
            for name in set(APKS) & set(archive.namelist()):
                archive.extract(name, folder)
        found = folder
    else:
        sys.exit(f"Not a zip file or folder: {source}")
    missing = [name for name in APKS if not (found / name).is_file()]
    if missing:
        sys.exit(f"Missing in {source}: {', '.join(missing)}")
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("apks", type=Path, help="APK zip or folder")
    parser.add_argument("--serial", help="adb device serial")
    args = parser.parse_args()

    with tempfile.TemporaryDirectory() as temp:
        folder = extract(args.apks, Path(temp))
        device = Device(args.serial)
        try:
            device.cleanup()
            device.install(folder)
            print("Keep the screen on and unlocked; do not touch the device (several minutes).")
            device.run("input keyevent KEYCODE_WAKEUP")
            if not device.instrument():
                sys.exit("Generation failed, profiles left unchanged")

            media = "/data/media/0" if device.root else "/sdcard"
            profiles = {}
            for kind in ("baseline-prof", "startup-prof"):
                find = f"find {media}/Android/media/{TEST} -name '*-{kind}*.txt' -exec cat {{}} +"
                profiles[kind] = merge(device.run(find, quiet=True).stdout)
                if "Lapp/dpadmouse/MainActivity" not in profiles[kind]:
                    sys.exit(f"No usable {kind} output")
        finally:
            device.cleanup()

    DEST.mkdir(parents=True, exist_ok=True)
    for kind, text in profiles.items():
        (DEST / f"{kind}.txt").write_bytes(text.encode("utf-8"))
        print(f"{kind}.txt: {len(text.splitlines())} rules")
    print("Done. Review with git diff --stat, then commit.")


if __name__ == "__main__":
    main()
