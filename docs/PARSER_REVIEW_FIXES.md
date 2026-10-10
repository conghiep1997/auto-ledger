# Parser review fixes — 1.0.8

- VIB parser v3 returns CARD_CREDIT_REQUIRES_REVIEW for a positive credit-card
  booking. A card repayment or refund is no longer automatically counted as
  income by the direct VIB route. The extended-source route propagates the same
  ambiguity instead of falling through to sign-based income recognition.
- Generic parser v5 preserves package scope plus the observed card suffix:
  `test.myvib#card:5443`. Multiple known cards remain separate in account/history
  filters and show the configured source name plus masked suffix. Fully masked
  cards retain package-only identity because no suffix is available.
- ParseAttempt records the version of the final attempted parser, including
  fallback success, unsupported content and parser exceptions. Repository rows
  use this metadata rather than the initial source's default parser version.
  Group summaries have no attempted parser version. No database migration is
  required; existing diagnostic records update when explicitly reprocessed.
- Review suggestions use a single valid signed VND amount with transaction
  wording to suggest direction. Card credits, conflicting wording, multiple
  amounts, points, transfers and unsafe messages remain conservative. These
  hints do not automatically create transactions.

Existing generic transaction fingerprints retain their event identity when a
card suffix becomes available. Explicit reprocessing can refine an unprotected
existing account association; existing transfer membership/immutable identities
continue to trigger review when the identity would change. New parsing rules
do not rewrite already recorded income or user-confirmed transactions during
an app update. Previously misclassified card credits need manual correction in
their existing transaction; reprocessing alone does not remove that transaction.

Focused validation ran 55 tests with zero failures/errors, including six new
MyVibRegressionTest cases and a repository persistence regression.
Log: `app/build/reports/verification/20261008-202216-512069-local.log`.
The lint summary printed with that focused run came from an earlier report.

Full local suite: 208 tests, zero failures/errors/skips, executed on this
revision. Debug and signed release builds passed; lint zero errors/two warnings
(report produced during the first full build and reused on the retry).
Log: `app/build/reports/verification/20261008-202830-126211-local.log`.
The first full run exposed two obsolete LedgerUiTest selectors from the earlier
full-screen form/source-title redesign. They were updated to the accessible
close action and current tagged heading; the complete suite then passed.
No device instrumentation or live MyVIB notification run was performed here.
