# Navigation update — 2026-10-08

Bottom navigation is **Overview · Transactions · Add · Plans · Settings**. Add remains an action rather than a selected destination. Plans contains monthly budgets and recurring income/expense entries. Entering Plans selects the monthly reporting period; activity recreation retains the destination and selected settings subpage.

Categories and automatic rules are available under **Settings → Manage → Category**. Named cash sources and account history are under **Settings → Manage → Sources / accounts**. Security controls appear first in Settings. Source configuration, language, reporting timezone, exports and backups remain available.

Overview begins with the reporting-period controls and financial summary rather than a planning shortcut. Its source-setup action opens source configuration directly. Charts remain on Overview, so no separate Reports tab was added.

Screen headings follow the active destination, including Plans, review, category management, accounts, capture health and source setup. The bell opens review from every tab. Android Back returns review to transaction history, settings subpages to Settings, and other main tabs to Overview. Account history and its nested review screen unwind before returning to Settings. Modal dialogs retain their own dismissal handling.

Tests exercise destination recreation, bell navigation, Back handling, category/rule dialogs, language changes and existing data flows. Legacy UI checks now navigate through Manage and scroll the settings list to controls below the fold.

## Verification

- 192 local tests passed on the final code, with no failures or skipped tests.
- Full Pixel 7 API 33 regression: 108 tests passed. Interrupted-restore preparation and recovery each passed in separate processes after force-stop/relaunch.
- Offline `test lint assembleDebug assembleDebugAndroidTest` succeeded. Lint: 0 errors, 1 existing UseKtx warning.
- Debug APK installed as an update. Overview, Plans and Settings screenshots inspected under `app/build/reports/device-acceptance/navigation-screens/`.
- The first full native run exposed a duplicate review heading. The final code renders a single heading for root review, account overview and capture health; the complete native suite was rerun successfully after this fix.
- Device results: `app/build/reports/device-acceptance/extended-sources-full-regression-final.txt`, `restore-process-prepare.txt`, and `restore-process-assert.txt`.
