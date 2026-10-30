"""Bounded-output AutoLedger verification; detailed output stays in ignored build logs."""
import argparse
import json
from datetime import datetime
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parents[1]
LOGS = ROOT / "app/build/reports/verification"


def built_apk(variant):
    directory = ROOT / "app/build/outputs/apk" / variant
    metadata = json.loads((directory / "output-metadata.json").read_text(encoding="utf-8"))
    elements = metadata["elements"]
    if len(elements) != 1:
        raise ValueError(f"Expected one universal APK for {variant}")
    apk = (directory / elements[0]["outputFile"]).resolve()
    if apk.parent != directory.resolve() or not apk.is_file() or apk.suffix != ".apk":
        raise ValueError(f"Invalid or missing APK output for {variant}")
    return apk


def run_logged(command, label, env, dry_run=False, require_instrumentation=False):
    if dry_run:
        print(subprocess.list2cmdline([str(part) for part in command]))
        return
    LOGS.mkdir(parents=True, exist_ok=True)
    log = LOGS / f"{datetime.now():%Y%m%d-%H%M%S-%f}-{label}.log"
    with log.open("w", encoding="utf-8") as stream:
        result = subprocess.run(command, cwd=ROOT, env=env, stdout=stream,
                                stderr=subprocess.STDOUT, text=True, check=False)
    output = log.read_text(encoding="utf-8", errors="replace")
    passed = result.returncode == 0
    if require_instrumentation:
        passed = passed and bool(re.search(r"^OK \([1-9]\d* tests?\)\s*$", output, re.M))
        passed = passed and "FAILURES!!!" not in output and "INSTRUMENTATION_FAILED" not in output
    print(f"{label}: {'PASS' if passed else 'FAIL'}; exit={result.returncode}; log={log}")
    for line in output.splitlines():
        if re.search(r"BUILD (SUCCESSFUL|FAILED)|^APK:|^AAB:|^OK \(|^Time:|tests completed|testDebugUnitTest UP-TO-DATE", line):
            print(line)
    if not passed:
        print("\n".join(output.splitlines()[-24:]))
        raise SystemExit(result.returncode or 1)


def summary():
    files = list((ROOT / "app/build/test-results/testDebugUnitTest").glob("TEST-*.xml"))
    if not files:
        print("No local XML results found.")
    else:
        counts = dict.fromkeys(("tests", "failures", "errors", "skipped"), 0)
        for path in files:
            suite = ET.parse(path).getroot()
            for key in counts:
                counts[key] += int(suite.get(key, "0"))
        print("Local XML (may be cached or filtered):", counts)
        print("Newest XML:", datetime.fromtimestamp(max(p.stat().st_mtime for p in files)).isoformat())
    lint = ROOT / "app/build/reports/lint-results-debug.txt"
    if lint.exists():
        lines = lint.read_text(encoding="utf-8", errors="replace").splitlines()
        print("Lint:", next((line for line in reversed(lines) if re.search(r"\d+ errors?, \d+ warnings?", line)), "see report"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="mode", required=True)
    local = sub.add_parser("local")
    local.add_argument("tasks", nargs="+", help="Gradle task names; e.g. test lint assembleDebug")
    local.add_argument("--tests", action="append", default=[])
    local.add_argument("--dry-run", action="store_true")
    device = sub.add_parser("device")
    device.add_argument("--serial", default="emulator-5554")
    device.add_argument("--adb", type=Path, default=Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk/platform-tools/adb.exe")
    selection = device.add_mutually_exclusive_group(required=True)
    selection.add_argument("--classes", help="Comma-separated fully qualified classes or class#method")
    selection.add_argument("--full", action="store_true", help="Existing full suite plus separately sequenced process recovery")
    device.add_argument("--install", action="store_true", help="Update both debug APKs; never uninstall or clear data")
    device.add_argument("--dry-run", action="store_true")
    sub.add_parser("summary")
    args = parser.parse_args()
    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".android-local")
    if "JAVA_HOME" not in env or not Path(env["JAVA_HOME"]).exists():
        default_jbr = Path(r"C:\Program Files\Android\Android Studio\jbr")
        if default_jbr.exists():
            env["JAVA_HOME"] = str(default_jbr)
            env["PATH"] = str(default_jbr / "bin") + os.pathsep + env.get("PATH", "")
    if args.mode == "summary":
        summary()
    elif args.mode == "local":
        if any(not re.fullmatch(r"[\w:]+", task) for task in args.tasks):
            parser.error("Expected Gradle task names, not shell expressions or flags")
        if args.tests and not any(task.endswith("testDebugUnitTest") for task in args.tasks):
            parser.error("--tests requires testDebugUnitTest")
        if any(not re.fullmatch(r"[\w.*]+", item) for item in args.tests):
            parser.error("Invalid test selector")
        command = [str(ROOT / "gradlew.bat"), "--offline", "-g", str(ROOT / ".gradle-local")]
        for task in args.tasks:
            command.append(task)
            if task.endswith("testDebugUnitTest"):
                for item in args.tests:
                    command.extend(["--tests", item])
        run_logged(command, "local", env, args.dry_run)
        if not args.dry_run:
            summary()
    else:
        if args.classes and not re.fullmatch(r"[\w.#]+(?:,[\w.#]+)*", args.classes):
            parser.error("Invalid instrumentation selector")
        process_test = "com.hipeteam.autoledger.InterruptedRestoreProcessTest"
        if args.classes and process_test in args.classes:
            parser.error("Process recovery needs separate processes; use --full or Verify-DeviceRegression.ps1 -ProcessRecoveryOnly")
        adb = [str(args.adb), "-s", args.serial]
        if args.install:
            for variant in ("debug", "androidTest/debug"):
                run_logged(adb + ["install", "-r", str(built_apk(variant))], "install", env, args.dry_run)
        if args.full:
            run_logged(["powershell.exe", "-NoProfile", "-File", str(ROOT / "scripts/Verify-DeviceRegression.ps1"),
                        "-Serial", args.serial, "-Adb", str(args.adb)], "device-full", env, args.dry_run)
        else:
            run_logged(adb + ["shell", "am", "instrument", "-w", "-r", "-e", "class", args.classes,
                             "com.hipeteam.autoledger.debug.test/androidx.test.runner.AndroidJUnitRunner"],
                       "device-targeted", env, args.dry_run, require_instrumentation=True)


if __name__ == "__main__":
    main()
