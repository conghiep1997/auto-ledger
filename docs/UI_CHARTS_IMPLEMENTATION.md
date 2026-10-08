# Dashboard charts and adaptive layout — 2026-10-07

Overview now includes an income/expense column chart and a spending line chart. Tap a bar/point or use the selection buttons to inspect amounts. History actions filter to the selected time interval and income, expense or refund type. Expenses are gross before refunds; refund amounts are shown separately. Ignored transactions and internal transfers are excluded.

## Data and interaction

- Day: approximately two-hour buckets; week/month: calendar days; year: calendar months; custom ranges: up to 12 calendar intervals.
- Calendar boundaries use the reporting timezone, including daylight saving transitions. Intervals are contiguous with exclusive end bounds; empty buckets remain zero.
- SQLite returns at most 31 buckets × 3 types rather than loading individual transactions. Room observes transaction and transfer-link changes. No database schema migration or chart library dependency was added.
- Horizontal scrolling preserves readable date labels and tap areas. Selection buttons scroll the selected point into view and provide an alternative to precise canvas taps. Amount hiding removes the financial charts from Overview.
- No-data periods display a compact empty state. Failed chart reads show retry; loading does not display fabricated amounts.

## Layout

- Main content is centered with a maximum width of 1200 dp; bottom navigation is capped at 960 dp.
- Charts appear side by side above 840 dp when font scale is at most 1.3; otherwise they stack vertically.
- Summary income/expense cards stack for narrow windows, large text or long amounts. Full amounts can wrap instead of clipping.
- Chart labels scale their spacing with font size. Legends and action buttons wrap as needed.
- Category donut shows the five largest categories, a selected smaller category if applicable, and a gray aggregate of remaining categories. Legend amounts appear below labels; full category details remain available. Center text is bounded to avoid overflowing the ring.
- Vietnamese and English strings use the existing Android locale mechanism.

## Verification

- 190 local tests passed, including calendar/DST partitioning, exact boundaries, zero buckets, refunds, ignored entries, internal transfers and edited transaction types.
- Native SQLite report aggregation passed on Pixel 7 API 33.
- Three focused UI checks passed on the phone and a simulated wide window (2560×1600 at 240 dpi): point/history interaction at 1.8× font scale, financial-chart hiding, and long amounts on a 320 dp window.
- Debug APK and instrumentation APK built successfully. Android lint: 0 errors, 1 existing warning.
- Evidence: `review-evidence/report-charts-phone-results.txt`, `review-evidence/report-charts-tablet-results.txt`, and screenshot folders `report-charts-phone/` and `report-charts-tablet/`.

The wide-window checks exercise responsive layout on the emulator; they are not physical tablet testing. No performance benchmark or comparison with the previous period was added in this change.
