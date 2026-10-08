---
name: autoledger-ui-review
description: Review or change AutoLedger Android Compose navigation, layout, localization and amount visibility, using known regression patterns. Use only for the AutoLedger project.
---

# AutoLedger UI review

Work from the AutoLedger root containing `settings.gradle.kts`. Review the requested surface, not the whole app by default. For review-only requests report findings first; fix concrete in-scope defects when fixes are authorized. Separate reproduced defects from design suggestions.

## Read the smallest relevant slice

- Navigation: `app/src/main/java/com/hipeteam/autoledger/ui/ledger/LedgerScreen.kt`; settings routes in `SettingsScreen.kt`; nested history/review in `AccountsScreen.kt`.
- Summary/privacy: `DashboardSummary.kt`, dashboard branch in `LedgerScreen.kt`, `settings/SettingsRepository.kt`.
- Planning: `PlanningScreen.kt`; amounts/categories already have shared helpers `money` and `categoryLabel`.
- Logo: `scripts/Generate-BrandAssets.py`, `docs/brand/README.md`. Maintain vector masters and regenerate matching launcher assets; don't redesign from memory.

Paths above are under the `com/hipeteam/autoledger` source package unless fully qualified. Search with `rg -n`, then read bounded ranges and affected callers/tests. If Git has no baseline or files are untracked, state that the review is a source snapshot; an empty `git diff` does not establish scope.

## Known failure patterns

- Root destination, nested page, heading and selected bottom tab must agree. Check bell navigation from Plans and Settings subpages, Android Back, visible Back, activity recreation, and dialogs. One owner renders the page heading; nested review must not show two equivalent Back actions.
- A destination move changes its callers and UI tests. Search old labels/routes across `main`, `test` and `androidTest`. Save source/setup subpages across recreation; don't reopen them blindly in tests after recreation.
- LazyColumn nodes below the fold may not exist yet. Scroll the tagged container with `performScrollToNode` before acting. Use `screen-title` for page headings and `settings-list` for settings scrolling. Don't hide real duplicate headings with `.onFirst()`.
- Device tests inherit saved language, amount visibility and filters. Set needed preconditions, preserve/restore prior preferences, and avoid assuming `filters = 0`. Distinguish a real UI failure from stale test navigation.
- Use string resources in default/vi/en and shared amount/category formatting. Check a narrow screen, large text and English after changing financial cards. Measure formatted text rather than declaring a fixed digit capacity; keep full amounts readable.
- Amount hiding must cover net cash flow, refunds, charts and recent rows that could reveal income indirectly. It is display privacy, not an app lock. Respect saved visibility choices and state the actual scope.

Complete edits before verification; never modify sources/resources while their build/lint is running. Apply the project's verification skill only when execution is needed. Report fixes, evidence and remaining limits without claiming all UI is optimized.
