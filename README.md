# AutoLedger

Android local-first personal finance app. Package `com.hipeteam.autoledger`, minSdk 33, compile/targetSdk 37. Kotlin/Compose, Room/DataStore, manual DI, Repository/Flow/ViewModel. No backend, credentials, SMS/Accessibility access, scraping or Internet permission.

## Implemented

- Follow-up UI review and project skills (2026-10-08): planning now uses localized currency/category helpers; nested account review has one visible Back action. Added reusable UI-review/verification skills and `scripts/verify.py` for focused checks with bounded logs. 192 local / 5 focused native / 6 verifier tests passed. See [review and skill record](docs/REVIEW_AND_SKILLS_2026_10_08.md).

- Navigation cleanup (2026-10-08): dedicated Plans tab; category/rule and account management grouped in Settings; security controls first; current-page headings, direct source setup, bell navigation and Android Back handling. See [navigation details](docs/NAVIGATION_UPDATE.md).

- Shared income/expense summary and privacy (2026-10-08): one responsive card measures amount text before choosing columns or rows; visibility defaults to hidden for users without a saved preference. Existing eye controls hide related Overview/planning amounts together. See [privacy scope](docs/SUMMARY_PRIVACY.md).

- Continuation verification (2026-10-08): **191 freshly executed local tests / 106 emulator tests / 2 separately sequenced process-recovery checks passed**. Debug/test/unsigned release builds pass; lint 0 errors/1 existing warning. Fixed the Windows PowerShell device runner to tolerate native diagnostic stderr while retaining exit-code and test-result validation. See [verification record](docs/CONTINUATION_2026_10_08.md).

- Dashboard charts and adaptive layout: income/expense bars, spending line chart, interval-specific history navigation and responsive layouts with large-text support. See [implementation and evidence](docs/UI_CHARTS_IMPLEMENTATION.md).

- Budgets, recurring entries and durable confirm-and-learn recovery: monthly limits, explicitly confirmed recurring transactions, schema 5 migrations and encrypted backup format 2. See [implementation and boundaries](docs/FEATURE_PLANNING_IMPLEMENTATION.md).

- Learned-source improvements (2026-10-07): Confirm and learn directly from review, optional labelled variable fields and read-only preview of up to 50 same-app notifications before saving. Preview becomes invalid after sample/configuration edits. Existing templates remain compatible. **181 local / 9 targeted emulator tests passed**, with the two final source UI tests rerun successfully; debug/test/unsigned release builds pass, lint 0 errors/1 existing warning. See [usage and verification](docs/EXTENDED_SOURCES.md).

