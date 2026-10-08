# AutoLedger device acceptance

## Six improvements — 2026-10-05

**155 local / 85 full emulator / 7 isolated OPPO encrypted-storage tests passed.** Full runner evidence: `six-improvements-emulator-final.txt` (170.974 s); physical evidence: `six-improvements-physical-storage.txt` (375.966 s including a period without progress until opening the UI). Physical tests use dedicated database/key files; actual financial history was not restored/replaced for testing. Backup contracts, health/backup UI and native lock/screenshot recreation tests passed. Battery diagnostics smoke ran 10 seconds on USB power; this is not a battery-savings measurement. See [complete status, backup format, measurements and remaining acceptance](SIX_IMPROVEMENTS.md).

## Performance and logic review — 2026-10-05

**146 local tests / 74 direct emulator tests passed**; native runner time 58.427 seconds. Evidence: `app/build/reports/device-acceptance/performance-logic-review-instrumentation.txt`. Offline debug/test/unsigned release builds passed; lint 0 errors/1 existing UseKtx warning. Shared contracts cover duplicate-write avoidance and cleanup across batches with retained financial fields/evidence. Local UI tests cover controlled read failures and user-triggered retry. Synthetic in-memory Room measurements at 10,000 records are approximately 3.04 ms first page, 2.58 ms page 190 and 5.79 ms aggregates. No battery reduction or physical SQLCipher latency is claimed. See [detailed review](PERFORMANCE_LOGIC_REVIEW.md).

## Preview and encrypted-storage verification — 2026-10-05

Offline test/debug/instrumentation/unsigned release builds passed with **141 local tests, 0 failures/errors/skips; 0 lint errors/1 UseKtx warning**. Direct emulator instrumentation passed **72 tests** in 63.069 seconds, including six SQLCipher/Keystore storage tests and bounded preview/filter/pagination contracts. Evidence: `app/build/reports/device-acceptance/preview-storage-instrumentation.txt`. This verifies synthetic storage migration and key-failure behavior; app-lock authentication/lifecycle, physical OEM delivery and signed-release acceptance remain pending. See [current status](CONTINUATION_STATUS.md).

## Continuation verification ? 2026-10-05

Offline debug/test/unsigned release builds and lint passed: **134 local tests, 0 failures/errors/skips; 0 lint errors/1 UseKtx warning**. Updated APKs installed on emulator-5554; direct instrumentation passed **64 tests** in 43.833 seconds. Evidence: `app/build/reports/device-acceptance/continuation-instrumentation.txt`. New shared contracts cover durable capture before parsing, recovery through a fresh repository and a 60-event burst across pending batches. Full-row checkbox/radio controls and chart selected semantics improve accessibility. Real notification delivery, physical/OEM lifecycle, burst callback memory limits and signed release acceptance remain outstanding; see [current status](CONTINUATION_STATUS.md).

## Latest dependency verification — 2026-10-04

Final debug/test APKs installed on Pixel_7 (`emulator-5554`); **62/62 native tests passed** in 75.938 seconds, including Compose v2 UI tests, recreation, save retries and Room contracts. Evidence: `app/build/reports/device-acceptance/dependency-upgrade-final-instrumentation.txt`. App reopened after verification.

