"""Cold-start the already installed Pekmen ONE debug APK on Android."""

import argparse
import hashlib
import re
import subprocess
import time
from pathlib import Path


APP = "net.pekmen.one.debug"
ACTIVITY = f"{APP}/net.pekmen.one.MainActivity"
PROCESS_CRASH = re.compile(rf"\bProcess: {re.escape(APP)}(?::[^,]+)?, PID: \d+\b")


def verify_installed_apk(adb, user, apk):
    with apk.open("rb") as source:
        local_hash = hashlib.sha256()
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            local_hash.update(chunk)

    paths = adb("shell", "pm", "path", "--user", user, APP).splitlines()
    if len(paths) != 1 or not paths[0].startswith("package:"):
        raise SystemExit("Expected a single installed debug APK for the active Android user")
    installed_path = paths[0].removeprefix("package:")
    if not re.fullmatch(r"/[A-Za-z0-9_./=+~-]+\.apk", installed_path):
        raise SystemExit("Unexpected installed APK path")

    installed_hash = adb("shell", "sha256sum", installed_path).split()
    if not installed_hash or installed_hash[0].lower() != local_hash.hexdigest():
        raise SystemExit("Installed debug APK SHA-256 does not match the requested smoke test artifact")
    print(f"Installed APK SHA-256 {local_hash.hexdigest()}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", help="ADB serial for a specific phone or emulator")
    parser.add_argument("--apk", type=Path, help="Require the installed package to match this APK before launch")
    parser.add_argument("--observe-seconds", type=int, default=15)
    args = parser.parse_args()
    if args.observe_seconds < 1:
        parser.error("--observe-seconds must be positive")
    prefix = [args.adb, "-s", args.serial] if args.serial else [args.adb, "-d"]

    def adb(*command):
        result = subprocess.run([*prefix, *command], capture_output=True, text=True,
                                errors="replace", timeout=30, check=False)
        if result.returncode != 0:
            raise SystemExit(f"ADB step failed: {' '.join(command[:2])}")
        return result.stdout

    user = adb("shell", "am", "get-current-user").strip()
    if not user.isdecimal():
        raise SystemExit("Unable to identify the active Android user")
    if args.apk:
        verify_installed_apk(adb, user, args.apk)
    timestamp = adb("shell", "date", "+%s.%N").strip()
    if not re.fullmatch(r"\d+\.\d+", timestamp):
        raise SystemExit("Unable to read an Android crash-log timestamp")
    started = adb("shell", "am", "start", "-S", "-W", "--user", user, "-n", ACTIVITY)
    if not re.search(r"^Status:\s+ok\s*$", started, re.MULTILINE):
        raise SystemExit("Android did not successfully start MainActivity")

    try:
        pid = adb("shell", "pidof", APP).strip()
        if not pid.isdecimal():
            raise SystemExit("Pekmen ONE did not start a single main process")
        for _ in range(args.observe_seconds):
            time.sleep(1)
            if adb("shell", "pidof", APP).strip() != pid:
                raise SystemExit("Pekmen ONE process changed during startup")
        activities = adb("shell", "dumpsys", "activity", "activities")
        resumed = any(
            re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)\s*[:=]", line)
            and f"{ACTIVITY} " in f"{line} "
            for line in activities.splitlines()
        )
        if not resumed:
            raise SystemExit("Pekmen ONE MainActivity is not the resumed Android activity")
    finally:
        # Do not clear log buffers or print unrelated crash details from the device.
        crashes = adb("logcat", "-b", "crash", "-d", "-v", "epoch", "-T", timestamp)
        if PROCESS_CRASH.search(crashes):
            raise SystemExit("A new Pekmen ONE fatal exception was recorded during cold start")

    print(f"MainActivity stayed resumed, process {pid} survived {args.observe_seconds}s, no new app fatal exception")


if __name__ == "__main__":
    main()
