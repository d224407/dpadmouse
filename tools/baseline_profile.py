#!/usr/bin/env python3
"""Generate DpadMouse profiles on one connected device, or verify existing output."""

import argparse
import os
import re
from zipfile import BadZipFile, ZipFile
from pathlib import Path
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from android_env import REPO, sdk_dir

GENERATED = Path("app/src/release/generated/baselineProfiles")
RESULTS = Path("baselineprofile/build/outputs/androidTest-results/connected/nonMinifiedRelease")
CASES = {"startup", "homeDpad", "homeLandscape", "mousePipeline", "firstConnect"}
MOUSE = ("service/KeyRouter", "service/CursorEngine", "hid/HidMouse")
CONNECT = ("shell/AdbKtBackend", "shell/HelperInstaller")
INPUT = ("service/MouseAccessibilityService", "service/EvGrab", "service/ScanMap")


def check_sources(root):
    for source in (root / "app/src").glob("*/baseline-prof.txt"):
        if any(s.strip() and not s.lstrip().startswith("#") for s in source.read_text().splitlines()):
            raise ValueError(f"Remove the old hand-written profile before generation: {source}")


def methods(path):
    if not path.is_file():
        raise ValueError(f"Missing profile: {path}")
    rows = path.read_text(encoding="utf-8").splitlines()
    if any("Lapp/dpadmouse/profileonly/" in line or "**" in line for line in rows):
        raise ValueError(f"Driver or wildcard rules in {path}")
    owners = {line.split("Lapp/dpadmouse/", 1)[1].split(";->", 1)[0].split("$")[0]
              for line in rows if "Lapp/dpadmouse/" in line.partition(";->")[0] and ";->" in line}
    if "MainActivity" not in owners:
        raise ValueError(f"No MainActivity methods in {path}")
    print(f"{path.name}: {len(rows)} lines")
    return owners


def verify(root):
    check_sources(root)
    reports = list((root / RESULTS).glob("TEST-*.xml"))
    if not reports:
        raise ValueError(f"No device reports in {RESULTS}")
    for report in reports:
        passed = set()
        for case in ET.parse(report).iter("testcase"):
            if not case.get("classname", "").endswith(".BaselineProfileGenerator"):
                continue
            if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
                raise ValueError(f"{report.name}: {case.get('name')} failed or skipped")
            passed.add(case.get("name"))
        if CASES - passed:
            raise ValueError(f"{report.name}: missing {sorted(CASES - passed)}")
    baseline = methods(root / GENERATED / "baseline-prof.txt")
    startup = methods(root / GENERATED / "startup-prof.txt")
    if set(MOUSE) - baseline:
        raise ValueError(f"Mouse methods missing: {sorted(set(MOUSE) - baseline)}")
    if set(MOUSE) & startup:
        raise ValueError("Unexpected mouse replay methods in startup profile")
    if set(CONNECT) - baseline:
        raise ValueError(f"ADB methods missing: {sorted(set(CONNECT) - baseline)}")
    for owner in MOUSE + CONNECT + INPUT:
        print(f"{owner}: {'recorded' if owner in baseline else 'no method sampled'}")
    print("All device scenarios passed and both generated profiles checked.")


def verify_apk(apk):
    # Android binary XML string pools use either UTF-8 or UTF-16LE. Check the actual APK,
    # independently of what the Gradle source set or intermediate manifest claims.
    component = "app.dpadmouse.profileonly.ReplayActivity"
    descriptor = ("L" + component.replace(".", "/") + ";").encode("ascii")
    with ZipFile(apk) as archive:
        manifest = archive.read("AndroidManifest.xml")
        # The NUL terminator stops "...profile" from matching inside "...profileonly".
        for value in ("app.dpadmouse.profile", component):
            if not any((value + "\0").encode(encoding) in manifest for encoding in ("utf-8", "utf-16le")):
                raise ValueError(f"{apk.name}: missing {value} in packaged AndroidManifest.xml")
        if not any(descriptor in archive.read(name) for name in archive.namelist()
                   if re.fullmatch(r"classes[0-9]*\.dex", name)):
            raise ValueError(f"{apk.name}: missing ReplayActivity descriptor in DEX")
    print(f"{apk.name}: ReplayActivity present in manifest and DEX.", flush=True)


def select_device(adb, serial):
    output = subprocess.check_output([adb, "devices"], text=True)
    devices = [line.split()[0] for line in output.splitlines() if line.split()[1:2] == ["device"]]
    if serial and serial not in devices:
        raise ValueError("Device unavailable. Check adb devices.")
    if not serial and len(devices) != 1:
        raise ValueError("Connect one unlocked device or supply --serial SERIAL.")
    return serial or devices[0]


def enable_tcp(adb, serial):
    """Make adbd listen on TCP for the connect scenario. Return True if it has to be undone."""
    port = subprocess.check_output([adb, "-s", serial, "shell", "getprop", "service.adb.tcp.port"], text=True).strip()
    if port.isdigit() and int(port) > 0:
        return False
    if ":" in serial or "_adb-tls" in serial:
        raise ValueError("Connect over USB, or enable adb over TCP first.")
    subprocess.run([adb, "-s", serial, "tcpip", "5555"], check=True)
    time.sleep(3)
    subprocess.run([adb, "-s", serial, "wait-for-device"], check=True, timeout=60)
    return True


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"))
    cli.add_argument("--verify-only", action="store_true", help="Check XML and profiles without adb.")
    cli.add_argument("--rebuild-native", action="store_true", help="Recompile existing native helpers with the NDK.")
    args = cli.parse_args()
    check_sources(REPO)
    if args.verify_only:
        verify(REPO)
        return
    sdk = sdk_dir()
    adb = shutil.which("adb", path=str(sdk / "platform-tools")) or shutil.which("adb")
    if not adb:
        raise ValueError("Install SDK platform-tools.")
    serial = select_device(adb, args.serial)
    api = int(subprocess.check_output([adb, "-s", serial, "shell", "getprop", "ro.build.version.sdk"], text=True).strip())
    if api < 28:
        raise ValueError("Use Android 9 or newer.")
    if api < 33:
        print("Android 9-12 requires a rooted test device supported by AndroidX Benchmark.")
    import build_native
    if args.rebuild_native or any(not (REPO / "app/src/main/assets" / helper / abi).is_file()
                                  for helper in build_native.HELPERS for abi in build_native.TARGETS):
        build_native.main()
    gradle = [str(REPO / "gradlew.bat")] if sys.platform == "win32" else ["sh", str(REPO / "gradlew")]
    env = dict(os.environ, ANDROID_HOME=str(sdk), ANDROID_SERIAL=serial)
    subprocess.run(gradle + [":app:assembleNonMinifiedRelease", "--build-cache"],
                   cwd=REPO, env=env, check=True)
    verify_apk(REPO / "app/build/outputs/apk/nonMinifiedRelease/app-nonMinifiedRelease.apk")
    print("Keep the display unlocked. Resets only app.dpadmouse.profile.", flush=True)
    # Old reports or profiles must not pass the check below.
    for old in (GENERATED, RESULTS):
        shutil.rmtree(REPO / old, ignore_errors=True)
    restore = enable_tcp(adb, serial)
    try:
        subprocess.run(gradle + [":app:generateReleaseBaselineProfile", "--build-cache"],
                       cwd=REPO, env=env, check=True)
    finally:
        if restore:
            subprocess.run([adb, "-s", serial, "usb"], check=False)
    verify(REPO)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, BadZipFile, KeyError, ET.ParseError, subprocess.CalledProcessError) as exc:
        sys.exit(f"Baseline: {exc}")
