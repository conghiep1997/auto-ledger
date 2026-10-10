# Account grouping — 1.0.9

Money sources > Advanced contains Separate cards, off by default. Account
lists and the history account selector group known bank/wallet sources by app.
Generic sources group by their package scope, combining older package-only
records and newer card suffix records. Built-in sources group by their source
identity because their configured package belongs to one explicit source.
Named manual accounts retain their individual identity.

Turning Separate cards on exposes the existing individual account identifiers.
Observed suffixes remain stored; no parser configuration or transaction rewrite
is required to change this view. Changing the setting clears the active account
filter so a hidden card selection does not remain active after switching views.
Saved individual source-account filters from earlier versions are normalized
to the corresponding app group at startup when Separate cards is off.
Transaction rows show the app name by default and the generic card suffix when
Separate cards is enabled. Dashboard totals and transaction identities remain
based on the existing transaction data.

Grouped history matches exact package scope, including card suffixes, without
prefix/LIKE matching against unrelated apps. Grouping occurs in SQL before the
200-account display limit. The preference persists locally in source settings.
It follows existing local view preferences and is not added to the encrypted
backup schema in this revision.

Focused verification: 41 tests passed with zero failures/errors, including
repository grouping/history isolation, persisted default preference and the
existing local Compose UI suite. Log:
`app/build/reports/verification/20261008-203520-246609-local.log`.
The first attempt exposed a test fixture type mismatch (export summary versus
entity); the fixture was corrected before the passing run. No live-device
inspection has been performed for this revision.

Final full local suite: 210 tests executed, zero failures/errors/skips. Debug
and signed release builds passed; lint zero errors/two warnings. Log:
`app/build/reports/verification/20261008-203649-569832-local.log`.
Release: `app/build/outputs/apk/release/app-release.apk`, version 1.0.9/code 10.

## 1.0.10 correction: durable app identity

Transactions now store sourcePackage separately from parser source and account
identifier. Both parser-created and manually confirmed notifications preserve
the originating package. Default grouping uses APP|package, so older generic
and newer built-in parser records for the same package appear together. Exact
card filters remain available in separate-card mode.

Database schema 6 migrates schema 5 by recovering package identity from linked
raw notifications only when they agree on one package. Generic package-scoped
account identifiers provide a fallback when raw evidence is gone. Identity
persists after raw retention cleanup. Records without sufficient historical
evidence retain their legacy source grouping; their app cannot be reconstructed
reliably. Standalone manual accounts keep their original grouping.

Encrypted backups use archive version 3/schema 6 and retain compatibility with
archive versions 1 and 2. Restoring an older archive applies the same identity
recovery. This changes the earlier 1.0.9 grouping by parser source described
above. Existing diagnostic/test results above remain historical.

Focused verification: 51 tests passed, covering confirmation, grouping across
parser routes, raw cleanup, migrations from schemas 1 through 5, backup restore
from schema 5, current backup round-trip and local UI flows. Log:
`app/build/reports/verification/20261008-211536-171164-local.log`.
