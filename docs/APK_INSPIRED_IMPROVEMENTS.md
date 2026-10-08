# APK-inspired improvements — 2026-10-07

## Implemented

- Independent income, expense and refund entry: Add action on dashboard/history and actionable empty states. Amount is required; category, note, source name and date/time are optional. The current reporting timezone is used. A saveable UUID and repository identity make retries idempotent; separate drafts can record identical real purchases. Validation/save errors keep the draft open. Transactions use MANUAL provenance without a fabricated raw notification. Existing editing, CSV, reports and encrypted backup include these records without a schema change.
- Immediate All/Income/Expense history chips preserve the other selected filters and reset pagination. Detailed source/account/category/status/date filters remain expandable.
- Dashboard amount hiding persists in DataStore. Hidden mode masks summary values and omits category charts and recent transaction content to avoid revealing amounts through other dashboard elements. The startup state is hidden until the preference is read. This preference applies to the dashboard; history, editors and exported files retain their data.
- Reporting supports day, Monday-based calendar week, month, year and inclusive custom date ranges. SQL uses exclusive end timestamps and reporting-zone calendar boundaries, including DST. History navigation and CSV export use the same selected range. Category-chart state resets when the range changes. Report period and anchor date persist alongside existing history filters.
- Settings → Sources/accounts groups recorded sources and account identifiers, with direct history navigation. Manual entry can create a named cash source inline and reuse existing names. No account setup is required before saving. Grouping does not infer account ownership, opening balances or total assets. Groups are lightweight and bounded to 200 choices; transaction history retains its existing 50-row pagination. Account labels are not bank authentication.
- All new strings are available in Vietnamese and English. Add action has an explicit accessibility label.

## Accounting and storage

Monthly or period net cash flow remains income minus expenses plus refunds; confirmed own-account transfers are handled by existing accounting rules. No balance/assets label was substituted for cash flow. Manual source names live in transaction account identifiers, so encrypted backup restores them with the records. Existing bank source app setup and capture-health guidance remain available.

## Verification

Local regressions cover manual-entry retry versus distinct drafts, edits, raw cleanup, account grouping/filtering, standalone backup restore, draft recreation, privacy-state recreation, selected-month navigation and report date boundaries including leap year/DST. A native Pixel 7 test covers creation, keyboard dismissal, saved draft recreation, period-history navigation, quick type filtering, hidden dashboard and source history. Verification results follow after execution.
Verification on 2026-10-07: **165 local tests passed**, debug and instrumentation APK builds passed, lint **0 errors / 1 existing UseKtx warning**. **3 Pixel 7 API 33 native tests passed**: end-to-end UI plus standalone retry/cleanup and named-account grouping/filtering database contracts. Native screenshots under build/apk-review/implemented/learned-features were visually inspected. Synthetic transaction cleanup is scoped to the created row; the UI test restores preferences.