Final offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` passed with **130 local tests, 0 failures/errors**, and **0 lint errors/0 warnings**. No lint baseline, disabled check or suppression was added. Evidence: `app/build/reports/dependency-upgrade-final.txt`, `app/build/reports/lint-results-debug.xml` and JUnit XML reports.

Kotlin and the Compose compiler are aligned at 2.4.20 through the version catalog and root buildscript classpath, following the [AGP built-in Kotlin upgrade mechanism](https://developer.android.com/build/releases/agp-9-0-0-release-notes#upgrade-to-a-higher-kgp-version). Coroutines is 1.11.0. Updated AndroidX versions: Room 2.8.5, DataStore 1.2.1, Core 1.19.1, Lifecycle 2.11.0, Activity 1.13.0, Compose BOM 2026.09.00, test core 1.7.0, test JUnit 1.3.0 and Espresso 3.7.0. Compose UI tests use the v2 rule API. IngestionViewModel now requires the lifecycle-owned SavedStateHandle instead of defaulting to a test-only constructor; existing production and test callers already pass it explicitly.

The earlier network blocker is resolved for Gradle: its normal repository resolution downloaded the artifacts successfully even though curl still failed through its configured proxy. Updated metadata exposed additional AndroidX notices; those versions were upgraded and tested as well. An initial classes.jar lock cleared after stopping the Gradle daemon. The final run retains a third-party DataStore/protobuf Unsafe notice under JDK 25; this is a JVM runtime notice, not an Android lint finding. Release APK remains unsigned.

## Warning cleanup — 2026-10-04

Updated debug/test APKs installed on Pixel_7 (`emulator-5554`); direct instrumentation passed **62/62 tests** in 51.515 seconds. Runner evidence: `app/build/reports/device-acceptance/warning-cleanup-instrumentation.txt`. App reopened after testing.

Removed 17 obsolete string keys from all three resource locales and updated the cached dependency versions: Core KTX 1.16.0, Lifecycle 2.9.4 and Activity Compose 1.8.2. Offline `test lint assembleDebug assembleDebugAndroidTest` passed with **130 local tests, 0 failures**, and **0 lint errors/2 warnings**, down from 24 warnings. Default, English and Vietnamese string key sets still match.

Both remaining warnings are `NewerVersionAvailable`: Kotlin Compose 2.2.10 → 2.4.20 and Coroutines 1.10.2 → 1.11.0. The newer artifacts are absent from both local Gradle caches. Maven retrieval failed through proxy 127.0.0.1 (`curl` error 7), so these upgrades have not been applied or validated. Lint checks remain enabled; no baseline or suppression hides either notice. Once repository access is restored, upgrade the Kotlin compiler and Compose plugin together and verify compatibility before updating Coroutines.

## Latest verification — selection code review, 2026-10-04

Pixel_7 was restarted after stopping the stale emulator process 9068. Android boot completed and ADB reported `emulator-5554` online. Updated debug and instrumentation APKs were installed with `adb install -r`. Direct instrumentation finished with **OK (62 tests)** in 46.26 seconds; the app was reopened afterward. Evidence: `app/build/reports/device-acceptance/selection-review-instrumentation.txt`.

Offline `test lint assembleDebug assembleDebugAndroidTest` passed: **130 local tests, 0 failures**; lint **0 errors/24 warnings**. This includes transfer selection/pagination, description overrides including explicit empty values, invalidated outgoing selections, timezone recreation, history date presets/calendar, rule templates and write-failure retry. Native source selection coverage checks UI behavior without installing or verifying real bank apps.

Review improvements: transfer choice queries now read six display fields rather than complete entities containing raw notification evidence. No schema change. Bank application suggestions use cached brand expressions with word boundaries to exclude misleading substring matches; suggestions still require user confirmation and are not identity verification. Native tests use synthetic fixtures. Real bank delivery, OEM background behavior and signed release acceptance remain outstanding.

## Local verification — transaction selection, 2026-10-04

Offline `test lint assembleDebug assembleDebugAndroidTest` passed: **128 local tests, 0 failures**; lint reports **0 errors/24 warnings**. Debug and instrumentation APKs compile successfully. No ADB device was connected, so the updated native selection tests have not been executed in this run. Earlier device results below describe earlier app versions.

Manual transfer selection uses outgoing/incoming transaction lists with 30-row pages and matching amount/currency. Shared Room tests cover pagination, ignored/linked rows, wrong amount/currency, and invalidated outgoing selection: incoming choices disappear when the selected outgoing transaction is ignored, linked or has the wrong direction. The empty-list UI test confirms no ID input and disabled confirmation. Existing native coverage checks retained selections after write failure/recreation and retry; it remains pending device execution for this version.

The workspace also contains source, timezone, date and rule selection changes. The complete local suite passes, but this record does not establish real bank delivery or native acceptance of those changes. The dashboard navigation test was updated for the current summary: income and gross expenses are always shown, while the refund/net-expense line is conditional.

## Latest emulator and physical-device verification ? progress-review fixes, 2026-10-03

**53/53 direct instrumentation tests passed on each device**, using the same updated debug and test APKs installed with `adb install -r`.

| Device | Android | Final runner result | Duration |
| --- | --- | --- | --- |
| Pixel 7 AVD, `emulator-5554`, x86_64 | 13 / API 33 | `OK (53 tests)` | 38.086 s |
| OPPO CPH2023, `10f1e53f` | 13 / API 33 | `OK (53 tests)` | 47.381 s |

Offline debug/test builds and lint passed (0 errors, 8 dependency warnings). The implementation verification has 118 passing local tests. The app was reopened on both devices after testing; original app languages, timezone and physical-device stay-awake setting were restored.

Added five native `ProgressReviewUiTest` acceptance tests: category/rule SQLite write failures retain entered fields and errors through activity recreation, retry saves one fixture, an invalid timezone can be corrected, invalid transfer IDs survive recreation and corrected synthetic IDs link successfully, and an isolated in-memory category-table read failure recovers through the retry button. All Room contracts, notification review UI tests and language switching contracts also pass. Persistent fixtures are uniquely named, write-failure triggers apply only to those fixtures, and cleanup removes only test fixtures. The read-failure test modifies only an isolated database.

The first physical run had five failures while the phone was asleep or Compose was temporarily unavailable during locale recreation. The test-only `KeepDeviceAwakeRule` now wakes the display and keeps test activities awake; locale/recreation waits tolerate the temporary missing Compose hierarchy. It unregisters its callbacks and clears its window flags afterward, without changing the user's screen timeout. Both full suites then passed. The initial result remains in `app/build/reports/device-acceptance/progress-review-physical-initial-screen-off.txt`.

Final logs: `app/build/reports/device-acceptance/progress-review-instrumentation.txt` and `progress-review-physical-instrumentation.txt`. Visually inspected screenshots in that directory include emulator and physical `progress-category-save-error`, `progress-rule-save-error` and `progress-catalog-read-error` PNGs, with device prefixes. The dialogs show retained fields, readable inline errors and usable retry/save controls in emulator light mode and physical dark mode. Timezone and transfer error screenshots were also collected.

Single-run synthetic 2,000-record in-memory Room measurements are recorded in `progress-review-emulator-performance.json` (history 2.21 ms, aggregate 1.89 ms) and `progress-review-physical-performance.json` (history 48.57 ms, aggregate 19.54 ms). These are not disk, battery or sustained performance benchmarks.

Activity recreation is covered. Real bank notification delivery, OEM background/reboot behavior, OS process-kill restoration, document-provider checks and signed release installation/upgrade still require the manual acceptance matrix below. Automated success on the physical phone does not complete those separate checks.

## Latest local verification — progress-review fixes, 2026-10-03

**118 local tests passed, 0 failures/errors/skipped.** Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeded. Lint reports 0 errors and 8 dependency update warnings (6 `GradleDependency`, 2 `NewerVersionAvailable`); the warnings count is specific to this offline run. The first full run rebuilt debug/instrumentation/unsigned release artifacts and passed 117 tests. After adding the direct UI read-recovery regression, the final run executed all 118 local tests and reused the unchanged APK build outputs.

New coverage includes controlled SQLite category/rule write failures, retaining entered fields and error state after activity recreation, retry creating one record, correcting an invalid timezone, preserving rejected transfer IDs, and a controlled category-table read failure that recovers through the UI retry button after table restoration. The test databases contain synthetic data. Two flow tests cover read error/retry and cancellation; the shared Room contracts preserve archived historical categories, overrides, report/export values and rules across replay/history application, reject new assignments to hidden categories, and resume rules without enabling explicitly disabled rules.

Evidence: `app/build/test-results/testDebugUnitTest/TEST-com.hipeteam.autoledger.CatalogUiTest.xml` (5 tests), `TEST-com.hipeteam.autoledger.CatalogReadStateTest.xml` (2 tests), `TEST-com.hipeteam.autoledger.LedgerRepositoryTest.xml` (20 tests), full JUnit XML and `app/build/reports/lint-results-debug.xml`. APKs: `app/build/outputs/apk/debug/app-debug.apk`, `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`, `app/build/outputs/apk/release/app-release-unsigned.apk`.

At the time of this local-only run, `adb devices -l` returned no connected devices. Native verification subsequently completed on both devices as recorded above. Activity recreation tests do not establish OS process-kill or force-stop restoration. Real bank notification delivery, physical-device acceptance and signed release installation/upgrade remain outstanding.

## Latest verification — general catalog groups, 2026-10-03

**109 local tests and 46 API 33 instrumentation tests passed.** Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeded; lint has 0 errors and 14 dependency warnings. Both APKs were installed on Pixel 7 API 33.

Quick choices now derive from the catalog, with one entry per category. UI contracts use Food and Transport instead of Lunch/Coffee/Taxi, verify saved category/type/description, optional notes, recreation and Other without typing. Added contracts cover unique category choices, refund typing and legacy draft purpose-key restoration. Removed 14 obsolete labels; 311 string keys match across Vietnamese/default/English.

Evidence: `app/build/reports/device-acceptance/general-catalog-instrumentation.txt` (`OK (46 tests)`), `general-catalog-review.png` (visually inspected), local JUnit XML and lint reports. Existing stored transactions were not recategorized.

## Latest verification — catalog options, 2026-10-03

**107 local tests passed; 46 direct instrumentation tests passed** on Pixel 7 API 33. Offline debug, test and optimized unsigned release builds passed; lint reports 0 errors and 14 dependency warnings. Both updated APKs were installed.

Coverage includes Other confirmation without text fields, optional note preservation, selected expanded options remaining visible after collapse, draft restoration, expense/income catalog groups and repeatable default-category seeding that preserves disabled/custom categories. The existing amount-validation, replay, accounting and localization contracts also passed. Resources contain 325 matching string keys plus localized plurals.

Evidence: `app/build/reports/device-acceptance/catalog-options-instrumentation.txt` (`OK (46 tests)`), `catalog-other-review.png`, local JUnit XML and lint reports. The Other screenshot was inspected on the emulator. An initial native run failed to obtain a screenshot frame during locale recreation; the capture helper now retries briefly, and the full rerun passed. This was a test capture failure, not a booking failure.

## Latest verification — full source review, 2026-10-03

**103 local tests: 0 failures/errors. 44 direct instrumentation tests passed** on Pixel 7 API 33. Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeded; the subsequent settings regression also passed with `test lint`. Lint: 0 errors, 14 dependency update warnings. Updated APKs were installed and the app reopened after testing. Tests used synthetic fixtures.

Evidence: `app/build/reports/device-acceptance/full-review-instrumentation.txt` (`OK (44 tests)`), `full-review-performance.json`, local JUnit XML and lint reports. The 2,000-row synthetic in-memory Room run measured history **1.94 ms** and aggregation **2.03 ms**; these are single-run emulator measurements, not disk or battery benchmarks. Real bank delivery and physical-device acceptance remain pending. [Full findings](FULL_SOURCE_REVIEW.md).

The following sections retain earlier acceptance milestones and the outstanding manual matrix.

Status: partially completed. A Pixel 7 API 33 x86_64 emulator is now connected as `emulator-5554`. App installation/launch, OS notification-access grant, dashboard/chart layout and refund-tab interaction were checked. The 27 Room contracts passed through direct ADB instrumentation after correcting the shared performance report path for Android app-private cache storage. Local simulation does not verify Android notification delivery or document-provider behavior.

SDK Manager in the restricted session could not download package manifests; the emulator was subsequently provisioned by the user. Gradle's offline connected-test task could not resolve `com.android.tools.utp:gradle-work-action:32.4.1`. The existing instrumentation APK can be installed and run directly:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5554 shell am instrument -w -r com.hipeteam.autoledger.test/androidx.test.runner.AndroidJUnitRunner
```

