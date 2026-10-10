# Notification diagnostics — 1.0.7

The review list and confirmation form now show a configured source name or
installed app label. If neither is available, generic/unknown sources fall back
to their package identity instead of the indistinguishable Extended source label.
Installed label lookup runs off the UI thread. Source labels do not establish
trust or change package selection.

The form always shows the review reason, including specific explanations for
missing/multiple amounts, unclear direction, conflicting direction, card-entry
review, non-booking content and currency/summary ambiguity. Unmapped reasons
retain the existing status explanation.

Content suggestions show the amount and transaction type independently, with an
explicit Unknown value when unavailable. They remain draft suggestions and do
not represent confirmed parser results. Missing category guidance explains that
the user must select a spending purpose; the app does not invent a merchant.

Recognition details exposes the original package, parser source, status, reason
code, attempted parser version and processing attempts. The existing parser
sample preparation dialog is accessible here; its editable JSON now includes
the installed AutoLedger version, parse status, reason and attempts. Copying
still requires review confirmation and marks the clipboard content sensitive.
There is no automatic upload or external transmission.

This does not change notification retention or save labels historically; removed
source labels fall back to the installed label/package. Parser version displayed
is the version recorded by the existing processing pipeline, not a detailed
trace of every fallback parser. Existing raw-notification storage is reused;
no database migration is required. No tests were added or run for this revision.

Debug and signed release builds succeeded; lint: zero errors, two warnings.
Log: `app/build/reports/verification/20261008-201526-916721-local.log`.
The printed 201-test XML count is cached historical evidence. No live-device
visual inspection was performed for this revision.
