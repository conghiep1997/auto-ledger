# AutoLedger implementation review — 2026-10-02

Latest review and implemented fixes: [CODE_REVIEW_FOLLOWUP.md](CODE_REVIEW_FOLLOWUP.md). Covers amount suggestions, manual-event deduplication after evidence cleanup, preset corrections, restored drafts and consistent CSV snapshots. Final checks: 97 local/41 device tests pass, lint 0 errors/14 dependency warnings and offline builds pass.

Quick review follow-up: draft-only amount/type/category suggestions, explicit apply/confirm, six expense-purpose presets, recent-category ordering, compact category list and optional date/time section. Suggestions never call the parser/booking pipeline; presets retain typed amounts and nonempty notes. A normalization collision around “thử nhập” was found in device QA, removed from credit matching and covered by regression testing. **92 local tests and 39 API 33 device tests pass**; offline builds pass, lint has 0 errors/14 dependency warnings. See USER_GUIDE.md for the workflow and limitations.

Permissions/security/performance follow-up: [SECURITY_PERFORMANCE_REVIEW.md](SECURITY_PERFORMANCE_REVIEW.md). Current checks: 86 local tests and 38 API 33 device tests pass; notification size limits/authentication filtering, Recent Apps snapshot protection and cleartext policy hardened. Remaining risks and measurement limits are recorded there.

## Notification confirmation review — 2026-10-03

Added an explicit review inbox and manual confirmation dialog with preset type/category chips, positive whole-VND validation, optional strict local date/time, defer and reversible dismissal. Parsed but uncategorized history has a direct filter. Manual entries retain raw evidence and user provenance.

Review fixes: confirmations are serialized and transactional; replay never overwrites manual money/direction/category; updated notification revisions lead to the existing record for review instead of a second booking; exact recapture restores evidence after raw deletion; failed parser replay remains visible even when an existing transaction is linked. Own-account transfer classification requires explicit ownership confirmation. Parser amount/direction remain immutable; manual records can correct both and cannot invoke an invalid parser reset. Save errors remain visible inside the dialog. Review queries page at 50 with a full queue count, independently of the 100-row debug inbox.

Database schema 3 adds review state, origin and the review index. Migration tests open actual schema 1 and 2 snapshots and preserve historical transactions, overrides, rules and evidence. Local suite: **84 tests, 0 failures, 0 errors**. Device results are recorded in DEVICE_ACCEPTANCE.md. Historical limitations below remain applicable unless superseded by newer device evidence.

## UI and emulator follow-up — 2026-10-03

The subsequent visual redesign replaced the emerald palette with neutral card surfaces and indigo/teal/orange accents, grouped monthly metrics in a navy/indigo summary, wrapped history filters and grouped Settings into cards. System typography and category/direction badges are shared across screens. Final build/test/lint verification passed: 69 local tests, 0 failures; lint 0 errors/14 warnings. Final dashboard/history/categories/settings screenshots and a dark dashboard were inspected on Pixel 7 API 33. References and tokens are recorded in [UI_DESIGN.md](UI_DESIGN.md).

