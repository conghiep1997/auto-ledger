# Review changes and production readiness — 2026-10-07

## Implementation follow-up ? 2026-10-07

The findings below describe the earlier review snapshot. They have now been addressed: generic parser version 3 preserves and rejects cancellation evidence in flexible fields, rejects incompatible training labels for credit/debit/refund messages, and rejects legacy learned rules that contradict explicit refunds. Confirm-and-learn now commits the transaction and a pending activation record together in Room; settings activation follows commit and resumes at startup. The evidence-only diagnostic remains historical.

Added monthly overall/category budgets, remaining balance and progress, and weekly/monthly/yearly recurring entries requiring explicit confirmation. Monthly recurrence preserves the original day across short months. Each occurrence uses a stable transaction identity; skip advances without recording money. Review history before confirming because notification-driven transactions are not automatically matched to recurring plans. Existing amount hiding applies to planning.

Database schema 5 migrates from schema 4 and earlier. Encrypted archive format 2 includes budgets, recurring plans and extended source templates, while reading legacy format 1 remains supported. Restored extended sources are disabled until reviewed. Standard bank source packages and other interface preferences are not portable in this archive. Pending learning activation is internal recovery metadata, not exported.

Interface locale does not filter notification language. Generic recognition checks Vietnamese and English independently of device locale, while standard parsers continue to require their verified formats. Original notification text is not translated. Unrecognized financial notifications stay in review. Other languages are not advertised as supported.

These changes support an internal beta; they do not establish real bank coverage, OEM reliability, crash-free rates or production readiness. See `FEATURE_PLANNING_IMPLEMENTATION.md` for verification results.

## Verdict and scope

AutoLedger is a functional local-first MVP with substantial automated coverage. Recommend internal testing now, then a controlled beta after the financial-classification findings below are fixed. Broad production release is not yet justified. Passing builds and tests do not measure real notification coverage, crash-free sessions, ANRs, OEM delivery, or restore success across devices.

This review inspected the current learning/parser, settings, review confirmation, preview query, notification listener and release configuration. The workspace has no `.git`, so this is a review of the implemented feature set, not a commit-diff audit. No production Kotlin was changed. Two temporary diagnostic tests were executed and removed from the regular test source set; their source and results are retained in `review-evidence/`.

## Findings, ordered by severity

### P1 — Variable description can hide cancellation and create a false expense

Location: `app/src/main/java/com/hipeteam/autoledger/parser/GenericNotificationParser.kt:28` (field replacement), line 21 (non-booking vocabulary), lines 76–82 (learned success).

Learn this synthetic EXPENSE sample with variable fields enabled:

```text
Operation: 42000 VND; Description: completed
```

Then parse:

```text
Operation: 55000 VND; Description: cancelled
```

Observed: `Success`, EXPENSE, DEBIT, 55000 VND. Expected: keep in review. `cancelled` is not blocked and both description values become `{field}`. The fixed text does not establish a completed booking, but the learned branch books it anyway. The strict template would not match this text change, so flexible matching expands the false-positive surface.

Fix: preserve transaction status/negation semantics when abstracting fields; reject cancellation/rejection states before matching and add negative fixtures across supported languages. Restrict flexible descriptions when status cannot be distinguished from free text. A vocabulary addition alone is not evidence that all negative formats are safe.

### P2 — An INCOME learned rule overrides explicit refund evidence

Location: `app/src/main/java/com/hipeteam/autoledger/parser/GenericNotificationParser.kt:79`.

Learn `Refund completed 42000 VND` as INCOME, then parse `Refund completed 55000 VND`. Observed: INCOME, CREDIT, 55000 VND. The sample also passes the current dialog's selected amount/type validation because it uses this same parser. The learned conflict check rejects an EXPENSE/refund conflict but does not reject an INCOME/refund conflict.

This requires a wrongly classified learned sample; it is not a spontaneous conversion of a correctly learned refund. However, it enables the mistake to be repeated automatically. Cash flow can remain numerically identical while income and net-expense reporting become wrong.

Fix: reject the conflicting training choice, or require explicit handling of refund accounting. Validate recognized accounting type separately from credit/debit direction and test all type/evidence combinations. This gap predates variable fields but remains reachable through the new integrated learning flow.

### P2 — Confirm-and-learn completion depends on a live composition

Locations: `ui/transactions/ExtendedSourcesPanel.kt:67,88,141`, `ui/ledger/LedgerScreen.kt:105,123`, under `app/src/main/java/com/hipeteam/autoledger/`.

Source settings are persisted first. A `LaunchedEffect` observes the saved source and calls the manual-confirmation callback. Both `pending` and `learningEntry` use ordinary `remember`. If the composition disappears after the settings write but before the callback (activity recreation, app-lock screen disposal or process death), the rule can remain enabled while the current transaction is still unconfirmed. The saved manual review draft helps the user recover, but it does not automatically finish the combined operation. A normal database save failure has the same partial-completion semantics, which existing documentation acknowledges.

This is a code-path/lifecycle finding, not a new device process-kill reproduction in this review. The current successful UI test covers the uninterrupted path.

Fix: coordinate an idempotent operation in the ViewModel/repository with durable operation state, explicit partial-success UI and recovery. Prefer keeping a learned rule inactive until manual confirmation succeeds. Test recreation/lock/process interruption and storage failure at each boundary.

## Evidence

