# Planning and learning reliability — 2026-10-07

Open the **Kế hoạch / Plans** bottom-navigation tab for budgets and recurring entries.

## Implemented scope

- Monthly overall or category budgets, actual spending, remaining amount and progress. Saving the same category replaces its limit. Refunds reduce spending; ignored entries and internal transfers are excluded. Overall and category limits are independent. Reporting timezone defines month boundaries.
- Weekly, monthly and yearly recurring income/expenses. Due entries require explicit confirmation; skip records no money. Stable occurrence identities prevent double confirmation. Monthly and yearly schedules preserve their original date anchors across short months/leap years. Plans are not automatically reconciled against bank notifications; check history first.
- SQLCipher/Room schema 5 with migrations from versions 1–4. Encrypted logical backup version 2 preserves budgets, schedules and extended source templates. Version 1 import remains accepted; imported extended sources stay disabled. Standard bank package configuration and other settings remain device-local.
- Generic parser version 3 rejects cancellation/non-booking evidence even in flexible fields, incompatible training labels and old refund-as-income templates.
- Confirm-and-learn stores a pending template activation in the same transaction as the confirmed entry. Activation follows commit and resumes after restart. Pending records cascade when the transaction is removed and are excluded from backups.
- Vietnamese/English interface strings and an explanation in Settings: interface language does not select notification language; original evidence is retained. Unsupported formats go to review.

## Verification

- 187 local tests passed, including migration 1–4, cancelled-template and refund regressions, date anchors, duplicate confirmation, skip, planning backup and durable activation recovery.
- Debug APK, test APK and minified unsigned release APK built offline.
- Android lint: 0 errors, 1 existing UseKtx warning.
- 14 native repository/backup checks passed on Pixel 7 API 33. All 3 focused UI checks passed after fixing test cleanup return type and waiting for asynchronous template activation. Planning screen screenshot inspected: `review-evidence/planning-check.png`.
- Native emulator checks are recorded in `review-evidence/planning-device-results.txt`; final focused rerun in `review-evidence/planning-device-rerun.txt`.

## Release limits

This is suitable for internal evaluation. Signed upgrade testing, real notification samples across bank versions/languages, OEM background delivery, biometric behavior and production crash/ANR/restore measurements remain necessary before a public release. A release build alone does not establish production stability.
