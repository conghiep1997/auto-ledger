# Dashboard and notification cleanup

- Dashboard shows income and expenses once, with a privacy control. Net cash flow and its explanatory formula have been removed.
- Category donut and income/expense bars appear directly below the summary whenever amounts are visible. No chart expansion step is required. Empty data still shows the chart empty state.
- Notification review exposes individual deletion and deletion of all original notifications across sources, statuses and pages. Confirmation states that booked transactions remain. Cleanup uses the existing bounded batches and refreshes linked transaction evidence text.
- Wallet intake (MoMo or enabled financial extended sources marked WALLET) requires debit/payment evidence; incomplete debit messages remain available for manual review. Promotions, credits, refunds, reminders and failed/pending payments are filtered before persistence. Bank and order source intake is unchanged. New layouts without recognizable debit evidence need a real notification sample; filtering never infers a booking.
- Settings keeps controls and safety confirmations while removing repeated explanatory paragraphs.

Reference: https://www.momo.vn/quan-ly-chi-tieu (expense overview and category reporting). This change does not reproduce the MoMo app layout.

## Verification (2026-10-11)

- Debug APK and instrumentation APK built successfully.
- Lint: 0 errors, 12 warnings.
- Full local run: 303 tests, 301 passed; SourceDiscoveryLocalUiTest and CaptureHealthUiTest each had one asynchronous UI failure. Rerunning those two classes passed all 10 tests without code changes. The filtered XML replaces full-run XML; the original full result is retained in `app/build/reports/verification/20261011-134705-298356-local.log`.
- Android ReportChartsUiTest: 4/4 passed, including privacy/recreation and large text.
- Android bulk deletion and debit-only MoMo intake: 2/2 passed.
- Dashboard device screenshot inspected: empty report shows clear empty states rather than fabricated chart data.

## Follow-up: reduce dashboard density

The dashboard now contains period selection, income/expense summary, charts and recent transactions. Period types are selected from a menu on the date label; the privacy button shares that row. Removed comparison, budget, due-date and classification notices from the summary, the separate period-history button and CSV action, and the onboarding card. Source/access actions remain below the main content. Recent transactions has one period-scoped View all action. The category card hides refund mode and instruction text and shows three categories before expansion. The trend card omits its explanatory paragraph. The dashboard summary omits the refund formula.

Follow-up validation: full local run 303 tests / 301 passed, with the same two asynchronous source-screen failures; both classes passed 10/10 in the focused rerun. All 25 LedgerUiTest tests passed in the full run. Debug build and lint completed (0 errors, 28 warnings). ReportChartsUiTest passed 4/4 on Android after waiting for UI privacy state rather than only the settings flow. Screenshot `app/build/reports/ui-screenshots/dashboard.png` visually inspected.

## Visible empty charts

Empty category reports now draw the neutral donut track and zero total; empty time reports draw the column chart grid without fictitious bars. An explicit show-amounts action explains how to reveal charts while display privacy is enabled. Added Android checks for both empty plot canvases and the dashboard donut canvas, rather than asserting only chart titles.

## Chart visual redesign

Reference inspected: official MoMo expense overview image at https://homepage.momocdn.net/blogscontents/quan-ly-chi-tieu-main-page-260511144057.png (linked by https://www.momo.vn/blog/ung-dung-quan-ly-tai-chinh-ca-nhan-pho-bien-nhat-c103dt2282). Category colors, compact visual hierarchy and compact actions informed this design; AutoLedger retains its own theme.

Cards use 24dp corners, a thicker donut with a measured center total, stable category colors and percentage meters. Totals wider than the donut hole move below it without truncation. Bars have rounded corners, softer grid lines and fewer date labels. Compact charts replace text-heavy previous/next controls with accessible arrow buttons and show financial detail only after selection. Zero-data and display privacy behavior remain covered. Populated visual fixtures are local to instrumentation compositions and never inserted into the user ledger.

