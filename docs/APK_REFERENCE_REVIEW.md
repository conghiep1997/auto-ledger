# APK reference review — 2026-10-07

Reference: `Quản lí thu chi_1.0.0.apk`, package `com.quannv.manager_financial_app`, version 1.0.0. Inspected locally with Android aapt and ZIP/native string extraction. Flutter AOT app; extracted symbols are evidence of components, not recoverable original Dart source or proof of runtime behavior.

## Findings and adaptations

- Native strings identify TransactionFilterSheet, TransactionRangeFilterChanged, TransactionFilterCleared and TransactionQueryChanged. AutoLedger now keeps search visible and collapses detailed filters behind a labeled button with an active-condition count. Clear filters remains reachable while collapsed; pagination alone does not show a misleading clear-filter action.
- TransactionSummaryScreen, TransactionRangeFilterChanged and `_goToTransactions` indicate reporting and date-filter navigation components. AutoLedger adds an explicit monthly-history action below its summary. It opens active transactions within the selected report month using the reporting timezone, clears unrelated stale filters and resets pagination. The existing recent-history shortcut retains its behavior.
- AutoLedger history now groups each loaded page by calendar day in the reporting timezone, with localized date headings. This is an independent usability improvement, not a visually verified feature of the reference APK. Pagination and transaction amounts are unchanged; a day split across two pages receives a heading on both pages.
- The reference also contains transaction creation/editing components, category icons/colors, account filters, overlay/boot-service components and indexed local SQLite tables. These establish further comparison areas, but do not establish that those implementations outperform the existing app. No original assets or binary code were copied.

## Limits

Initial inspection was static because the emulator was offline. The follow-up below supersedes the runtime UI limitation. Calculation rules, notification reliability, populated-data behavior and data integrity remain unverified.

## Verification

Regression coverage added to LedgerUiTest for selected-month navigation, removal of stale filters, filter expansion/collapse and clearing. Standard local unit tests, debug build and lint are run for this change. See Gradle reports under app/build/reports and the debug APK under app/build/outputs/apk/debug/app-debug.apk.
Final verification: offline testDebugUnitTest, assembleDebug and lintDebug succeeded on 2026-10-07. 158 local tests passed (0 failures/errors). Lint: 0 errors, 1 existing UseKtx warning. History screenshot visually inspected; reference APK runtime remains unverified.

## Pixel 7 runtime follow-up

On 2026-10-07, emulator-5554 connected successfully. Installed the reference APK and opened its activity. Inspected the terms/onboarding, dashboard, manual-entry form, category picker, empty history, filter sheet, empty statistics, settings, parser-template form, accounts and bank-selection form. Screenshots and UIAutomator hierarchies are saved in `build/apk-review`. No financial-source permissions were granted and no financial transactions were saved.

### Verified strengths and proposed priorities

| Observation | Assessment for AutoLedger |
| --- | --- |
| Persistent center + button opens manual income/expense form | High priority: independent manual entry would cover cash and missed notifications. Existing AutoLedger manual review is tied to a received notification; this requires real repository/provenance/backup work. |
| Manual form emphasizes amount and income/expense selection, opens numeric keyboard | Good order for a future manual-entry flow. Keep category/date/note optional or progressive. |
| History has immediate All/Income/Expense chips, with detailed filters in a bottom sheet and explicit Apply/Reset | High priority: add quick type choices without opening advanced filters; staged filters can avoid intermediate list refreshes. |
| Empty history has an Add transaction action | Make empty states lead directly to a supported action. AutoLedger can currently point to source setup or review; add manual entry only once persistence is implemented. |
| Statistics supports day/week/month/year/custom dates, source selection and time-series section | Useful next reporting milestone. Queries and labels must share the same reporting timezone; test boundary days and large totals. Empty UI verified; populated charts not verified. |
| Dashboard masks financial amounts and displays an eye control | Useful privacy pattern. Actual toggle behavior was not exercised; AutoLedger could use a persisted preference and accessible control. This is distinct from screenshot blocking. |
| Categories have labeled choices; accounts and banks are managed separately | Account filtering is useful with multiple accounts, but requires confirmed identity and opening balances. Do not infer ownership from notification text. |
| Bank form filters installed apps and provides a manual tab | Useful discoverability pattern; app-name matching is not publisher verification. AutoLedger already supports source-app selection. |
| Parser-template form exposes sample input, sample analysis and amount/income/expense regex | Potential advanced tool. Prefer validated previews and explicit confirmation rather than auto-booking. Correctness of generated regex was not tested. |

### Weaknesses observed and implementation cautions

- Dashboard permission card occupies most of the first screen at Pixel 7 default scale. It groups notification access, app notification permission, overlays, battery exemptions and autostart under one warning. Better use a concise capture-status card with expandable per-feature guidance.
- Manual-entry form shows an unavailable account field with instruction to visit Settings, without a direct create-account action in that form. This interrupts first-use entry.
- The entry form contains both custom content and content inputs without an immediately clear distinction in the visible form. Prefer one optional note unless separate purposes are explained.
- With the keyboard open, the save area lies near/below the keyboard edge. Reaching save needs additional interaction; a future AutoLedger form should keep primary actions reachable and support scrolling.
- Labels such as Rule Engine, regex and group numbers increase the learning burden for ordinary users. Keep technical configuration in an advanced section.
- History/statistics use a Số dư label; dashboard/accounts use Tổng tài sản. Empty values do not establish their accounting semantics. AutoLedger monthly net cash flow must not be relabeled as account balance or assets without opening balances and account reconciliation.

### Verification boundaries

This follow-up verifies actual navigation and visible empty-state UI on the reference app. It does not establish parser accuracy, duplicate handling, notification delivery, restore safety, performance with large datasets or populated-chart correctness. These findings are analysis and implementation priorities; this follow-up did not change AutoLedger source code or rerun its previous tests.