- Dashboard now has a stronger net-cash-flow card, compact onboarding/refund summary, consistent drawn navigation icons and two native Compose charts: common-scale income/expense/refund bars and a category donut with amount/percentage legend and category selection. Expenses and refunds remain separate; empty months show no invented data. Month/timezone changes reset category selection. No chart dependency or database change was added.
- Chart interaction test verifies 75%/25% expense allocation, selecting a category and switching to the separate refund total. Local suite: **69 tests, 0 failures/errors**. `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeded; lint: **0 errors, 14 warnings**.
- Pixel 7 API 33 emulator: app installed/launched, notification access granted through Android Settings, dashboard/chart empty-state layouts visually inspected, refund tab exercised. Native screenshots: `app/build/reports/device-acceptance/`. Non-empty chart screenshots use synthetic test data under Robolectric: `category-chart.png` and `refund-chart.png`.
- All **27 device Room contracts passed** via ADB instrumentation. Fixed the shared performance test to write Android measurements to app-private cache and keep the explicitly labeled simulation report on the host. Offline Gradle connected tests require an uncached UTP dependency, so direct instrumentation was used. Real bank notification delivery, revocation/reconnect, document-provider flows, physical-device performance and signing remain outstanding.

The original review below records the earlier verification state.

## Delivered scope

Local-first MVP with four Compose destinations: monthly overview, transaction history, categories/rules and settings/source/debug management. Existing ingestion architecture is retained: notification access → raw inbox → independent parser → Room/repository → Flow/ViewModel/Compose. No backend, credentials, private bank APIs, app scraping, SMS access or Internet permission.

## Review findings and corrections

| Area | Correction and evidence |
| --- | --- |
| Capture/reprocess | Raw commits before processing mutex; bounded 50-record reprocess snapshot, per-record locks, source/status/version filters, progress and cancellation; shared regression verifies live capture while parser is blocked |
| Authentication/raw | Filter every extracted field before persistence; MoMo identity patterns redact before storage; sample's supplied title/text survive unchanged; manual sharing review remains necessary |
| Deduplication | Preserve independent equal events; protect reference/relation identity on replay; explicit original-content digest avoids redaction collisions |
| Edits | Validate direction/type/category; preserve separate original values and overrides; relation members must unlink before editing; UI and Room tests verify editing/ignored state without amount changes |
| Categories/rules | Stable default IDs; case-normalized CONTAINS/EQUALS, source scope, deterministic priority/ID order; explicit history application preserves manual overrides; original parsedCategory restores fallback after rule deletion |
| Hidden categories (updated after progress review) | Preserve historical derived/manual assignments and rules; pause related rules for new transactions until re-enabled; replay/history rule application retain archived assignments. See [follow-up](FULL_SOURCE_REVIEW.md). |
| Monthly reporting | Selected timezone and inclusive-start/exclusive-end month bounds; single SQL breakdown drives totals/chart; refunds separate; excluded types not summed; checked overflow reported without crashing |
| Database upgrade | Explicit schema 1→2 migration, no destructive fallback; preserves history, overrides, raw/provenance/status and seeds defaults; migration test opens and validates actual old schema |
| Delete-all | Disable DataStore sources, invalidate capture epochs and serialize clearing with intake/processing; stale callbacks cannot restore deleted raw; non-cancellable reset transaction reseeds defaults |
| Retention | Explicit 30/90-day cleanup, bounded raw batches; preserve normalized history and restore remaining evidence text or clear final raw copy |
| CSV | Selected month/all scope; UTF-8 BOM, quoting/multiline/formula neutralization; effective type/status/category/description; excludes raw bodies and account identifiers; batches of 500 and cancellation |
| UI structure | Slim Activity; repositories injected into ViewModels; readonly exposed state; separate screen/dialog/component files; inactive-screen Flow subscriptions stop; raw is opt-in |
| UI layout | Emerald light/dark palette, consistent dp corner radii, readable cards/empty states; common dialog width bounded to 560dp with explicit platform sizing; fixes native simulated dialog measurement feedback |
| Accessibility | Navigation labels retain selection/action semantics; decorative glyph semantics cleared; previous/next month buttons have descriptive labels |
| Allocation/read size | Cached immutable regex/formatters/raw text and thread-local money formatter; incremental digest; lightweight list/export projections exclude raw; history 50, recent 200, suggestions 50, raw 100 |

## Executed verification

Command: `test lint assembleDebug assembleDebugAndroidTest assembleRelease`, Gradle 9.6.0 / JDK 25.

**68 tests passed, 0 failures/errors.** Lint: **0 errors, 14 dependency-version warnings**. Debug APK, instrumentation APK and optimized unsigned release APK built successfully.

| Suite | Passed |
| --- | ---: |
| DatabaseMigrationTest | 1 |
| IngestionRepositoryTest | 12 |
| LedgerLogicTest | 4 |
| LedgerRepositoryTest | 15 |
| LedgerUiTest | 4 |
| MainActivitySmokeTest | 1 |
| MoMoGodOfWealthTest | 7 |
| NotificationFrameworkTest | 2 |
| ParserTest | 17 |
| ReviewRegressionTest | 5 |

The 27 shared Room contracts also compile as Android device instrumentation tests. Compose tests cover navigation, category dialog cancellation, source/debug access and importing/editing/ignoring the real-format MoMo sample. They run on simulated API 33; the Activity smoke test also passes.

### Rendered UI artifacts

Simulation screenshots are in `app/build/reports/ui-screenshots/`: dashboard, history, history-with-sample, categories, settings and sources. Screens were inspected during review. These are native Robolectric view renders, not physical-device screenshots, and do not show real OS permission/system-picker UI. UI tests assert semantics separately from captures.

### Synthetic scale check

On **2,000 synthetic records** with in-memory Room under Robolectric: 50-row history read **3.98 ms**, SQL accounting aggregation **2.82 ms**; export batch limit verified at 500. Results: `app/build/reports/performance/simulated-reads.json`. This single-run measurement verifies local query behavior/bounds; it does not establish device latency, memory, battery or listener throughput.

## Remaining acceptance work

Follow [DEVICE_ACCEPTANCE.md](DEVICE_ACCEPTANCE.md) for installation, device instrumentation and manual acceptance. On 2026-10-03, no device was connected and no SDK system image was installed. The offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` check succeeded: test/build outputs were up-to-date and lint analysis executed again. This check does not represent a new test execution or device acceptance.

Subsequently, `--offline :app:testDebugUnitTest --rerun` executed the test task afresh and succeeded: **68 tests, 0 failures, 0 errors**. The merged release manifest contains no Internet permission and has `allowBackup=false`; lint reports **0 errors, 14 warnings**. SDK Manager was retried with the workspace-local SDK root but failed to download package manifests with IO exceptions, so emulator provisioning and device acceptance remain blocked. The observed-format history screenshot was regenerated and visually inspected.

- No actual emulator booted/device connected. The SDK image download failed earlier; OS notification permission, service binding/reconnection, force-stop/OEM delivery and storage-failure behavior need device verification.
- TPBank/VIB support covers supplied layouts. MoMo supports the real incoming Túi Thần Tài layout; other MoMo transaction/payment/refund/status layouts remain unsupported or ambiguous until real fixtures exist.
- MoMo sample has no transaction timestamp/reference; receivedAt fallback is marked. Changed-posting-time duplicates without source references cannot safely be auto-merged.
- Suggestions inspect recent 200 records. Older pairs can be linked manually by ID with ownership confirmation.
- Search supports SQLite's built-in case folding (ASCII case-insensitive; accented case variants are not universally equivalent). Rules use normalized Unicode case folding.
- Settings/DataStore and Room reset is sequential across two stores; capture is disabled first, and Room clear/reseed is atomic. An interrupted reset can leave capture disabled, allowing an explicit retry.
- CSV can be partial if export is canceled or storage fails; do not treat it as a restorable backup. System document-provider behavior is not simulated by the in-memory export tests.
- App-private storage is not database encryption; app lock and encrypted backup are deferred by the plan.
- Release APK is unsigned. Publishing requires a release signing key and device acceptance; no publication was performed.
