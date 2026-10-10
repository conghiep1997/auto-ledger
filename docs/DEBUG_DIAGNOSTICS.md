# Debug installation and notification diagnostics

Build both APKs from the project root:

```powershell
python scripts/verify.py local assembleDebug assembleRelease
```

Gradle also exports named copies under `app/build/outputs/distribution/`:
`apk/debug/AutoLedger-v{versionName}-debug.apk`,
`apk/release/AutoLedger-v{versionName}-release.apk`, and (with `bundleRelease`)
`bundle/release/AutoLedger-v{versionName}-release.aab`.
Version names come from Gradle; the configured build-type version suffix is
removed from the filename version component because the build type is appended
separately. For example, debug version `1.0.10-debug` produces
`AutoLedger-v1.0.10-debug.apk`. The installed app retains its version suffix.
Direct Gradle builds and the wrapper use the same export tasks. Original APK/AAB
filenames and metadata remain available for Android tooling, installation and publishing.

Release keeps `com.hipeteam.autoledger`. Debug uses
`com.hipeteam.autoledger.debug`, version suffix `-debug`, and the visible name
AutoLedger Debug in the launcher and notification access settings, in all locales.
The apps have separate data and permission settings. The new debug package does
not migrate data from the old debug package. Keep release for daily records;
enable debug notification access when collecting diagnostic samples.

Open Settings > capture health (or Money sources > capture health) in debug,
then Debug diagnostics. It shows the latest 200 events for this process, newest
first. Copy report exports JSON with application/version/Android SDK metadata.
Clear debug log empties the in-app buffer; Android manages its own logcat buffer.
The in-app event buffer disappears when the process exits.

Events cover listener connections, rejection policy, intake writes/replays,
deduplication, stale callbacks, generic-parser fallback, parser results, and
committed review outcomes. Fields contain time, source package, parser source,
status, constant reason codes, parser version, and exception class only. They do
not include notification keys, text, amounts, account/card identifiers, balances,
OTP values, or exception messages. Notifications from unselected apps increment
one counter instead of entering the event buffer or logcat, so they cannot evict
parser diagnostics. The counter appears in the panel and copied report and resets
with Clear debug log.
Diagnostics use debug-only source files; release has no event buffer or logcat
writer and no diagnostics controls.

For continuous observation from a connected device:

```powershell
adb logcat -s AutoLedgerCapture:D '*:S'
```

Metadata explains where recognition failed but cannot establish a new parser
format. Open a notification needing review, expand diagnostics, and choose
Prepare parser sample. Review the automatically redacted sample before copying
it, and specify the expected transaction type/amount when reporting a parser bug.
Keep raw sample content out of automatic diagnostic logs.

Device verification scripts now target `com.hipeteam.autoledger.debug.test` and
relaunch the debug package for interrupted-restore checks.
