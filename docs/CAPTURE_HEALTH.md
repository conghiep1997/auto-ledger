# Capture health checks

Open Settings > capture health to inspect notification access, live listener connection,
last connection/interruption timestamps, selected source mappings and the review queue.
The source check lists launcher apps in the current Android profile. An app missing
from that list is reported as not visible, not definitively uninstalled. Duplicate
built-in mappings and rejected mappings are reported separately. Recheck after
installing an app or returning from system settings.

Reconnection requests are available with notification access while disconnected.
They request an Android rebind; they do not assert that the listener connected.
Only lifecycle timestamps are persisted locally, without financial content. Android
force-stop/process death may happen without a callback, so interruption timestamps
are the last observed callback, not a complete outage history.

Saved unsupported notifications can be reprocessed explicitly. The existing review
inbox retains parser reasons, manual confirmation and template learning. Reprocessing
does not invent missing transaction details or guarantee that an unsupported format
will become recognized. No parser format was added without real samples.

Silent system notifications can be received without a popup banner. Transactions
present only in another app's history remain outside the notification capture API.
These changes do not alter Play Protect classification or add sensitive permissions.

Capture recovery now drains the encrypted intake journal before resuming Room work,
both at app startup and through the recovery button. The button is available for an
intake-only backlog even when the notification listener is disconnected. A corrupt
intake file is retained and reported while healthy files continue into review.

Listener startup distinguishes unloaded source settings from an explicitly empty
selection. Up to 128 policy-eligible early callbacks are kept in memory until one
atomic source snapshot arrives; only enabled sources are then persisted. This buffer
does not survive process death. Pending duplicate deliveries reuse their encrypted
file even after restart. On intake overflow, the listener retries still-active Android
notifications after replay frees space, with a bounded cache preventing accepted
notifications from repeatedly filling the journal. Overflowed notifications already
removed from Android cannot be recovered by this scan.

Recovery freezes the batch of intake file identities before reading source settings,
then resolves each file against fresh settings. A disabled result is checked again
before deleting the file. Active-notification rescans retain their retry request when
Android returns no snapshot or throws; requests arriving during a scan remain pending.
# Review privacy and damaged intake

History and notification review lists follow the saved amount visibility setting.
When hidden, transaction descriptions and notification titles/previews are also
hidden because free text can contain amounts and balances. Opening a detail is
an explicit reveal. Both lists provide a visibility action.

The uncategorized quick filter changes only category and resets pagination;
account, date, source, status, type and search remain selected. Review shows
capture permission/connection problems and intake waiting before its empty state.

Recovery moves malformed or authenticated-decryption-failed files into the
separate `noBackupFilesDir/capture-quarantine` directory, preserving ciphertext
and filename. Database, filesystem and key-access failures remain retryable in
intake. Capture health reports the quarantine count. Quarantine holds at most
128 files; if full or the move fails, the original remains in intake and recovery
reports failure while continuing healthy files. Clear/reset clears both stores.

