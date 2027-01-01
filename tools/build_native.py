#!/usr/bin/env python3
"""Build native/{evgrab,uhid}.c for every ABI into app/src/main/assets/<name>/<abi>."""

import subprocess
import sys

from android_env import REPO, ndk_dir

HELPERS = ("evgrab", "uhid")
TARGETS = {
    "arm64-v8a": "aarch64-linux-android26",
    "armeabi-v7a": "armv7a-linux-androideabi26",
    "x86_64": "x86_64-linux-android26",
    "x86": "i686-linux-android26",
}


def main():
    ndk = ndk_dir()
    # Calling clang with --target works on every host; the per-target wrappers differ on Windows.
    clang_name = "clang.exe" if sys.platform == "win32" else "clang"
    compilers = sorted(ndk.glob(f"toolchains/llvm/prebuilt/*/bin/{clang_name}"))
    if not compilers:
        sys.exit(f"No clang in {ndk}")
    for name in HELPERS:
        out = REPO / "app/src/main/assets" / name
        out.mkdir(parents=True, exist_ok=True)
        for abi, target in TARGETS.items():
            print(f"{name} ({abi})", flush=True)
            subprocess.run(
                [str(compilers[0]), f"--target={target}", "-O2", "-s",
                 "-o", str(out / abi), str(REPO / "native" / f"{name}.c")],
                check=True,
            )


if __name__ == "__main__":
    main()
