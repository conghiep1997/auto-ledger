# UX review and changes — 1.0.5

## Follow-up review — current source

- Extended source status distinguishes disabled sources, missing notification
  access, reconnection and readiness, using the same access state as source setup.
- History moves the amount visibility action into the root toolbar; standalone
  history retains its own control. The notification bell shows the review count
  and exposes that count to accessibility services.
- After source setup, the dashboard uses a compact access reminder with expandable
  help. Initial setup retains the full reminder and its primary permission action.
- Period controls wrap whole labels onto additional rows on narrow screens or at
  large text sizes, instead of splitting English words across fixed-width segments.
- Order-source copy now explains payment matching and conditional automatic booking.
- Privacy tests explicitly select an unfiltered history, scroll to evidence and
  restore the previous amount visibility and ledger selection after each test.

### Follow-up verification (2026-10-10)

- Full local suite: 267 tests, zero failures/errors/skips, with lint and both debug
  APK builds. Log: `app/build/reports/verification/20261010-152208-860416-local.log`.
- After the final adaptive period controls, 28 focused history/source UI tests
  passed. Log: `20261010-153359-597438-local.log` in the same directory.
- Final lint and debug builds passed with zero lint errors and five existing warnings.
  Log: `20261010-153239-628331-local.log`. Its displayed test count is cached;
  this build did not execute tests.
- Final emulator batch: 37 tests passed across notification repository, navigation,
  learned features and source discovery. Log: `20261010-152906-696044-device-targeted.log`.
- English at 320 dp / font scale 1.5: the manual entry, history, privacy and account
  history flow passed. Log: `20261010-153402-329673-device-targeted.log`. Captures:
  `app/build/reports/ui-screenshots/history-en-320dp-font150.png` and
  `dashboard-hidden-en-320dp-font150.png`. Display density and effective font scale
  were restored to 420 dpi and 1.0. These checks do not cover all OEM devices.

This is a review of the current source snapshot, including existing modified and
untracked files. It does not infer scope from a clean Git diff.

## Findings and implemented changes

| Area | Problem | Change |
| --- | --- | --- |
| Money sources | Source names squeezed beside a switch and two icon buttons | Name/status and switch occupy their own row; labeled edit/delete actions wrap below |
| Add a source | Narrow popup loses room when the keyboard opens | Dedicated task screen with a bounded results list and fixed add action above the keyboard |
| Source setup | Several competing setup methods and technical details on the main screen | Quick app selection is primary; manual setup, parser settings and reprocessing are under Advanced |
| Source setup | Permission paragraphs obscure the next action | A short permission card states whether access is needed, ready or reconnecting; instructions expand on demand |
| Source editing | Technical package field and long edit caption | Package configuration is collapsed; editing has a separate scrolling form and fixed save action |
| Removing a source | One tap deletes the source and learned templates | Confirmation explains that saved transactions remain and learned source templates are removed |
| Small-screen navigation | Equal-width tab labels break into fragments at 320 dp / 150% text | A two-row navigation layout preserves four destinations and a separate add button |
| Page header | Logo squeezed into multiple lines beside actions | The small logo is hidden at large text sizes; the source page removes redundant header actions |
| Source feedback | Success banner persists and moves controls when dismissed | The capture Updated message uses a temporary snackbar without moving the layout; errors remain available |
| Account history | Nested history stays in Settings with an account heading | Opens the root Transactions destination; Back returns to Accounts |
| Option lists | Extra action required to expose search | Search is immediately visible in a full-height choice screen; Vietnamese accent differences are ignored |
| Long forms | Save action and fields compete for a small popup | Shared task frame for source editing, budgets, recurring entries, rules, timezone, transfer selection, review, transaction editing and backup |
| Manual entry | Account field hidden with optional date/time controls | Account entry is visible in the main form |
| Recurring entries | Date must be typed in ISO format | Uses the localized calendar picker |
| Budgets / recurring entries | Amounts open a text keyboard; invalid input has no explanation | Numeric keyboard, validation message and formatted amount preview; existing amount parser accepts supported separators |
| Planning | Raw dates, unlabeled month arrows and cramped action groups | Localized dates, accessible previous/next controls and wrapping actions |
| Planning deletion | Budget/recurring removal occurs immediately | Confirmation preserves the distinction between a plan and already recorded transactions |
| Catalog / review | Long labels and actions compete in a single row | Category headings and actions are separated; action groups wrap |
| History / review pagination | Previous/next words crowd the page indicator | Icon controls retain accessible previous/next labels |
| Accounts / account filter | Generic sources expose a technical package identifier | Uses the saved source name when that identifier matches a configured source |
| Transaction cards | Amount and category compete for horizontal space | Category and full formatted amount use separate lines |
| Confirmations | Long names/warnings may exceed a small popup viewport | Shared confirmation text can scroll while actions stay visible |
| Settings | Money-source setup appears below secondary controls | Source setup is placed first |

## Review coverage

Read the dashboard/history/navigation, accounts, planning, catalog/rules,
notification review, manual entry, source discovery and editing, capture health,
backup, shared choice/date/form components, charts, parser-sample export and the
locked activity surface. Charts and lock behavior were reviewed without a design
rewrite. The four main destinations retain separate roles.

## Evidence and limits

Build/lint logs and device captures are recorded below. Earlier
1.0.3 test counts are historical, not verification of this revision. No unit or
instrumentation test suite is run for this UX revision.

Device inspection uses the existing Android 16 KB emulator, narrow width (320 dp)
and font scale 1.5. Temporary source preferences are backed up within the debug
app sandbox and restored after the inspection, along with the original app
locale, display density and font scale. Screenshots contain a temporary Camera
source solely to inspect populated list geometry; it is not a bank integration.

This inspection does not establish compatibility with every OEM, every font
scale, landscape or every financial-data combination. Account-history routing,
review and some data-dependent states require a later full regression run.

### Final 1.0.5 evidence

- Debug and signed release builds succeeded. Lint: zero errors, two warnings.
  Log: `app/build/reports/verification/20261008-194600-630112-local.log`.
- Release: `app/build/outputs/apk/release/app-release.apk`, version code 6,
  13,516,104 bytes. APK signature verification passed with one signer (v3).
- Native packaging check passed ELF and ZIP 16 KB alignment for all 12 native
  libraries across the four packaged ABIs.
- Debug installation and launch succeeded on emulator-5556. Visual inspection
  covered English and Vietnamese at 320 dp and font scale 1.5. The original
  source preferences, app locale, density and font scale were restored.
- Source selection, selected-app action above the keyboard, source editing,
  long source names, deletion confirmation and adaptive navigation were inspected.
  Planning amount entry showed its numeric keyboard and formatted preview.
- Representative captures in `app/build/reports/ui-screenshots/ux-1.0.5/`:
  `picker-vi-320dp-font150.png`,
  `picker-selected-keyboard-320dp-font150.png`,
  `edit-source-keyboard-320dp-font150.png`,
  `sources-long-name-scrolled-320dp-font150.png`,
  `source-delete-confirm-320dp-font150.png`.
- Diff whitespace check passed with CRLF-aware configuration. No automated
  regression tests were run; test totals printed from older XML are cached.
