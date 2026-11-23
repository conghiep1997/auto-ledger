# Notification access and distribution

AutoLedger uses NotificationListenerService for automatic transaction capture. It does not declare READ_SMS, RECEIVE_SMS, contacts, location, accessibility or INTERNET permissions. POST_NOTIFICATIONS is optional for reminders, USE_BIOMETRIC supports app unlock, and RECEIVE_BOOT_COMPLETED restores reminders. AndroidX also contributes the app-private DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION.

## Package visibility (`<queries>`) & SDK floors

- **Play policy justification for `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`):** AutoLedger lets users opt-in specific installed banking, e-wallet, and shopping apps as notification capture sources in `SourceAppPicker` / `InstalledSourceApps.kt`. Package visibility is scoped strictly to launchable user apps via `<queries>` and never requests `QUERY_ALL_PACKAGES`.
- **Platform SDK floors (`minSdk = 33`, `targetSdk = 37`, `compileSdk = 37`):** `minSdk 33` (Android 13) is intentional so the app uses the platform `LocaleManager` per-app language API and runtime `POST_NOTIFICATIONS` permission without legacy backport shims, while `targetSdk 37` maintains 16 KB ELF/ZIP native library alignment for SQLCipher and current Play Console target requirements.

Android grants notification access with a broad scope. AutoLedger filters the selected source package before extracting text, including callbacks buffered during configuration startup. The bounded startup buffer retains the system notification reference and original arrival timestamp without extracting its content. Selected callbacks can still be processed if the notification disappears before configuration loads. Existing OTP filtering, encrypted intake, parser decisions, accounting and matching remain in place. This package filter is application logic, not an Android permission restricted to banks.

Play Protect installation blocking and Android restricted-settings blocking are separate system protections. Removing SMS permissions cannot solve them: no SMS permissions were present. A sideloaded app declaring NotificationListenerService may be blocked in supported markets. There is no app-controlled manifest setting that guarantees approval while retaining notification capture. Do not disable Play Protect, disguise permissions, change installer identity or downgrade the target SDK to work around this.

Official distribution preparation:

1. Create a Google Play Console developer account and complete its required verification.
2. Create the AutoLedger app, configure Play App Signing and an internal testing track, and complete the required privacy/policy disclosures.
3. Upload `app/build/outputs/distribution/bundle/release/AutoLedger-v{versionName}-release.aab`. It is signed with the existing local release key; retain that key and check Play signing configuration before distribution to existing users.
4. Publish the internal test release, add testers and install through the Play testing link with Play Protect enabled.
5. Verify notification access and real bank capture on the affected phone. This workspace cannot certify Google's classification or OEM behavior. If Google incorrectly flags the app, use the official appeal process with the exact blocked artifact and warning.

For an APK already installed and trusted, Android may offer App info > menu > Allow restricted settings before notification access can be enabled. Availability and wording depend on the device. The app links to App info; it cannot grant the permission itself. Manual entry remains available without notification access.

References: [Google Play Protect developer guidance](https://developers.google.com/android/play-protect/warning-dev-guidance), [Android restricted settings](https://support.google.com/android/answer/12623953), [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService).

Verification on 2026-10-10: 288 local tests passed, lint had zero errors and five existing warnings, and debug/release APKs plus the signed release AAB built successfully (`20261010-175531-272517-local.log`). Notification review, encrypted intake and source-discovery Android tests passed 40 tests (`20261010-175733-482234-device-targeted.log`). AAPT inspection of both APK permission lists confirmed no SMS, contacts, location, accessibility or INTERNET permission. Bundle signature verification returned `jar verified`; this is not Google Play approval. Play installation and notification granting on the affected physical phone remain unverified because no Play Console distribution is available.