Validation for visual redesign: 25/25 LedgerUiTest local tests passed; debug build, test APK build and lint passed (0 errors, 28 warnings). Added populated compact overview interaction and screenshot tests, and a long-total test at 1.8x text on a narrow layout. Populated and large-amount PNGs were inspected. Donut sector boundaries use flat stroke caps so small slices do not gain visual area from rounded endpoints; column corners remain rounded.

## Code review and APK verification

Fixed wallet debit word boundaries and negative payment states, rejected group summaries and OTP messages, and retained completed payments that mention an applied voucher. Compact category charts always use expenses even if a saved report was showing refunds. Trend selection resets when time buckets change. Refund-only reports retain a neutral plot frame and point/history controls; Android regression coverage opens the exact refund bucket.

Full local run: 305 tests, 304 passed, one SourceDiscoveryLocalUiTest asynchronous timeout (log `app/build/reports/verification/20261011-151656-195876-local.log`). Focused rerun after final edits: wallet policy and SourceDiscoveryLocalUiTest, 11/11 passed; debug APK, test APK and lint succeeded, 0 lint errors / 28 warnings (log `app/build/reports/verification/20261011-152030-318331-local.log`). The focused rerun does not establish a passing full suite.

Android ReportChartsUiTest passed 9/9 on emulator-5554 after installing the rebuilt APKs, including refund history, bucket changes, empty charts, privacy and large amounts (log `app/build/reports/verification/20261011-152246-696697-device-targeted.log`). Final debug APK: `app/build/outputs/distribution/apk/debug/AutoLedger-v1.0.14-debug.apk`, 49,564,172 bytes.

Lint cleanup: removed 28 unused string/plural resources from default, Vietnamese and English variants (84 declarations), after checking production, test and script references. Final lint reports no issues; debug and test APK builds passed. Log: `app/build/reports/verification/20261011-152640-656693-local.log`. No new tests were run for this resource-only cleanup.

## Review fixes: intake, history and compact layout

Wallet intake retains completed payments with reward/recipient/request notes for parser review; explicit failed/cancelled states still reject intake. Dashboard View all now clears period/search/source filters and opens all active transactions, matching the global recent list. Long period labels move above the navigation/privacy row only when measured space is insufficient. Compact bars use 16dp minimum buckets and support long-press dragging to select a day while ordinary swipes scroll; automatic centering pauses during dragging. Added a 31-day October / 1.8x font Android regression checking a single-line label and exact last-day history. Updated the previous period-scoped history test to the new behavior.

Focused local tests: 31/31 passed (wallet policy and LedgerUiTest). Final debug and signed release APK builds passed; lint reports no issues. Android privacy tests now await ready report data before locating lazy-list charts rather than assuming the eye state implies data readiness.

Final Android chart suite: 10/10 passed, including October large-text and privacy/recreation. Log: `app/build/reports/verification/20261011-171359-331490-device-targeted.log`.

## Separate donut categories and non-overlapping date ticks

Donut plots all positive categories independently with distinct built-in colors. Removed the gray aggregate for categories beyond the top five, the gray track behind populated slices, and selection dimming. Only empty charts keep a neutral track. Legend colors match every slice; the selection uses stroke thickness. Compact axis ticks now use measured bounding intervals with an 8dp gap and reserve space for the last date; partly clipped labels are hidden at viewport edges. Visibility uses derived state to avoid per-pixel recomposition.

Android chart suite passed 11/11 before the derived-state performance cleanup, including a seven-category donut screenshot and 31-day large-text label overlap checks. Images pulled from the emulator and inspected.

Final builds passed for debug/release and test APK, lint no issues. Both focused Android regressions passed again after derived-state cleanup (log `app/build/reports/verification/20261011-195746-265694-device-targeted.log`); release signature verified.

## Withdrawal category

Added default WITHDRAWAL category and localized Cash withdrawal/Rut tien labels, exposed within expense purpose options and category selectors. Startup inserts missing defaults without overwriting existing category configuration. Donut uses a dedicated color. This adds classification only; automatic notification parsing and transfer ownership logic are unchanged.