- Previous implementation verification: 181 local tests passed; nine targeted emulator tests passed; two final source UI tests passed again. Debug/instrumentation/unsigned release builds passed; lint had zero errors and one existing UseKtx warning. These are historical results, not a full-suite rerun during this review.
- New review probes: **2 tests executed, 2 safety expectations failed**, confirming the first two findings. No network, live bank data or financial-source permissions were involved.
- Diagnostic source: [LearningReviewProbe.kt](review-evidence/LearningReviewProbe.kt).
- Exact observed outputs: [learning-review-probe-results.xml](review-evidence/learning-review-probe-results.xml).
- To reproduce: copy the probe to `app/src/test/java/com/hipeteam/autoledger/LearningReviewProbe.kt`, run `gradlew.bat -g .gradle-local --offline testDebugUnitTest --tests com.hipeteam.autoledger.LearningReviewProbe`, then remove that temporary test file. Both should fail until the behavior is corrected.
- The new probe run replaces the active Gradle test report with its two-test result; do not describe that report as a fresh 181-test pass.

## Reference APK comparison

Reference package: `com.quannv.manager_financial_app`, version 1.0.0. Prior runtime inspection and saved UI hierarchies cover onboarding, dashboard, manual entry, categories, empty history/reports, source setup and parser-template form. In this review the saved reference parser-form screenshot and AutoLedger learning-preview screenshot were inspected again. Reference calculation correctness, notification reliability and restore safety were not tested.

| Area | Reference APK evidence | AutoLedger assessment |
| --- | --- | --- |
| Everyday navigation | Center Add, income/expense entry, quick history filters, period reports | Comparable core flows are now implemented; no claim of complete feature parity |
| Learning configuration | Full-screen form with sample analysis and amount/income/expense regex | Guided amount/type and same-app preview reduce regex work for users; long nested dialogs and technical IDs still need polish |
| Confirmation safeguards | Visible parser controls; correctness not established | Explicit preview invalidation and manual review are implemented, but the findings above show remaining classification gaps |
| Reliability | No source, crash metrics, meaningful financial fixture suite or restore measurements available | More inspectable evidence is available locally, but that does not prove AutoLedger is more stable |

Reference artifacts: `build/apk-review/parser-form.png`, `docs/APK_REFERENCE_REVIEW.md`. Current preview: `build/learning-review/review-learning-preview.png`.

## Market comparison

Feature claims were checked on official product pages during this review. These are vendor descriptions, not independent reliability measurements; bank availability varies and no Vietnamese-bank coverage is assumed.

| Product | Published features relevant to comparison | Gap/opportunity for AutoLedger |
| --- | --- | --- |
| Money Lover | Budgets, recurring-bill reminders, multiple-device sync, currencies, savings and debt tracking | AutoLedger covers recording/reporting; budgeting, recurring planning and multi-device use remain product gaps. [Official site](https://moneylover.me/) |
| Wallet by BudgetBakers | Bank-account sync, historical import, automatic categorization and budgeting/planning | Notification ingestion has different coverage: dismissed notifications missed while disconnected cannot be fetched later as account history. [Official guide](https://budgetbakers.com/en/how-to-start/) |
| MISA MoneyKeeper | Spending limits, debt/savings, family/group sharing, cloud sync and Excel/PDF export | AutoLedger has CSV and encrypted local backup, but lacks those planning/collaboration/export workflows. [Official site](https://moneykeeper.misa.vn/) |

AutoLedger's useful differentiation is offline financial-notification capture without bank credentials, local encrypted history, preserved notification evidence, explicit review and user-trained formats. Cloud sync is a product choice, not a prerequisite for a reliable local-only app. No crash-rate or speed ranking against competitors can be supported by the evidence available here.

## Production readiness by area

| Area | Status | Evidence or missing acceptance |
| --- | --- | --- |
| Accounting/replay/storage foundations | Tested foundation | Room contracts, SQLCipher/migration checks, manual overrides, deduplication and backup tests exist |
| New automatic learning | Release blocker | Confirmed false booking and refund-classification counterexamples |
| Combined save lifecycle | Needs hardening | No durable confirm-and-learn operation across the two stores |
| Bank/OEM capture | Not established for production | Need real redacted fixtures, revocation/reconnect, reboot, battery saver and callback-burst observations on multiple OEMs |
| Restore and device replacement | Partly established | Encrypted history restore tested; source settings/templates are not exported in the portable backup; real document-provider and cross-device acceptance still pending |
| Runtime performance | Limited evidence | Existing 10k synthetic SQLCipher measurements; no sustained field ANR/crash metrics or 100k preview-query acceptance. The preview package query has LIMIT 50 but no package index, so rows returned do not bound rows scanned |
| Compatibility/accessibility | Limited evidence | Main recent native verification is API 33; targetSdk is 37. Need target/current-version device coverage, large text, TalkBack, dark mode and small screens |
| Release operations | Incomplete | Release artifact is unsigned; versionCode remains 1. Signing, signed update/install and release recovery need validation |

## Recommended order

1. Fix the two classification findings and add permanent negative regression fixtures. Retain review on uncertain semantics.
2. Make confirm-and-learn recoverable; test interruptions and injected failures, not only happy-path save.
3. Add portable encrypted backup of source definitions/templates with monitoring disabled after restore, plus a clear backup/restore acceptance procedure.
4. Run a controlled real-device pilot before public release. Record expected versus captured transactions, wrong amount/type, duplicates, recovery after disconnect, crashes/ANRs and battery behavior using redacted/local diagnostics. Define acceptance criteria before the pilot; synthetic pass counts are not real-world precision percentages.
5. Validate signed upgrades and target-OS compatibility. Then add category budgets and recurring entries/reminders, which address the clearest product gaps against the cited apps.

Do not present this build as universally supporting new banks or as unattended production bookkeeping. It is suitable for continued internal evaluation with reconciliation against the bank's own records; wider release should follow the correctness and recovery work above.
