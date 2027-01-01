"""Locate the Android SDK and NDK on Linux, macOS and Windows."""

import os
import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent


def sdk_dir():
    candidates = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    properties = REPO / "local.properties"
    if properties.is_file():
        match = re.search(r"^sdk\.dir=(.+)$", properties.read_text(encoding="utf-8"), re.M)
        if match:
            # Java properties escape ':' and '\' in Windows paths.
            candidates.append(re.sub(r"\\(.)", r"\1", match.group(1).strip()))
    home = Path.home()
    candidates += [home / "Android/Sdk", home / "Library/Android/sdk", home / "AppData/Local/Android/Sdk"]
    for candidate in candidates:
        if candidate and Path(candidate).is_dir():
            return Path(candidate)
    sys.exit("Android SDK not found: set ANDROID_HOME")


def ndk_dir():
    for name in ("ANDROID_NDK_LATEST_HOME", "ANDROID_NDK_HOME"):
        value = os.environ.get(name)
        if value and Path(value).is_dir():
            return Path(value)
    versions = sorted(
        (sdk_dir() / "ndk").glob("*"),
        key=lambda path: [int(n) for n in re.findall(r"\d+", path.name)],
    )
    if versions:
        return versions[-1]
    sys.exit("Android NDK not found: install it with the SDK manager or set ANDROID_NDK_HOME")
