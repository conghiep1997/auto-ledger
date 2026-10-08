# Continuation verification — 2026-10-08

Continued from the dashboard-chart and planning implementation. No production Kotlin changes were required by this regression run.

## Results

- Fresh `testDebugUnitTest --rerun`: 191 tests, 0 failures, 0 errors, 0 skipped.
- Full Pixel 7 API 33 emulator instrumentation: 106 tests passed, including planning, learned sources, reports and existing repository/UI contracts.
- Interrupted restore: preparation and recovery assertion each passed in separate instrumentation processes, with force-stop and MainActivity relaunch between them.
- Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease`: successful. The initial local test task reused its previous results; the separate `--rerun` above executed tests freshly.
- Lint: 0 errors, 1 existing UseKtx warning. Release APK is unsigned.
- Debug and instrumentation APKs installed successfully as updates using the existing workspace debug keystore.

## Runner fix

Windows PowerShell with `ErrorActionPreference = Stop` aborted on harmless emulator graphics output written to ADB stderr. `scripts/Verify-DeviceRegression.ps1` now captures native diagnostics with `Continue` scoped to the instrumentation invocation, restores the prior preference in `finally`, and validates both the captured exit code and `OK (N tests)` result. The complete run above verifies this path; genuine failed instrumentation still fails the runner.

Use the workspace Android home to preserve debug signing identity when building updates:

```powershell
$env:ANDROID_USER_HOME = Join-Path (Get-Location) '.android-local'
.\gradlew.bat --offline -g .gradle-local test lint assembleDebug assembleDebugAndroidTest assembleRelease
.\gradlew.bat --offline -g .gradle-local testDebugUnitTest --rerun
.\scripts\Verify-DeviceRegression.ps1
```

Install both generated debug APKs on the selected emulator before invoking the runner. Device logs are under `app/build/reports/device-acceptance/`: `extended-sources-full-regression-final.txt`, `restore-process-prepare.txt`, and `restore-process-assert.txt`. Local XML reports are under `app/build/test-results/testDebugUnitTest/`.

## Remaining acceptance

Real bank-format coverage, OEM background delivery, physical biometric/provider behavior, signed upgrades and target-OS compatibility still require acceptance. Emulator regression and successful unsigned builds do not establish those outcomes.
