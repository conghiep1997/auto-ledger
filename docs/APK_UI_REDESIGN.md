# Reference-inspired UI redesign — 2026-10-07

The reference APK informed the visual hierarchy and navigation, while AutoLedger keeps its automatic notification capture, parsers, deduplication, categorization rules, accounting and review workflows.

## Applied patterns

- Slate blue palette, pale background, rounded surfaces and outline category icons.
- Five-position bottom navigation with a prominent central Add action and accessible destination labels.
- Dashboard with a net cash-flow card, privacy toggle and separate income/expense cards. The amount remains cash flow rather than an inferred bank balance.
- Segmented period and transaction-type controls, rounded search field and an advanced-filter bottom sheet using the existing filter state.
- Full-screen manual entry with a prominent amount, category selection sheet, optional details and a persistent Save action. Existing draft recovery, validation and idempotent saving remain intact.
- History rows prioritize category and signed amount, with description, source and time below. Empty charts no longer reserve a large blank canvas.

Source setup, capture health, review shortcuts, refunds, transfer linking, export, backups and settings remain available. No capture/parser/repository behavior was changed in this visual redesign.

## Verification

165 local tests passed. Four Pixel 7 API 33 instrumentation tests passed, covering manual-entry/history/privacy and the existing automatic review UI. Debug and instrumentation APK builds passed. Screenshots were inspected for the populated history and manual-entry screens; evidence is under `build/apk-review/redesign/learned-features/`. Test data was cleaned up by the tests.

The current debug APK is `app/build/outputs/apk/debug/app-debug.apk`. The design uses independently drawn icons and Compose components rather than extracting assets from the reference APK.

Final verification: lint reports 0 errors and 1 existing UseKtx warning. The refreshed debug APK was installed and opened on Pixel 7; the dashboard screenshot is build/apk-review/redesign/dashboard.png.