Evidence: `app/build/reports/device-acceptance/instrumentation.txt`, `dashboard.png` and `charts.png`. Instrumentation prints `OK (27 tests)` on success; an ADB process exit code alone does not establish test success. Local tests now include category selection and expense/refund separation: 69 passed, 0 failures/errors. Synthetic 2,000-record emulator reads measured history 3.13 ms and aggregation 2.11 ms in one in-memory run; these are not physical-device or sustained throughput measurements. Real bank delivery and the remaining manual rows below are still pending.

Use an Android 13/API 33 or newer test device. Record device model, Android version, app version, source app versions and reporting timezone with the results. Use test data for deletion checks.

## Install and automated device contracts

From the project directory in PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_USER_HOME = Join-Path (Get-Location) '.android-local'
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat -g .gradle-local connectedDebugAndroidTest
```

Proceed when the selected device is listed as `device`, rather than unauthorized/offline. If multiple devices are connected, select the intended device explicitly. Instrumentation results are under `app/build/reports/androidTests/connected/`.

## Manual checks

| Check | Action | Expected result |
| --- | --- | --- |
| Permission | Open notification access from Settings; grant, revoke, then grant again | Access state updates on return; revoked access never appears as connected capture |
| Capture boundary | Enable one exact financial source package; receive notifications from it and an unrelated app | Only the selected source is persisted; disabling it stops new capture and keeps history |
| Known format | Receive a notification matching an observed supported fixture | Raw evidence exists before the normalized transaction; amount, direction and source match; timestamp fallback is visible when applicable |
| Unsupported input | Receive an unverified layout, marketing notification or group summary from the selected source | No guessed transaction; eligible unsupported samples remain inspectable; authentication content is excluded |
| Reconnect | Disconnect access, leave an eligible notification active, then reconnect | Active notification recovery is idempotent; dismissed notifications are not promised recoverable |
| Repeated delivery | Reconnect with an already imported notification active | No extra transaction for the same delivery; independent equal transactions remain distinct |
| Background behavior | Test screen-off, normal process recreation, reboot and the device's battery restrictions | Record capture/reconnect behavior and any gaps; force-stop can require reopening the app |
| Edit and replay | Edit category/description, ignore a transaction, then reprocess its raw sample | Overrides and ignored status survive; dashboard and history show effective values |
| Transfer | Confirm ownership and link opposite equal-value legs, then unlink | Both records remain; confirmed pair is excluded from totals; unlink restores effective classification |
| Export | Export selected month and all records to a local document provider; cancel a separate export | UTF-8 Vietnamese text and edited values survive; scope is correct; cancellation leaves stored data unchanged |
| Provider failure | Cancel or interrupt document writing | Controlled UI outcome; any partial file is not described as a complete backup |
| Raw deletion | Delete raw evidence, then run confirmed retention cleanup | Normalized history remains; removed evidence is unavailable; remaining linked evidence is preserved |
| Delete-all | Confirm deletion while capture is enabled | Sources are disabled; history/raw/rules/relations clear; defaults return; stale callbacks do not repopulate history |
| Storage failure | On an expendable emulator/device, exercise a controlled database write failure | Capture error is visible; listener/app stays responsive; no claim of preserving failed writes |
| Scale | Load a representative test dataset and navigate/filter/export on the device | Record latency, responsiveness and memory; simulation timings are not device measurements |

## Result record

### Option-first notification review — 2026-10-03

Final results: **99 local tests and 42 direct API 33 instrumentation tests pass**. Offline debug/test/unsigned release builds pass; lint has **0 errors/14 dependency warnings**. Updated debug app is installed on Pixel 7 API 33 and reopened after testing.

The native fast-path test selects 50,000 VND and Coffee, verifies that no editable text field is present and no transaction is booked yet, then confirms and verifies stored money/category/purpose. Native correction testing still rejects zero amounts and preserves options across activity recreation. Local tests cover Other revealing description input, preserving typed notes when returning to a preset, new ViewModel draft restoration, and income/refund-specific options with unchanged selected money. Inspected screenshot: `app/build/reports/device-acceptance/option-first-review.png`; runner: `option-first-instrumentation.txt`. Fixtures are synthetic and cleaned after the tests.

### Review fixes — 2026-10-03

**97 local and 41 direct device instrumentation tests pass** after schema 4 and review fixes. Installed over the existing Pixel 7 API 33 app; migration opens successfully. New shared contracts prevent manual revision duplication after evidence deletion/retention and verify CSV snapshot consistency during provider writes. Native UI checks preset changes and activity recreation; local testing additionally rebuilds a ViewModel/dialog from saved state with amount and edited notes preserved. Migration 1→4, 2→4 and manual-event backfill 3→4 pass locally. Build/test/lint/unsigned release tasks pass offline; lint has **0 errors/14 dependency warnings**.

Runner: `app/build/reports/device-acceptance/review-fixes-instrumentation.txt`; inspected updated `manual-entry-options.png`. Fixtures are synthetic and removed after native tests. Physical bank delivery and actual OS process-kill restoration remain separate device acceptance items; local saved-state reconstruction is not described as a full process-kill device test.

### Faster notification review — 2026-10-03

**92 local tests and 39 direct instrumentation tests pass** on Pixel 7 API 33. The native manual-review test applies a 50,000 VND expense/Food draft, verifies that applying does not book a transaction, rejects zero amounts, selects the Coffee preset, confirms once and verifies idempotent recapture. Local tests also verify that reapplying suggestions and selecting presets preserve a user-entered amount. Ambiguous amounts, promotional/refund/fee cues and a Vietnamese normalization collision have regression coverage.

Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` passes; lint has **0 errors, 14 dependency warnings**. Updated debug and instrumentation APKs were installed. Inspected screenshots: `app/build/reports/device-acceptance/quick-review-hint.png` and `manual-entry-options.png`; runner evidence: `quick-review-instrumentation.txt`. All fixtures are synthetic and removed after testing. Real bank delivery remains a separate acceptance item.

