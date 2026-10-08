# Code review — 2026-10-03

Latest broader review and fixes: [FULL_SOURCE_REVIEW.md](FULL_SOURCE_REVIEW.md). Current verification: **103 local / 44 native API 33 tests passed**. The counts below describe earlier milestones.

Reviewed notification intake/replay/manual booking, draft suggestions, review UI, Room queries, reporting/export and localization. The original findings and their implementation follow-up are recorded below.

## Implementation follow-up

Option-first UI follow-up: amount suggestions are selectable choices, not an apply-to-fields action. Selecting a purpose sets type/category/generated description while keeping entered money and edited notes. Description input is hidden until Other is selected; switching back hides the field and shows retained notes. Type uses a compact dropdown with separate income/refund options; enabled custom categories are available under more choices. Numeric input remains necessary if no trustworthy amount exists. Original evidence has a short preview; full evidence, category and time editing remain available. Selected purpose, Other mode and amount-editor state are included in the saved draft. Main path is amount → purpose → explicit confirmation without a text field or keyboard.

Option-first final verification: **99 local/42 device tests pass**, lint 0 errors/14 dependency warnings and offline builds pass. Native evidence and the screenshot are listed in DEVICE_ACCEPTANCE.md. The previously larger free-input form remains only in historical screenshots.

The four findings below are now addressed: schema 4 adds a unique hashed manual-event identity independent of raw evidence, a non-destructive 3→4 migration backfills available associations, full numeric spans reject unsupported separators, failure/pending/cancellation cues and contradictory signs suppress drafts, and switching presets updates only generated notes. Shared Room regressions cover deletion/retention followed by a parser-supported revision, confirmation rejection, preserved manual amount and delete-all reset.

Final verification: **97 local tests and 41 direct API 33 instrumentation tests pass**. Offline `test lint assembleDebug assembleDebugAndroidTest assembleRelease` succeeds; lint has **0 errors/14 dependency warnings**. Migration 1→4, 2→4 and 3→4 contracts pass. Native UI verifies Coffee→Taxi→Coffee and activity recreation. Local restoration explicitly constructs a new ViewModel with saved state and a fresh dialog, preserving amount/edited notes without booking. Updated debug APK is installed on Pixel 7 API 33; device fixtures were removed. Evidence: `app/build/reports/device-acceptance/review-fixes-instrumentation.txt` and `manual-entry-options.png`.

SavedStateHandle now restores the selected review ID and a bounded Bundle draft, including user notes, generated-note provenance, direction/category/amount and custom time. Restored evidence is reloaded and its review state checked; closed/completed or unavailable reviews clear saved state. CSV materializes a consistent, batched snapshot in private cache inside a Room transaction, releases the database before writing to the external provider, and removes the temporary file on completion/failure/cancellation. Interrupted snapshots are removed at process startup. Shared regression testing changes a database row during provider writes and verifies snapshot values remain unchanged while database writes proceed.

Migration cannot reconstruct an event tuple whose original raw evidence was already deleted before schema 4. Existing historical duplicates are preserved, not guessed or merged. A key with a different postTime remains a separate event. Unknown status wording can still need manual judgment. Draft restoration uses Android saved state and does not promise persistence after force-stop. Enum/error-code refactoring remains an optional future maintenance improvement.

The remaining sections record the original review and reproduction evidence before these fixes.

## Findings, ordered by impact

### P1 — Evidence deletion removes the manual-event association

`data/db/AutoLedgerDatabase.kt:17` resolves `manualLineage` by joining transactions through raw evidence. `data/repository/NotificationRepository.kt:255` deletes that evidence; cascading links disappear. The manual transaction remains, but its association with package/key/postTime is lost. Exact recapture still works via `manual:<deliveryIdentity>`; changed-content recapture has a different delivery identity.

Reproduced against an in-memory Room database: ingest an unsupported notification, confirm a 50,000 VND expense, delete its raw evidence, then ingest updated text with the same package/key/postTime. Review shows no related transaction and allows a second manual confirmation, leaving two 50,000 VND expenses. With a subsequently supported parser, the same missing association can allow automatic booking as well; that latter variant was inferred from the code, not executed in this probe.