- Full regression continuation (2026-10-07): **96 emulator tests and 2 separately sequenced process-recovery steps passed** after updating UI test navigation and source cleanup. Local verification reused 179 passing tests; debug/test/unsigned release builds pass, lint 0 errors/1 existing warning. Repeatable device runner: `scripts/Verify-DeviceRegression.ps1`. See [verification and remaining acceptance](docs/EXTENDED_SOURCES.md#verification).

- Extended notification sources (2026-10-07): opt-in bank/card/wallet apps, offline common-format recognition and learned template fingerprints. Standard parsers retain priority; ambiguous/non-booking messages stay in review. Source configuration, reprocessing, deduplication and encrypted-history restore are covered by new tests. See [usage and boundaries](docs/EXTENDED_SOURCES.md).

- APK-inspired improvements (2026-10-07): independent manual income/expense/refund entry, named cash sources and account-history navigation, quick income/expense filters, persisted dashboard amount hiding and day/week/month/year/custom-period reports with matching history/CSV ranges. **165 local / 3 targeted Pixel 7 tests passed**; debug/instrumentation builds pass, lint 0 errors/1 existing warning. See [implementation and verification](docs/APK_INSPIRED_IMPROVEMENTS.md).

- Backup review fixes: destination selection precedes password entry; interrupted restore recovers source settings through a durable SQLite journal; export/import enforce the same total row limit. **157 local tests / 12 targeted emulator tests pass**, plus an actual force-stop/relaunch recovery check. See [review fixes and evidence](docs/SIX_IMPROVEMENTS.md#post-review-fixes).

- Six improvements (2026-10-05): capture health, persisted month/filters, on-device SQLCipher benchmark/battery diagnostics, focused-window authentication delivery, password-encrypted restorable backup and reviewed parser-sample preparation. **155 local / 85 emulator / 7 isolated OPPO storage tests pass**; real biometric/overnight battery/provider acceptance and new parser variants remain pending. See [implementation and acceptance](docs/SIX_IMPROVEMENTS.md).

- Performance/logic review (2026-10-05): handled list-read failures with explicit retry, skipped duplicate capture writes, batched evidence cleanup and guarded transfer timestamp overflow. **146 local / 74 emulator tests pass**; synthetic 10,000-record benchmark added. Offline debug/test/unsigned release builds pass; lint 0 errors/1 existing UseKtx warning. See [review and evidence](docs/PERFORMANCE_LOGIC_REVIEW.md).

- Continuation completion (2026-10-05): bounded notification previews with full evidence fetched on opening; SQLCipher storage and optional app lock/screenshot controls. **141 local / 72 emulator tests pass**, including six native encryption/migration tests. App-lock lifecycle acceptance remains pending. See [current status](docs/CONTINUATION_STATUS.md).

- Continuation (2026-10-05): full-row accessible checkbox/radio controls and chart selection semantics; notification evidence commits before a single pending-processing worker is signaled. **134 local tests pass**, offline debug/test/unsigned release builds pass, lint **0 errors/0 warnings**. See [current status and remaining work](docs/CONTINUATION_STATUS.md).

- Dependency warning fix completed (2026-10-04): Kotlin/Compose compiler **2.4.20**, Coroutines **1.11.0** and updated AndroidX dependencies; Compose tests migrated to the v2 API. **130 local tests passed**, debug/test/unsigned release builds passed, lint **0 errors/0 warnings**, with no lint suppression. Gradle successfully downloaded artifacts despite the separate curl proxy failure. See [verification record](docs/DEVICE_ACCEPTANCE.md).

- Warning cleanup (2026-10-04): removed 17 unused string keys across default/Vietnamese/English resources; updated Core KTX to 1.16.0, Lifecycle to 2.9.4 and Activity Compose to 1.8.2. **130 local tests passed**, offline debug/test builds passed, lint reduced from **24 to 2 warnings** (0 errors). Remaining Kotlin Compose/Coroutines update notices require uncached artifacts; Maven access currently fails through the configured proxy. No lint checks were suppressed.

- Latest selection code review (2026-10-04): **130 local / 62 Pixel 7 native tests passed**; offline debug/test builds and lint passed (**0 errors/24 warnings**). Transfer pickers read lightweight display rows without raw notification evidence; bank app suggestions reject misleading name substrings. Updated app installed and reopened on the restarted emulator. See [acceptance evidence](docs/DEVICE_ACCEPTANCE.md).

- Transaction selection for manual internal transfers replaces ID entry, with matching amount/currency, 30-row pages and rejection of ignored or linked selections. Latest offline verification (2026-10-04): **128 local tests passed**, debug/test APK builds passed, lint **0 errors/24 warnings**. No device is connected for updated native acceptance. See [verification record](docs/DEVICE_ACCEPTANCE.md).

- Emulator and physical-device acceptance for the progress-review fixes: **53/53 direct instrumentation tests passed on each device**, Pixel 7 AVD and OPPO CPH2023 (Android 13/API 33). Includes five native tests for save failures/retry, activity recreation, invalid timezone/transfer correction and isolated catalog read recovery. Updated APKs installed on both; error-dialog screenshots inspected. Offline debug/test builds and lint passed (0 errors/8 dependency warnings). See [device acceptance](docs/DEVICE_ACCEPTANCE.md).

- Progress-review fixes: category/rule/manual-transfer/timezone dialogs retain drafts and inline errors until saving succeeds, including activity recreation; data-action confirmations use the same completion state and keep batch cancellation available. Catalog read failures expose retry. Hiding categories preserves historical assignments and rules through replay/history application, while related rules pause for new transactions until re-enabled. **118 local tests passed**, offline debug/instrumentation/unsigned release builds passed, lint **0 errors/8 dependency warnings**. No ADB device was connected for this verification; earlier native results below are historical. See [review follow-up](docs/FULL_SOURCE_REVIEW.md) and [verification record](docs/DEVICE_ACCEPTANCE.md).

- General catalog choices now share the category list and localized labels: Food, Transport, Shopping, Bills, Health and other broad groups replace activity-specific presets. Refunds use the corresponding expense categories while keeping their refund type. Older saved purpose keys restore to the same category. **109 local / 46 native tests passed**; offline builds passed, lint 0 errors/14 dependency warnings.

- Catalog-based quick review: 19 built-in categories grouped by expense/income/other, separate groceries and expanded income/refund choices. **Other requires no typing**; notes/category/time are optional expanded details. Recent expense categories are prioritized and selected choices remain visible when collapsed. Existing categories and historical assignments are preserved. **107 local / 46 native tests passed**, offline builds passed, lint 0 errors/14 dependency warnings. See [user guide](docs/USER_GUIDE.md).

- Full-source review: deduplicated settings/listener scans, serialized pending recovery, guarded replay direction overrides, batched rule preparation and skipped unchanged category writes. **103 local/44 API 33 device tests pass**; offline debug/test/unsigned release builds pass, lint 0 errors/14 dependency warnings. See [full review and remaining priorities](docs/FULL_SOURCE_REVIEW.md). Counts below record earlier milestones.

- Earlier option-first review milestone: select the detected amount and a purpose, then confirm without typing. Includes income/refund options and enabled custom categories. **99 local/42 device tests passed** at this milestone. The catalog update above supersedes its Other/description behavior.

- Review fixes: manual-event deduplication survives raw cleanup (schema 4), numeric suffix/failure/sign-conflict suggestions are rejected, changed presets update generated notes, Android saved-state drafts restore, and CSV uses a consistent private snapshot. **97 local/41 API 33 device tests pass**; offline builds pass and lint has **0 errors/14 dependency warnings**. Details and migration limits: [review follow-up](docs/CODE_REVIEW_FOLLOWUP.md).

- Faster unclear-notification review: explicit draft suggestions for amount/type/category, six expense-purpose presets, recent categories and expandable date options. Existing input is preserved; booking always requires confirmation. Verified on 2026-10-03: **92 local tests and 39 device tests pass**, lint **0 errors/14 dependency warnings**, offline debug/test/unsigned release builds pass. See [device acceptance](docs/DEVICE_ACCEPTANCE.md).

- Vietnamese/English UI with **Settings → Language** and Android per-app locale persistence. Includes system default, localized money/dates/chart labels/default categories, and offline language switching. Custom category names and transaction evidence remain unchanged. See [localization notes](docs/LOCALIZATION.md).

Latest permissions/security/performance audit and remaining priorities: [review report](docs/SECURITY_PERFORMANCE_REVIEW.md).

- **Cần kiểm tra** inbox for unclear notifications: explicitly choose income/expense/refund/own-account transfer, amount, category and optional purpose/date. Defer or dismiss/restore; manual confirmations survive replay and retain original evidence. **Chưa phân loại** history shortcut simplifies categorizing parsed transactions. See [user guide](docs/USER_GUIDE.md).

- Legitimate Android notification access; only explicitly enabled source apps are captured. TPBank/VIB package mapping is user-confirmed; MoMo is restricted to official `com.mservice.momotransfer`.
- Durable raw inbox, isolated parsers, provenance, safe replay/deduplication, pending recovery and source/status/version-filtered reprocessing with progress/cancellation.
- TPBank observed signed-PS layout, balances/account/reference/time; VIB observed credit-card layout and statement rejection; MoMo v3 real incoming bank-transfer format for Túi Thần Tài.
- Four Vietnamese UI destinations: monthly dashboard, paginated/filterable/searchable history, categories/rules and settings/source/debug management; light/dark theme and responsive dialogs.
- Transaction details, validated type/category/description overrides, ignored status and reset; manual and suggested transfer relation confirmation/undo.
- Room categories/rules with default stable IDs; explicit history application preserves manual edits. Schema 2 with tested non-destructive migration 1→2.
- Monthly timezone-aware income/gross expenses/refunds/net expenses/cash flow and category breakdown; all-period aggregates are independent of recent-list limits.
- Monthly cash-flow comparison bars and interactive category donut with amounts/percentages and separate expense/refund views; charts use actual reporting aggregates and show explicit empty states.
- Unified indigo/teal/orange visual design, grouped monthly summary, wrapping history filters, direction badges and grouped Settings cards. Design references and verification: [docs/UI_DESIGN.md](docs/UI_DESIGN.md).
- CSV export through Android's document picker: selected month or all records, UTF-8 BOM, escaped/formula-safe text, effective values and no raw/account identifiers.
- Raw deletion, explicit 30/90-day cleanup, confirmed delete-all with source reset/default reseeding and stale-capture protection. Automatic cloud/device-transfer backup excluded.

## First use

Install the debug APK, then **Cài đặt → Thiết lập nguồn / xem mẫu**. Grant notification access and enable financial sources. Enter exact TPBank/VIB package IDs; MoMo's package is fixed. Only dedicated financial app packages are supported; mapping a shared SMS app is unsafe because it contains multiple sources. Currently active notifications can be inspected on reconnect; already dismissed notifications cannot be recovered.

Full guide: [docs/USER_GUIDE.md](docs/USER_GUIDE.md). MoMo fixture collection: [docs/MOMO_SAMPLE_COLLECTION.md](docs/MOMO_SAMPLE_COLLECTION.md).

Device acceptance procedure and expected results: [docs/DEVICE_ACCEPTANCE.md](docs/DEVICE_ACCEPTANCE.md).

## Build and verification

Toolchain: installed JDK 25, AGP 9.4.1, Gradle 9.6.0, Kotlin/Compose compiler 2.4.20. The root build explicitly aligns AGP's Kotlin Gradle plugin with the Compose compiler version from the catalog.

```powershell
.\gradlew.bat test lint assembleDebug assembleDebugAndroidTest assembleRelease
.\gradlew.bat connectedDebugAndroidTest
```

The second command requires a connected device/emulator. In restricted workspaces, set `ANDROID_USER_HOME` to `.android-local` and use `-g .gradle-local`; both are ignored. Room schemas are exported in `app/schemas`.

Verification on 2026-10-02: **68 tests passed**, lint **0 errors/14 dependency update warnings**, debug/instrumentation/optimized unsigned release builds successful. UI tests use Robolectric API 33; shared Room contracts also compile for device instrumentation. Reports are under `app/build/reports`; rendered UI screenshots are in `ui-screenshots`, and the synthetic 2,000-record scale check is in `performance/simulated-reads.json`.

Artifacts:

- Debug APK: `app/build/outputs/apk/debug/AutoLedger-v{versionName}-debug.apk`.
- Signed release APK: `app/build/outputs/apk/release/AutoLedger-v{versionName}-release.apk` (requires release signing).
- Review findings/evidence: [docs/CODE_REVIEW.md](docs/CODE_REVIEW.md).

## Supported format boundaries

Unknown/ambiguous notifications remain samples and never create guessed transactions. Full MoMo QR/payment/bank-transfer/refund/status variants still need observed fixtures. The Túi Thần Tài sample has no source timestamp/reference; receivedAt fallback is explicit, CREDIT direction yields INCOME type with TRANSFER category, and ownership is not inferred.

VIB lacks a supplied transaction reference: same key/postTime/event identity can update one transaction, but changed postTime is retained as a separate event to avoid dropping genuine repeated charges. Raw samples may contain financial data; MoMo redaction is best-effort and needs manual review before sharing.

History pages contain 50 lightweight rows, recent suggestions inspect 200 records and cap output at 50. Monthly reporting uses all active records in the selected month. CSV/rule application batches are 500; raw reprocessing batches are 50. Raw retention defaults to manual deletion; 30/90-day cleanup is explicit, not an automatic hidden task. CSV is not a restorable backup.

Pixel 7 API 33 emulator verification on 2026-10-03 passed 27 shared Room instrumentation contracts, launched the app and exercised the OS notification-access grant. Updated dashboard/chart layouts were inspected on the emulator; 69 local tests passed, including chart interaction. The Gradle connected-test task is missing offline UTP dependencies, so device contracts were run through ADB instrumentation directly. Real bank notification delivery, permission revocation/reconnect, document-provider behavior and physical-device performance remain pending. These historical results predate SQLCipher storage and optional app-lock controls; see the current continuation status above. Encrypted backup is now implemented; see docs/SIX_IMPROVEMENTS.md. Release publishing/signing and cloud sync remain outstanding.

## Add a financial source

Add a source enum value and independent TransactionParser, then register it in ParserRegistry. Use complete sanitized positive/negative real fixtures; parse checked positive whole-VND amounts separately from direction. Return structured failures for missing/ambiguous content, verify package mapping and document supported variants. Never invent bank formats or automate bank login.
