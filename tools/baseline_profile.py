#!/usr/bin/env python3
"""Build the app from scratch and generate its baseline and startup profiles.

Needs a JDK, the Android SDK and NDK, and a device visible to adb (Android 13+,
or rooted on Android 9-12). The profiles land in app/src/release/generated.

Usage: python3 tools/baseline_profile.py [--serial SERIAL]
"""

import argparse
import os
import shutil
import subprocess
import sys

import build_native
from android_env import REPO, sdk_dir


def pick_device(adb, serial):
    output = subprocess.run([adb, "devices"], capture_output=True, text=True, check=True).stdout
    ready = [line.split()[0] for line in output.splitlines()[1:] if line.split()[1:] == ["device"]]
    if serial:
        if serial not in ready:
            sys.exit(f"Device {serial} is not ready: check 'adb devices'")
        return serial
    if len(ready) != 1:
        sys.exit(f"Need exactly one ready device, found {len(ready)}: use --serial")
    return ready[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"), help="adb device serial")
    args = parser.parse_args()

    sdk = sdk_dir()
    adb = shutil.which("adb") or shutil.which("adb", path=str(sdk / "platform-tools"))
    if not adb:
        sys.exit("adb not found: install the SDK platform tools")
    # Checked first, so a missing device does not cost a whole build.
    env = dict(os.environ, ANDROID_HOME=str(sdk), ANDROID_SERIAL=pick_device(adb, args.serial))

    for name in build_native.HELPERS:
        shutil.rmtree(REPO / "app/src/main/assets" / name, ignore_errors=True)
    build_native.main()

    if sys.platform == "win32":
        gradle = [str(REPO / "gradlew.bat")]
    else:
        gradle = ["sh", str(REPO / "gradlew")]
    print("Keep the device screen on and unlocked until the build finishes.", flush=True)
    result = subprocess.run(
        gradle + ["clean", ":app:generateReleaseBaselineProfile", "--no-build-cache"],
        cwd=REPO, env=env,
    )
    if result.returncode:
        sys.exit(result.returncode)
    print("Done. Review with git diff --stat, then commit.")


if __name__ == "__main__":
    main()