### Language support — 2026-10-03

**39 direct instrumentation tests pass** after adding native per-app language switching. Tested Vietnamese/English/system default, recreation and unchanged source/category/time-zone values. English persists after force-stop/reopen; Vietnamese restored after QA. Screenshots and runner evidence are described in [LOCALIZATION.md](LOCALIZATION.md). Local suite now has **89 passing tests**; offline debug/test/release builds pass and lint remains **0 errors, 14 dependency warnings**.

### Manual notification confirmation — 2026-10-03

Installed updated debug APK over the existing Pixel 7 API 33 installation. Database schema 3 upgrade opens successfully. **38 direct Android instrumentation tests passed**, including 37 Room contracts and one native Compose test that reviews a synthetic unclear MoMo notification, rejects missing/zero amounts, selects expense/50,000 VND/Food, saves and verifies idempotent recapture. The fixture is inserted through the repository and removed after the test; this does not verify notification delivery from MoMo itself and does not enable financial sources.

Local suite: **84 tests passed**. Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeds; lint has **0 errors, 14 dependency warnings**. Schema 1→3 and 2→3 migration contracts pass locally. The standard connected Gradle task still needs an uncached UTP artifact, so device execution uses `adb shell am instrument` and checks the runner's `OK (38 tests)` result.

Artifacts: `app/build/reports/device-acceptance/instrumentation.txt`, `notification-review.png`, `manual-entry.png`, `manual-entry-options.png`. Original bank/OEM delivery, revoked permission recovery, document-provider failure and storage failure remain separate acceptance items in the matrix.

For each row, record PASS/FAIL/NOT RUN, observed behavior and sanitized evidence. Record notification omissions explicitly. Never include credentials, OTPs or unredacted financial samples in reports.

Release signing and publication remain separate tasks. The current release APK is unsigned; passing debug acceptance does not verify a signed release installation or upgrade.
