# Device compatibility source review — 2026-10-08

Scope: current source snapshot, Gradle/manifest, native packaging, notification
capture, profile selection, backup recreation and platform dependencies. Review
only: no production changes, new tests or new device experiments in this pass.
Previous evidence: signed 1.0.1 installed/launched on OnePlus CPH2573 Android 16;
12 native libraries passed ELF/ZIP 16 KB alignment checks. This is not a full
cross-device acceptance run.

## Findings, in priority order

### P1 — Capture has a volatile gap before database commit

`notification/CaptureQueue.kt:10–21` buffers up to 128 inputs in a RAM Channel;
`submit` accepts before Room commit. Worker errors drop the item after showing a
status, and `close` cancels the worker. `TransactionNotificationListener.kt:107–108`
also cancels the scope during service destruction. Thus accepted but uncommitted
notifications can disappear on process death/service shutdown or a temporary
write failure. A full queue rejects additional input with a status message.
This matters particularly on devices that interrupt processes or during slow IO.
Reconnect replays only active notifications (`:69–72`); an already dismissed
notification cannot be recovered by this path. Already committed pending rows
do have recovery, so this finding is specifically before durable capture.

Recommended: explicitly distinguish received/queued/committed counts, persist
loss/error indicators, retry transient write errors with bounded policy, and
consider a durable intake spool. Do not claim a RAM queue guarantees delivery;
even a spool cannot recover notifications the system never delivered.

### P2 — Source selection starts only after unrelated restore recovery

`TransactionNotificationListener.kt:26,50–59,86` starts with empty package maps
and waits for `restoreRecovery` before collecting source settings. Until it
finishes, callbacks are rejected before extraction. If recovery fails, the catch
ends this collector and source maps stay empty for that service instance.
Short-lived notifications during this interval will not be replayed if dismissed.
Slow devices and recovery failures therefore affect capture readiness.

Recommended: load/observe source selection independently of parsing/recovery;
expose readiness explicitly and provide retry for failed settings/recovery paths.
Keep history-replacement epoch guards when redesigning intake.

### P2 — Restore file selection is lost on Activity recreation

`ui/ledger/LedgerScreen.kt:48,52,122` stores `restoreUri` with `remember`, unlike
the saved backup-export URI. Select a restore file, then rotate/fold/resize while
the password dialog is open: the recreated composition starts with null and the
restore dialog disappears. This is a source-derived defect, not reproduced in
this pass; the database is not changed by losing this selection.

Recommended: save the URI string through recreation and handle provider grants
and process recreation deliberately. Verify rotation and resize with a pending
restore selection. Android 16+ requires adaptive behavior on large displays:
https://developer.android.com/develop/adaptive-apps/guides/app-orientation-aspect-ratio-resizability

### P2 — Profile/clone-aware source configuration is absent

`source/InstalledSourceApps.kt:26–28` queries launcher apps in the current user
context and deduplicates by package. Settings and `NotificationInput` represent
packages without an explicit user/profile field. This cannot independently
configure two installations with the same package in different profiles. The raw
notification key remains present, so this review does not claim all cross-profile
notifications collide in deduplication. Clone delivery varies by OEM and is
unverified. Android ignores a listener installed inside a work profile, and a
device policy can block work-profile notifications.

Recommended: state supported profile scope, expose the notification's user/profile
where allowed, and test OEM clones before promising support. Use supported APIs;
do not attempt to bypass enterprise policy.
https://developer.android.com/reference/android/service/notification/NotificationListenerService

### P2 — Setup guidance does not address restricted settings

`MainActivity.kt:158` and the setup/health screens offer a generic notification
access settings link. No flow explains Android's restricted-settings gate for
some sideloaded installations. Consequently an APK can install successfully yet
the user cannot enable notification access through the offered flow. Local APK
signing does not remove this OS gate.

Recommended: contextual guidance and an app-info link when access is blocked,
with a safe fallback if a settings Activity is unavailable. The user must make
the OS permission choice themselves.
https://support.google.com/android/answer/12623953

## Supported boundaries and unverified behavior

- CPU: ARM64, ARM32, x86 and x86_64 are packaged. No missing OnePlus ABI found.
  ELF/ZIP alignment passed; actual 16 KB device startup/database operation remains
  unverified because the connected OnePlus reports 4096-byte pages.
- OS: minSdk 33 intentionally excludes Android 12 and older. LocaleManager and
  PackageManager flag APIs are consistent with that baseline. Lowering minSdk
  alone would not be a compatible implementation.
- Notification content: extractor reads standard title/text/bigText/subText/lines;
  it does not parse MessagingStyle message arrays or arbitrary custom RemoteViews.
  Sources providing content only there can produce empty/incomplete samples.
  Android 15+ also redacts detected OTP content for untrusted listeners; this is
  an OS restriction, not permission to bypass redaction. AutoLedger intentionally
  excludes authentication content:
  https://developer.android.com/about/versions/15/behavior-changes-all
