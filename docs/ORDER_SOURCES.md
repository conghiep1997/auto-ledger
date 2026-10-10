# Order and ride notification sources

Version 1.0.11 adds `SourcePurpose.ORDERS` separately from financial account type.
The app picker suggests Grab / GrabFood / GrabCar and Xanh SM labels for manual
review only. Labels are discovery hints, not verification of package authenticity.
Users explicitly select installed apps and can edit the purpose in source settings.
Other delivery apps can be selected through search or All apps and assigned Orders / rides.

Order sources retain notifications in the existing encrypted inbox. Registry and
generic parser both prevent automatic booking, including learned rules and accidental
built-in parser mappings. Review explains that order completion is not payment proof.
Manual booking requires confirmation that payment/refund completed and that the ledger
does not already contain the transaction. The repository enforces this too. If the bank
already recorded the payment, the order notification is attached to that existing
bank transaction without booking a second one. A match requires an exact amount, the
same direction, a ±15 second window, exactly one eligible parsed bank transaction,
and exactly one eligible order notification. The order text must itself parse as a
successful payment/refund; learned templates are not used for this match. If no bank transaction matches after the 15-second decision window, a successfully parsed order payment/refund is recorded automatically. Unparseable order messages and multiple matching bank transactions remain in manual review. The pending decision resumes after app process restart. If the bank notification arrives after the 15-second booking, the app continues exact matching for five minutes from transaction time. A unique match replaces the provisional order-only row with the bank transaction; multiple matches remain separate for manual review. No fuzzy amount comparison is used.

Purpose is stored in the existing settings JSON and encrypted backups. Older settings
infer Orders for the suggested service labels and Financial otherwise; an explicit
saved purpose takes precedence. Previously booked transactions are not rewritten.
Existing order-related entries should be reviewed for duplicates. Existing learned
rules remain stored but do not run while the source is Orders.

The five-minute window is a transaction-time comparison (±5 minutes), not an
additional wait. Both immediate and delayed decisions keep multiple matching orders
in review. A bank transaction already attached to an order cannot absorb another
provisional order. Updated order notifications preserve user type/category/note
overrides and ignored status when updating the same transaction identity.

Recovery also revisits already parsed open orders after draining the pending queue,
so interrupted decision timers resume even when no raw notifications need parsing.
Late replacement checks matching open orders as well as provisional rows. A competing
open order leaves the provisional row and bank payment separate for manual review;
an open order with a different amount, currency or direction does not block replacement.

Decision failures retain the open notification and report a capture-health error.
Resume processing retries these decisions even when the ordinary pending queue is
empty. Cancellation is propagated. Decision jobs are registered before starting,
so an immediately completed or failed job cannot leave a stale retry entry.
Source labels and help in Vietnamese and English describe automatic matching and
the 15-second decision rather than promising manual-only booking.

Generic parser v6 requires financial context for English `received`, matches `paid`
as a complete word and rejects unpaid/not-paid messages. Synthetic regression cases
are not asserted to be actual Grab or Xanh SM formats. Real samples are required before
adding service-specific payment recognition. App-history-only events remain unavailable.
