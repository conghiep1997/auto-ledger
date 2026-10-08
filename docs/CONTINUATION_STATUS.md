# Continuation status — 2026-10-05

Latest: [six requested improvements](SIX_IMPROVEMENTS.md), 155 local/85 emulator/7 isolated OPPO storage tests. Capture-health UI, remembered month/filters, encrypted-backup restore, authentication callback delivery and sample preparation are implemented. SQLCipher 10k measurements and read-only battery diagnostics ran on OPPO; full energy/biometric/provider acceptance and new parser layouts remain pending. Older milestones below are historical.

Latest: [performance and logic review](PERFORMANCE_LOGIC_REVIEW.md), 146 local/74 native tests. Added explicit read retry, duplicate capture write avoidance, 100-row cleanup batches and overflow-safe transfer time windows. A bounded 128-event capture queue is present; real callback burst/battery acceptance remains pending. A synthetic 10,000-record benchmark covers first/deep pages and aggregates; SQLCipher and 100k query-plan benchmarking remain separate. Verification below records the preceding preview/storage milestone.

Notification lists now use lightweight Room projections: titles/reasons are capped at 200 characters and previews at 500. Debug and MoMo lists retain their 100-row limit; review pages retain 50 rows and their dismissed/status filters. Full fields are fetched by ID only when opened, remain selectable for manual copying, and are preserved in storage. No schema migration was needed. Deleting open evidence clears its detail view.

The workspace also contains SQLCipher storage, Android Keystore wrapping of the database key, optional biometric/device-credential app lock and screenshot protection. Production startup uses the encrypted database; local Robolectric UI tests use a separate plaintext test database because the native library and Keystore need device testing. Six native storage tests passed for fresh encryption/reopen, plaintext migration, missing keys, tampered keys, invalid legacy files and interrupted migration recovery. Legacy storage is removed only after export validation and Room opening succeeds. Keys are not authentication-bound so background notification capture can continue. Settings/DataStore and explicit CSV exports are not database-encrypted. Missing/unusable keys preserve existing files; there is no key-recovery or encrypted-backup feature.

Verification: offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` passed with 141 local tests and no failures/errors/skips; final lint has 0 errors and 1 UseKtx warning for the checked synchronous preference commit. Direct emulator instrumentation passed 72 tests in 63.069 seconds, including the six native encryption tests and two preview contracts. Evidence: `app/build/reports/device-acceptance/preview-storage-instrumentation.txt`. The checked synchronous preference commit preserves save-failure reporting; the suggested KTX helper does not expose the commit result, so the UseKtx warning remains unsuppressed.

Earlier work remains: full-row checkbox/radio accessibility, chart selection semantics, durable capture before a single pending-processing worker, fresh-repository recovery and a 60-event pending-batch test. Earlier acceptance was 134 local/64 native tests.

Remaining work:

- Measure callback burst memory and queued write tasks; committed pending records recover, but process death before capture commit cannot guarantee preservation.
- Benchmark 10k–100k records and query plans before changing indexes or deep pagination.
- Validate app lock, biometrics/device credentials, screenshot protection and relocking through real lifecycle transitions. Native encrypted-storage results do not establish those UI behaviors.
- Validate TalkBack, large text, small screens and dark theme visually on devices.
- Collect additional redacted real TPBank/VIB/MoMo layouts; supported fixtures do not establish broad production support.
- Exercise OEM notification delivery/reconnect, CSV document providers, reboot, process kill and battery behavior.
- Provide project-owner release signing credentials and verify signed install/upgrade; current release remains unsigned.
