# AutoLedger visual design

Updated 2026-10-03. Native Kotlin/Compose UI; no additional UI or chart dependencies.

## References and decisions

- [Monzo home-screen redesign](https://monzo.com/blog/2023/08/01/see-into-the-future-of-monzo): a clear overview and recent activity. This is a historical design reference, not a claim about the current Monzo layout.
- [Copilot Money dashboard overview](https://help.copilot.money/en/articles/6045480-dashboard-tab-overview): prioritize monthly financial information, categories and recent transactions.
- [Revolut analytics](https://help.revolut.com/en-PL/help/accounts/budget-and-analytics/how-can-i-see-my-spending-and-income-analytics/): reference for separating income and spending analysis.

AutoLedger uses its own visual language: neutral backgrounds, white/light or slate/dark cards, an indigo primary accent, teal income and warm orange expenses. A navy-to-indigo summary groups net cash flow and income/expenses into one card. Refunds and net expenses appear in smaller supporting tiles. Category donut and cash-flow bars use the existing reporting data, with full monetary labels and percentages rather than color alone.

## Shared styling

| Role | Light | Dark |
| --- | --- | --- |
| Background | `#F5F6FA` | `#101420` |
| Card surface | `#FFFFFF` | `#191F2E` |
| Primary accent | `#4F46C7` | `#BCB7FF` |
| Income accent | `#087F70` | `#71D9C1` |
| Expense accent | `#B85A36` | `#FFB596` |
| Primary text | `#20283F` | `#EDF0F9` |
| Supporting text | `#636D83` | `#ADB6CB` |

Typography uses the system font with explicit weight/line-height hierarchy. Cards use 20–24dp corners and consistent 16–24dp inner spacing. History filters wrap onto additional rows; transaction rows show direction, source, signed amount and supporting details. Categories use initial badges; Settings groups source access, reporting, data and privacy into separate cards. Existing confirmations and transaction behavior remain in place.

## Verification

`test lint assembleDebug assembleDebugAndroidTest assembleRelease` passed. 69 local tests passed; lint reported 0 errors and 14 dependency notices. Chart selection/refund separation, navigation, category dialogs and transaction editing are covered. Source setup tests count editable package fields rather than depending on LazyColumn prefetch size.

The final debug APK was installed on Pixel 7/API 33. Dashboard, history, categories and settings were visually inspected; dashboard was also inspected in dark mode. Screenshots are under `app/build/reports/device-acceptance/`, including `dashboard-dark.png`. Populated transaction/chart screenshots under `app/build/reports/ui-screenshots/` use test fixtures or synthetic data, not real imported emulator banking notifications.
