# Financial trust and everyday planning

Order-only bookings are persisted with `bookingState=PROVISIONAL`. They remain visible in history, but are excluded from totals, category reports, charts, budgets, transfer suggestions, recurring-payment candidates and account balance estimates. The transaction editor has an explicit payment confirmation action. Matching bank evidence can still replace an untouched order-only row. A row linked to a recurring occurrence cannot be deleted by late matching. CSV export includes `booking_state` so exported provisional rows can be identified.

History offers a provisional status filter, accessible directly from the dashboard. The existing “counted” filter now includes only active confirmed rows, keeping report drill-down consistent with totals. Ignoring and payment confirmation remain independent states.

Accounts offer balance reconciliation. An initial checkpoint records the balance at the start of a selected day. Subsequent estimates add signed confirmed movements up to the time shown in the dialog. Internal transfers affect each account balance but not spending; duplicate evidence and ignored/provisional rows do not affect the estimate. Saving the actual balance replaces the checkpoint without inventing income or expense. Account groups can combine several accounts/cards: use separate account/card groups when individual balances are needed. Estimates reflect recorded movements and cannot prove every bank payment was captured.

Confirming a recurring payment opens a choice between existing imported payments and explicitly recording a new payment. Candidates match amount, effective type and a three-day window on either side of the due date. Account and description must be checked by the user. A database unique index prevents one payment from settling two occurrences; an occurrence link makes retries idempotent. Matching and advancing the schedule happen in the same transaction.

Dashboard highlights previous-period spending, the selected month's overall budget remaining, provisional/uncategorized items, and scheduled items overdue or due in three days. Amount hiding covers the new financial values. Quick manual entry puts amount, category and account first; note and time are optional details.

Daily reminders are opt-in in Settings and request Android notification permission. Inexact alarms run around 09:00 local device time; Android power management can delay delivery. The reminder checks the reporting timezone, enabled scheduled items due within three days, and budgets at 80% or more. It never books transactions or includes amounts; lock-screen visibility is secret. Boot/startup re-establishes the schedule; disabling reminders cancels the alarm and notification. Capture health separately shows last received evidence and last confirmed capture per source.

Room schema 7 adds booking state, account checkpoints and recurring-payment links. Migration preserves history and source identity, and marks existing order-only evidence provisional. Logical backup version 4/schema 7 includes all new metadata. Archive versions 1–3 remain supported; legacy order evidence is converted to provisional on restore. New fields survive raw-evidence cleanup.

Regression coverage lives in `FinancialTrustContractTest`, `FinancialTrustUiContract`, `FinancialTrustValuesTest`, migration tests, and backup contracts. Shared contracts run both locally and on Android. Market-expansion options such as savings goals, split transactions, receipt attachments, CSV import and multi-device sync are separate features.

Before creating an implicit new recurring payment, the repository checks imported candidates again inside the write transaction. If a candidate arrived while the dialog was open, saving requires a fresh selection. Explicitly recording a separate payment remains available.

Settled recurring payments retain their amount, direction, effective type and active status. Notes and categories remain editable. Transfer linking is rejected for settled payments. The transaction editor explains these restrictions. When amounts are hidden, payment candidates retain their account identifier and actual payment timestamp but hide amounts and descriptions.

Parser replay also protects the effective type after applying the retained user override; incompatible reinterpretations go to review without changing the settled transaction or schedule. Deleting a recurring entry atomically removes all its occurrence links, preserves its recorded transactions and releases their editing restrictions. Other recurring entries and their payment links remain unchanged. The delete confirmation explains this behavior.

The balance UI contract replaces the input with 90000 and asserts an exact -10000 difference against a 100000 checkpoint. Accounting-field protection for both imported and manually posted recurring payments is covered by the shared database contract.

Review fixes verified on 2026-10-10: full local suite passed 285 tests, lint had zero errors and five existing warnings, and both APK builds passed (`20261010-170705-981402-local.log`). Financial trust device contracts passed 11 tests (`20261010-170409-382329-device-targeted.log`). Local privacy/retry tests now wait for asynchronous preference and main-loop updates without weakening their assertions.

Final replay/deletion fixes: full local suite passed 287 tests with lint and both APK builds (`20261010-171601-617115-local.log`); financial trust, notification review and backup contracts passed 58 Android tests (`20261010-171630-485911-device-targeted.log`). Lint remained at zero errors and five existing warnings. The final review covered parser identity/type protection, editor/reset and transfer guards, deletion scope and backup metadata.

Verification on 2026-10-10: full local suite passed 284 tests (`20261010-164736-925456-local.log`); targeted Android contracts passed 55 tests (`20261010-165617-001020-device-targeted.log`); narrow-screen UI passed three tests at 320dp and font scale 1.5 (`20261010-165734-202937-device-targeted.log`). Lint reported zero errors and five existing warnings. Logs are under `app/build/reports/verification`. Device density and font scale were restored after verification.

After shortening candidate timestamps to reporting-zone date/time, focused local UI tests passed three tests with lint and both APK builds (`20261010-165827-510979-local.log`), and the final APK passed the three narrow-screen device UI tests again (`20261010-165944-359796-device-targeted.log`).