- Background: disconnect/rebind and active replay exist; screen-off, reboot,
  force-stop, OEM battery policies and prolonged real source delivery have not
  been verified on the connected OnePlus. The existing health help already says
  permission does not guarantee continuous capture. No generic foreground
  service or battery exemption is assumed to solve listener delivery.
- Biometric: strong biometric OR device credential is used, so lack of a fingerprint
  sensor alone is not a blocker. App lock requires a secure device screen lock.
  Vendor biometric behavior is not fully exercised here.
- Moving devices: database wrapping uses AndroidKeyStore; raw DB/key copying is
  not a supported migration. System backup/device transfer is deliberately
  excluded. The password-protected logical `.albk` export/import is the intended
  path and avoids exporting the device private key.
- Signature: debug and release identities differ. Updating an existing debug
  installation with release can fail with UPDATE_INCOMPATIBLE. Preserve data;
  use the original identity or a deliberate backup/migration flow.
- Wear OS/TV/automotive UI and other non-phone form factors are not qualified by
  the presence of a matching CPU library.

Priorities describe potential product impact; none of these source findings is
a claim that a particular OEM has already triggered the failure.

## Implementation — release 1.0.2

The review above records the original snapshot. These production changes now
address its findings:

- Intake is committed to an AtomicFile journal under `noBackupFilesDir` before
  returning the notification callback. Each entry is AES-GCM encrypted using a
  secret wrapped by AndroidKeyStore; no plaintext financial spool is created.
  The inbox holds at most 128 inputs. Queue workers retry three times, retain
  failed files, and reschedule pending files every 30 seconds while the listener
  runs. A committed entry is acknowledged after Room capture (duplicate capture
  is safe); disabled sources are discarded. Service/process interruption leaves
  unacknowledged files for replay.
- History replacement and full reset invalidate intake files under the existing
  intake lock/epoch guard, preventing old queued callbacks from restoring history.
- Source collection no longer waits for restore recovery; settings read failures
  retry. Failed recovery tasks can be recreated on subsequent attempts. Durable
  events wait for successful recovery before entering the database.
- Health shows the count waiting to enter history. Overflow and write failure
  remain explicit; persistence cannot guarantee delivery under storage failure.
- Restore URI is saved as a string through saved composition/Activity state.
  Read permission is persisted when the document provider permits it. Passwords
  are deliberately not saved and must be entered again after recreation.
- Setup and health screens explain restricted settings, link to app info and
  describe background/profile limits in Vietnamese and English. Missing settings
  activities are handled instead of crashing.
- Intake explicitly accepts only the current Android user. Cross-profile clone
  support is not claimed; financial data from another profile is not mixed in.

Remaining limits: Android 13+, current profile only; no recovery of notifications
never delivered by Android, or ones already dismissed while disconnected. Intake
does bounded synchronous encrypted file IO in the callback to establish durable
acceptance; sustained callback latency on slower devices is not measured. Real
16 KB startup/database and prolonged OEM screen-off/reboot delivery remain to be
verified. System restrictions and arbitrary custom notification layouts remain
as described above.

### Verification evidence

- Final `test lint assembleDebug assembleRelease assembleDebugAndroidTest`:
  PASS, 196 local tests, no failures/errors/skips; lint 0 errors, 2 warnings
  (redundant activity label and existing SharedPreferences KTX suggestion).
  Log: `app/build/reports/verification/20261008-181030-449266-local.log`.
- Focused emulator run: 20 tests passed, including native intake encryption,
  feature UI, encrypted storage and backup contracts, before the final reset hook.
  Log: `app/build/reports/verification/20261008-180848-227301-device-targeted.log`.
- After the reset hook, all local tests reran, including intake invalidation on
  reset/history replacement; final APKs were installed on emulator-5554 and
  native intake + feature UI passed again: `OK (5 tests)`, 10.366 seconds.
  Log: `app/build/reports/verification/20261008-181206-444992-device-targeted.log`.
- Restore regression test saves/restores composition state while the password
  dialog is pending; it verifies that file selection survives and password text
  is empty. Physical folding/rotation has not been exercised in this pass.
- Final signed release: versionCode 3/versionName 1.0.2, signature verifies with
  unchanged certificate SHA-256 `4876985d544be492ec135fe1208e63775005ce8dcfc3cfc2a6330f98ec1f897c`.
  All 12 native libraries passed ELF/ZIP 16 KB checks; SDK zipalign passed.
- OnePlus was no longer connected during final verification. No claim that 1.0.2
  has been installed on it; 1.0.1's earlier install/start evidence remains valid.