Proposed fix: retain a separate event association with the transaction, independent of raw text/links (for example a stable hash of the event tuple). Check it in parsing, review and manual confirmation. Retention/raw deletion should remove evidence while preserving this association; delete-all should remove both. Add regression contracts for changed revisions after raw deletion and retention, including parser upgrades and concurrent confirmations. Account for sources that change postTime rather than assuming notification keys alone identify an event.

### P1 — Amount matching can read only the suffix of a number

`data/repository/ReviewSuggestions.kt:11` finds currency tokens without validating the complete numeric span. Both `Thanh toán 1 250 VND tại cafe` and the equivalent nonbreaking-space format produce `ReviewHint(amount=250, type=EXPENSE, category=FOOD)`. The intended amount is 1,250; unsupported grouping should not turn into a valid smaller number.

Proposed fix: tokenize the entire number before the currency, then either validate a specifically supported grouping or reject the entire amount. Cover regular/nonbreaking/narrow spaces, apostrophes, malformed grouping and surrounding account identifiers. Keep the confirmation requirement, but prevent incorrect draft values.

### P2 — Failed transactions and contradictory signs still get useful-looking drafts

`data/repository/ReviewSuggestions.kt:20` excludes some promotional/refund cues, but has no failure/cancellation/pending/negation handling. `Thanh toán 50.000 VND tại cafe thất bại` produces an expense/Food draft; `Payment of 50,000 VND for taxi failed` produces an expense/Transport draft. At line 25, signs are stripped independently of direction: `Received -50,000 VND` produces a positive income draft despite contradictory evidence.

Proposed fix: suppress transaction drafts when recognized status/negation cues make payment completion uncertain. Preserve sign evidence and reject sign/direction conflicts. Unknown statuses should remain manual review rather than receive a completed-payment suggestion. Add Vietnamese/English negative fixtures and signed-direction cases. These drafts require apply and confirm; they are not currently auto-booked.

### P2 — Switching purpose presets retains the previous generated purpose

`ui/ledger/NotificationReviewScreen.kt:194` only writes a description when it is blank. Starting blank, selecting Coffee then Taxi leaves category Transport but description Coffee. The same occurs if a first preset is selected accidentally and then corrected. This finding follows the click-handler logic; a dedicated UI reproduction was not run in this review.

Proposed fix: track whether the description was generated by a preset or edited by the user. Replace generated text when the preset changes, while preserving genuinely user-entered notes. Show the active preset and test both transitions.

## Further improvements

- Draft recovery: `IngestionViewModel` keeps the selected review in memory. `rememberSaveable` fields depend on that dialog being composed again; process death does not restore the selected raw ID. Restore the ID through `SavedStateHandle`, reload its evidence/state and recover a keyed draft. Test process recreation separately from rotation.
- CSV consistency: export bounds the maximum transaction ID, but reads separate batches without a single data snapshot. Notification replay or concurrent edits can change existing rows between batches. Document this limitation or export from a stable snapshot without holding a database transaction open over slow external-provider writes.
- Domain modeling: replace string-valued type/direction/review status with enums or sealed types at repository boundaries; keep explicit database conversion. Replace translated exception-string matching with typed error codes resolved by the UI. These changes improve maintainability and localization reliability rather than fixing a demonstrated booking defect.

## Verification and limits

Temporary probes executed the actual Kotlin suggestion helper and Room repository under Robolectric API 33. Both probe tests passed because they asserted the current defective behavior, not because fixes were applied. Five suggestion cases and one deletion/revision sequence were reproduced. Evidence is saved in `app/build/reports/review-audit-probes.xml`. The temporary probe source was removed after recording evidence.

After probe removal, the existing local suite passes **92 tests, 0 failures, 0 errors**. The prior native acceptance result remains 39 passing tests; this review did not rerun device tests or real bank notification delivery. Passing existing tests does not cover the new edge cases above. No production behavior or device data was changed by this review.
