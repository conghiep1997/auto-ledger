# Release signing and installation

AutoLedger supports Android 13+ (minSdk 33). The APK includes ARM64, ARM32,
x86 and x86_64 libraries; no device-specific APK selection is required.

## Build

Run from the project root:

```powershell
python scripts/setup-release-signing.py
python scripts/verify.py local assembleRelease assembleDebug lint
python scripts/check-apk-native.py app/build/outputs/apk/release/AutoLedger-v1.0.14-release.apk
```

Distribute `app/build/outputs/apk/release/AutoLedger-v{versionName}-release.apk`, never the unsigned
APK. The release uses a persistent RSA signing key with v1/v2/v3 signatures.
`assembleRelease` also exports a byte-identical named APK at
`app/build/outputs/distribution/apk/release/AutoLedger-v{versionName}-release.apk`.
`bundleRelease` exports the signed bundle at
`app/build/outputs/distribution/bundle/release/AutoLedger-v{versionName}-release.aab`.
Both original debug/release APK outputs and distribution copies include the Gradle version name and build type. Replace the example version in commands when the app version changes.
The application exposes a PNG icon for installers and an adaptive launcher icon
with a monochrome layer for Android themed icons.

Back up BOTH `.android-local/autoledger-release.p12` and
`.android-local/release-signing.properties` to secure storage. They are ignored by
Git. All future updates must use this same key. The setup script preserves an
existing identity. Increase versionCode for subsequent releases.

## Diagnose installation without deleting user data

Connect the affected phone with USB debugging enabled:

```powershell
adb devices -l
adb -s SERIAL shell getprop ro.build.version.sdk
adb -s SERIAL shell getprop ro.product.cpu.abilist
adb -s SERIAL shell getconf PAGE_SIZE
adb -s SERIAL install -r app/build/outputs/apk/release/AutoLedger-v1.0.14-release.apk
```

Record the exact installer error. `INSTALL_FAILED_UPDATE_INCOMPATIBLE` indicates
an existing app signed with another key (including debug). Restore/use its original
signing key for an update. Do not uninstall or clear financial data to solve this.
`INSTALL_FAILED_VERSION_DOWNGRADE` requires an increased versionCode.
`INSTALL_PARSE_FAILED_NO_CERTIFICATES` indicates missing/invalid APK signing.
`INSTALL_FAILED_NO_MATCHING_ABIS` requires checking the actual APK's native ABIs.
Allow installation from the file manager/browser used to open the APK if requested.

## Developer registration

Local APK signing is complete when the signed build verifies successfully.
Google developer identity verification and package registration are separate,
account-owned actions and cannot be completed by generating a local key.
Use Android Developer Console or Play Console to verify the account and register
`com.hipeteam.autoledger` with the release certificate when required by the
distribution channel/region. Upload the signed APK as ownership evidence when the
console requests it. Never upload the private keystore or its passwords.
The setup script also exports the public certificate to
`.android-local/autoledger-release-cert.pem` for registration workflows.

Release 1.0.2 (versionCode 3) adds encrypted durable notification intake, bounded
retry, saved restore-file selection and device permission/profile guidance.
It uses the same signing identity as 1.0.1 and can update it without uninstalling.
See `DEVICE_COMPATIBILITY_REVIEW.md` for implementation details and remaining limits.

Official guidance:
- https://developer.android.com/studio/publish/app-signing
- https://developer.android.com/guide/practices/page-sizes
- https://developer.android.com/developer-verification

Physical-device results are recorded below; they do not imply compatibility with every device.

## Local verification, 2026-10-08

- `assembleRelease assembleDebug lint`: successful (release packaging was cached
  on the final run); lint: 0 errors, 2 warnings. No unit tests executed for this change.
- `apksigner verify`: successful for the supported Android range; separate
  verification of v1, v2 and v3 also successful.
- All 12 packaged native libraries passed ELF LOAD and ZIP 16 KB checks;
  SDK `zipalign -c -P 16 4` also succeeded.
- APK badging resolves application icons to PNG resources and launcher activity
  to the adaptive XML icon. PNG visually inspected.
- Release certificate SHA-256:
  `4876985d544be492ec135fe1208e63775005ce8dcfc3cfc2a6330f98ec1f897c`.
- No ADB devices were connected. The OnePlus debug installation failure remains
  undiagnosed without its exact installer message or ADB installation output.
- Build log: `app/build/reports/verification/20261008-172855-433199-local.log`.

## Connected OnePlus verification, 2026-10-08

- Device: CPH2573, serial `d97157a7`, Android 16.
- Reported CPU ABI: `arm64-v8a` only; page size: 4096 bytes.
- `adb -s d97157a7 install -r app/build/outputs/apk/release/app-release.apk`:
  `Performing Streamed Install`, `Success`.
- Package reports versionCode 2, versionName 1.0.1, primaryCpuAbi arm64-v8a.
- `am start -W -n com.hipeteam.autoledger/.MainActivity`: `Status: ok`, cold
  launch completed in 300 ms. This checks installation/startup, not all app flows.
- The signed release installs on this phone. No CPU incompatibility was observed.
  The earlier debug APK installation error has not been reproduced.
