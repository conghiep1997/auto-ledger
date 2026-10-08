# AutoLedger — Android Implementation Plan

**Project root:** `C:\Projects\Apps\AutoLedger`  
**Package:** `com.hipeteam.autoledger`  
**Target:** Android native app for automatic personal income/expense tracking from notifications.  
**Initial sources:** TPBank, VIB, MoMo  
**Status:** Local-first MVP implemented; final device acceptance remains pending  
**Important constraint:** Real notification formats for TPBank, VIB, and MoMo will be provided later. Do **not** invent or hard-code guessed formats.

---

## 1. Product Goal

Build an Android app that automatically records personal income and expense transactions by listening to notifications from supported financial apps.

The MVP must:

- Work locally on the device.
- Require no backend.
- Require no bank login credentials.
- Avoid screen scraping.
- Avoid AccessibilityService.
- Avoid SMS permissions in the first version.
- Capture and retain raw notifications for later re-processing.
- Support TPBank, VIB, and MoMo first.
- Convert supported notifications into normalized transactions.
- Allow the user to correct transaction type/category.
- Provide a usable dashboard and transaction history.
- Preserve user privacy.

The app should be designed so more sources can be added later without changing the core transaction pipeline.

---

## 2. Technology Stack

Use:

- **Language:** Kotlin
- **UI:** Jetpack Compose
- **Build configuration:** Kotlin DSL
- **Architecture:** MVVM + Repository
- **Database:** Room
- **Settings:** DataStore
- **Async:** Kotlin Coroutines + Flow
- **Dependency Injection:** Use explicit/manual DI for MVP.
- **Testing:** JUnit + AndroidX testing + Room tests
- **Minimum SDK:** API 33 (preserve the existing project baseline)
- **IDE:** Android Studio
- **Build system:** Gradle

Preserve the existing Gradle wrapper and toolchain initially; verify compatibility during bootstrap before changing versions. Record the actual JDK, AGP, Kotlin, compileSdk and targetSdk in README. Do not upgrade dependencies merely to use the newest release.

Do not add unnecessary frameworks.

---

## 3. MVP Non-Goals

Do not implement these in the initial MVP unless explicitly requested later:

- Backend/server
- Cloud sync
- User accounts
- Bank API login
- Open Banking integration
- Web scraping
- AccessibilityService
- SMS reading
- OCR
- AI/LLM integration
- Investment tracking
- Shared/family accounts
- Multi-device sync

---

## 4. High-Level Architecture

```text
TPBank / VIB / MoMo notifications
                |
                v
NotificationListenerService
                |
                v
RawNotification storage
                |
                v
SourceDetector
                |
                v
ParserRegistry
   |            |            |
   v            v            v
TPBankParser  VIBParser   MoMoParser
                |
                v
TransactionNormalizer
                |
        +-------+--------+
        |                |
        v                |
 Deduplication           |
        |                |
        +-------> Category/Rules
                         |
                v
         Room Database
                |
                v
       Repository / Flow
                |
                v
        ViewModel layer
                |
                v
         Compose UI
```

Raw notification storage must remain separate from normalized transactions.

---

## 5. Core Design Principles

### 5.1 Local-first

All financial data must stay on the device by default.

The MVP must not send transaction or notification content to any remote server.

### 5.2 Never lose the raw input

Every notification that might belong to a supported source should be stored before parsing.

If a parser fails, the raw notification must remain available for future re-processing.

### 5.3 Parsers are isolated

Each source must have its own parser implementation.

Do not build one giant regex parser.

### 5.4 Unknown is valid

If the app cannot confidently parse a notification, it should produce an `UNKNOWN`/unparsed result instead of guessing.

### 5.5 Re-processable data

Parser implementations must have a version.

When a parser is improved, existing raw notifications should be re-processable.

### 5.6 No fabricated notification formats

Until real samples are provided:

- create parser interfaces,
- create source modules,
- create fixture placeholders,
- create debug capture,
- but do not pretend TPBank/VIB/MoMo parsing is production-ready.

---

## 6. Suggested Package Structure

```text
app/src/main/java/com/hipeteam/autoledger/
|
+-- AutoLedgerApplication.kt
|
+-- notification/
|   +-- TransactionNotificationListener.kt
|   +-- NotificationAccessManager.kt
|   +-- NotificationExtractor.kt
|
+-- source/
|   +-- TransactionSource.kt
|   +-- SourceDetector.kt
|
+-- parser/
|   +-- TransactionParser.kt
|   +-- ParserRegistry.kt
|   +-- ParseResult.kt
|   +-- tpbank/
|   |   +-- TpBankParser.kt
|   +-- vib/
|   |   +-- VibParser.kt
|   +-- momo/
|       +-- MomoParser.kt
|
+-- transaction/
|   +-- model/
|   |   +-- Transaction.kt
|   |   +-- TransactionType.kt
|   |   +-- TransactionStatus.kt
|   +-- normalize/
|   |   +-- TransactionNormalizer.kt
|   +-- dedupe/
|   |   +-- TransactionFingerprint.kt
|   |   +-- DuplicateDetector.kt
|   +-- transfer/
|       +-- InternalTransferMatcher.kt
|
+-- category/
|   +-- Category.kt
|   +-- CategoryDefaults.kt
|   +-- CategoryRule.kt
|   +-- CategoryRuleEngine.kt
|
+-- data/
|   +-- db/
|   |   +-- AutoLedgerDatabase.kt
|   |   +-- entity/
|   |   +-- dao/
|   |   +-- converter/
|   +-- repository/
|       +-- NotificationRepository.kt
|       +-- TransactionRepository.kt
|       +-- CategoryRepository.kt
|
+-- settings/
|   +-- AppSettings.kt
|   +-- SettingsRepository.kt
|
+-- ui/
|   +-- navigation/
|   +-- dashboard/
|   +-- transactions/
|   +-- transactiondetail/
|   +-- categories/
|   +-- rules/
|   +-- debug/
|   +-- settings/
|   +-- components/
|   +-- theme/
|
+-- util/
```

The exact package layout may be adjusted if Android conventions or build simplicity require it, but preserve separation of concerns.

---

## 7. Data Model

### 7.1 RawNotification

Recommended fields:

```kotlin
data class RawNotification(
    val id: Long,
    val notificationKey: String?,
    val packageName: String,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val receivedAt: Instant,
    val source: TransactionSource,
    val processed: Boolean,
    val parseStatus: ParseStatus,
    val parserVersion: Int?
)
```

Store enough metadata to debug parsing safely.

Do not store unrelated binary notification content.

### 7.2 Transaction

Recommended fields:

```kotlin
data class Transaction(
    val id: Long,
    val source: TransactionSource,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val description: String?,
    val balanceAfterMinor: Long?,
    val accountMasked: String?,
    val occurredAt: Instant,
    val categoryId: Long?,
    val rawNotificationId: Long?,
    val parserVersion: Int,
    val confidence: Float,
    val fingerprint: String,
    val userEdited: Boolean
)
```

MVP supports VND only: `amountMinor` is a positive whole-VND integer. Direction is stored separately; reject zero, negative parsed magnitudes and overflow.

Never store monetary values as `Double`.

### 7.3 TransactionType

```text
INCOME
EXPENSE
TRANSFER
REFUND
UNKNOWN
```

### 7.4 TransactionSource

```text
TPBANK
VIB
MOMO
UNKNOWN
```

### 7.5 Categories

Initial categories:

```text
Food & Drink
Transport
Shopping
Housing
Bills
Entertainment
Health
Education
Salary
Investment
Transfer
Refund
Other
```

The UI may display Vietnamese labels.

---

## 8. Notification Capture

Implement `NotificationListenerService`.

Responsibilities:

1. Receive posted notifications.
2. Extract relevant text fields.
3. Determine package name.
4. Store raw notification.
5. Detect source when possible.
6. Attempt parsing only after raw storage succeeds.
7. Never crash the listener because of malformed notification data.

The app must expose a clear Settings action that takes the user to Android Notification Access settings.

### Debug Mode

Create a notification debug screen showing:

- package name
- title
- text
- bigText
- subText
- received timestamp
- detected source
- parse status
- parser version
- sanitized copy action

This screen is essential for collecting real notification samples.

---

## 9. Source Detection

Source detection must be based primarily on package names discovered from real notifications.

Until real package IDs are confirmed:

- keep configuration easy to update,
- allow package identifiers to be added centrally,
- do not guess unknown package IDs and present them as authoritative.

Provide a safe fallback to `UNKNOWN`.

---

## 10. Parser Framework

Define:

```kotlin
interface TransactionParser {
    val source: TransactionSource
    val version: Int

    fun canParse(notification: RawNotification): Boolean

    fun parse(notification: RawNotification): ParseResult
}
```

`ParseResult` should represent at least:

```text
Success
Unsupported
Invalid
Ambiguous
```

Do not throw exceptions for normal parse failures.

### ParserRegistry

The registry should:

1. find parsers for the detected source,
2. execute them safely,
3. return a structured result,
4. record parser version,
5. keep unknown/failed input re-processable.

---

## 11. TPBank, VIB, MoMo Parser Strategy

Create parser classes immediately, but treat them as framework placeholders until sample formats are supplied.

Expected future extraction fields:

- transaction direction
- amount
- currency
- description
- masked account/wallet identifier when available
- resulting balance when available
- transaction timestamp when explicitly present

When notification samples are later supplied:

1. create anonymized parser fixtures,
2. write tests first or together with parsing logic,
3. support known variants,
4. keep parsing conservative,
5. document each supported pattern.

Never infer a transaction when the notification content is ambiguous.

---

## 12. Transaction Normalization

Normalize:

- whitespace
- thousands separators
- decimal separators when applicable
- VND symbols/text
- capitalization for matching
- timestamps
- descriptions

Normalization must not destroy the original raw notification.

---

## 13. Deduplication

Notifications can be posted or updated multiple times.

Create a deterministic fingerprint using stable normalized values such as:

```text
source
+ direction/type
+ normalized amount
+ normalized description
+ bounded/rounded timestamp
+ account identifier when available
```

Use SHA-256 or another deterministic safe hash.

Do not deduplicate purely on amount.

Keep dedupe logic testable independently.

---

## 14. Category Rule Engine

Support automatic rules such as:

```text
description contains "GRAB" -> Transport
description contains "HIGHLANDS" -> Food & Drink
```

A rule should support:

- field
- operator
- value
- category
- enabled flag
- priority

When the user manually changes a transaction category, the app may offer to create a reusable rule.

Do not create rules silently unless explicitly designed and communicated in the UI.

---

## 15. Internal Transfer Matching

Example:

```text
20:30 TPBank  -5,000,000
20:31 VIB     +5,000,000
```

Potential internal transfer signals:

- equal amount
- opposite direction
- different supported accounts/sources
- close timestamps
- optional matching descriptions

Matching must be conservative.

Do not automatically change ambiguous transactions without retaining traceability.

Store transfer relationships if implemented.

Internal transfers should be excluded from normal income/expense totals.

---

## 16. Refund Handling

A refund should not automatically be treated as normal salary/income.

Potential matching:

- opposite direction
- same or related merchant/description
- equal or lower amount
- prior expense within a bounded time window

Keep this feature conservative and testable.

---

## 17. UI Screens

### 17.1 Dashboard

Show:

- total income for selected period
- total expenses for selected period
- net cash flow
- spending by category
- recent transactions

Support at least monthly view for MVP.

### 17.2 Transactions

Show:

- chronological list
- amount
- source
- type
- category
- description

Filters:

- income
- expense
- transfer
- source
- category
- date range

Search by description.

### 17.3 Transaction Detail

Allow:

- viewing raw-linked information
- changing type
- changing category
- editing description if desired
- marking transaction as transfer/ignored where appropriate

Track user edits.

### 17.4 Categories

Allow:

- viewing defaults
- creating category
- renaming custom category
- enabling/disabling rules

### 17.5 Notification Debug

Required for MVP development.

### 17.6 Settings

Include:

- Notification Access status
- open Notification Access settings
- enabled sources
- debug mode
- export/backup
- privacy information
- app version

---

## 18. Database

Use Room.

Suggested tables:

```text
raw_notifications
transactions
categories
category_rules
transfer_links
app_metadata (only if needed)
```

Requirements:

- proper indexes
- foreign keys where appropriate
- migrations
- no destructive migration in production
- repository abstraction above DAOs

---

## 19. Export and Backup

For MVP:

- export transactions to CSV
- optionally export structured JSON backup
- use Android Storage Access Framework
- do not request broad storage permissions

If import/restore is implemented, validate data carefully.

---

## 20. Privacy and Security

This app handles financial data.

Requirements:

- no financial contents in production logs
- no analytics SDK in MVP
- no advertising SDK in MVP
- no remote data upload
- Room database must remain app-private
- sanitize copied debug samples where practical
- do not capture unrelated notifications beyond what is necessary
- no hard-coded credentials
- no hidden network calls

If a dependency introduces network behavior, document and justify it.

---

## 21. Logging

Debug builds may log technical state, but avoid full raw financial messages where possible.

Release build:

- no raw notification content logs
- no transaction descriptions in logs
- no account data in logs

---

## 22. Testing Strategy

### Unit tests

Required for:

- normalization
- amount parsing utilities
- source detection
- parser fixtures
- deduplication
- fingerprints
- category rules
- transfer matcher
- refund matcher if implemented

### Database tests

Test:

- inserts
- updates
- relationships
- migrations when added
- raw-to-transaction linkage

### UI / instrumentation tests

At minimum test critical flows where practical:

- notification access state
- transactions list
- edit transaction
- category assignment

### Parser fixtures

When real notification samples are provided:

```text
test/fixtures/tpbank/
test/fixtures/vib/
test/fixtures/momo/
```

Fixtures must be anonymized before committing.

---

## 23. Development Phases

Execution order: Phase 0–3, then Phase 7–10 and Phase 12–14. Implement Phase 11 after transaction editing and dashboard semantics are stable. Phase 4–6 are independent sample-dependent branches and must not block the generic pipeline or UI. Repeat relevant hardening checks after integrating real parsers.

### Phase 0 â€” Bootstrap

Deliverables:

- Gradle project builds
- package set to `com.hipeteam.autoledger`
- Compose app runs
- Room/DataStore dependencies
- initial architecture
- README

Acceptance:

```bash
gradlew assembleDebug
```

passes.

---

### Phase 1 â€” Notification Capture

Deliverables:

- NotificationListenerService
- manifest declaration
- Notification Access helper
- raw notification extraction
- Room persistence

Acceptance:

- app receives a test notification on a real device/emulator where supported
- raw record is stored
- listener survives malformed content

---

### Phase 2 â€” Notification Debug Inbox

Deliverables:

- debug inbox UI
- notification details
- detected source
- parse status
- sanitized copy

Acceptance:

- user can inspect captured notification data
- raw data persists across app restarts

This is the point where real TPBank/VIB/MoMo notification samples should be collected.

---

### Phase 3 â€” Parser Infrastructure

Deliverables:

- TransactionParser
- ParserRegistry
- ParseResult
- source modules
- parser version handling
- reprocess mechanism skeleton

Acceptance:

- fake/test parsers can create normalized transactions
- unsupported notifications remain stored without crash

---

### Phase 4 â€” TPBank Parser

Blocked until real TPBank notification samples are supplied.

Deliverables after samples:

- anonymized fixtures
- supported patterns
- unit tests
- parser documentation

Acceptance:

- all supplied fixtures parse correctly
- unknown variants fail safely

---

### Phase 5 â€” VIB Parser

Same acceptance criteria as TPBank.

---

### Phase 6 â€” MoMo Parser

Same acceptance criteria as TPBank.

---

### Phase 7 â€” Transaction Pipeline

Deliverables:

- normalization
- fingerprints
- dedupe
- persistence
- re-processing

Acceptance:

- duplicate notification does not create duplicate transaction
- failed parses can later be reprocessed

---

### Phase 8 â€” Transaction UI

Deliverables:

- transaction list
- detail
- edit
- filters
- search

Acceptance:

- UI is driven from Room/Flow
- edits survive restart

---

### Phase 9 â€” Categories and Rules

Deliverables:

- default categories
- custom category support
- rule engine
- rule UI

Acceptance:

- new transaction is categorized by matching enabled rule
- user can override category

---

### Phase 10 â€” Dashboard

Deliverables:

- monthly income
- monthly expenses
- net cash flow
- category breakdown
- recent transactions

Acceptance:

- totals derive only from stored normalized transactions
- transfers can be excluded

---

### Phase 11 â€” Transfer Matching

Deliverables:

- conservative matching engine
- transfer linkage
- UI indication

Acceptance:

- known internal transfer fixtures are matched
- ambiguous cases remain normal/unknown rather than incorrectly linked

---

### Phase 12 â€” Export / Backup

Deliverables:

- CSV export
- optional JSON backup
- SAF integration

Acceptance:

- generated export opens correctly
- no broad storage permission required

---

### Phase 13 â€” Hardening

Deliverables:

- release logging cleanup
- error handling
- empty states
- loading states
- privacy review
- lint cleanup
- dependency review

Acceptance:

```bash
gradlew test
gradlew lint
gradlew assembleDebug
```

pass.

If release signing is not configured, unsigned/release build limitations must be documented instead of faked.

---

### Phase 14 â€” Documentation and Cleanup

Deliverables:

- README
- architecture notes
- supported source status
- parser extension guide
- known limitations
- test instructions
- debug notification collection guide

Remove:

- dead files
- unused dependencies
- temporary generated files
- fake parser claims
- obsolete TODOs

---

## 24. Definition of Done for MVP

MVP is complete when:

1. Android app builds and launches.
2. User can grant Notification Access.
3. App captures raw notifications.
4. Raw notifications persist locally.
5. TPBank/VIB/MoMo source handling exists.
6. Parser infrastructure is versioned and re-processable.
7. Real provided samples for supported sources have passing fixture tests.
8. Parsed transactions persist in Room.
9. Duplicate notifications do not duplicate transactions.
10. User can view and edit transactions.
11. Categories and simple rules work.
12. Dashboard totals work.
13. Internal transfers can be excluded when matched.
14. Export works.
15. No backend is required.
16. No financial data is sent remotely.
17. Tests, lint, and debug build pass.
18. Documentation explains setup and limitations.

If notification sample formats have not yet been supplied, items 7 and full source-specific parsing are explicitly **not considered complete**.

---

## 25. Rules for Codex

Codex must follow these rules while implementing this plan:

1. Read this entire plan before modifying code.
2. Inspect the existing repository before creating files.
3. Prefer modifying existing architecture over duplicating it.
4. Do not create a backend.
5. Do not add SMS permissions.
6. Do not add AccessibilityService.
7. Do not invent TPBank/VIB/MoMo notification formats.
8. Do not fabricate package IDs as confirmed facts.
9. Preserve raw notifications before parsing.
10. Keep parser logic source-specific and testable.
11. Store money as integer values, not floating point.
12. Never silently discard parse failures.
13. Avoid unnecessary dependencies.
14. Do not put sensitive financial data into release logs.
15. Run relevant tests after each substantial implementation phase.
16. Run final build/tests/lint before reporting completion.
17. Fix errors discovered during verification where possible.
18. Do not stop after merely writing a plan or describing code.
19. Do not claim unsupported functionality as complete.
20. When blocked only by missing real notification samples, complete all non-blocked infrastructure and clearly document the remaining blocker.
21. Keep the repository clean; do not leave temporary reports or duplicate files unless useful.
22. Update README/status documentation to match what is actually implemented.

---

## 26. Current Known External Input Still Needed

The external input needed for production source parsers is **real notification samples and confirmed package identifiers** for:

- TPBank
- VIB
- MoMo

The user will provide these later.

Before those samples exist, Codex should still complete:

- project architecture
- notification listener
- raw notification database
- debug inbox
- parser interfaces
- parser registry
- source configuration
- transaction database
- normalization framework
- dedupe framework
- UI scaffolding
- categories
- rules
- dashboard infrastructure
- tests for generic components
- documentation

Do not block the entire project waiting for the notification samples.

---

## 27. Future Extensions

Not part of MVP, but architecture should allow future support for:

- MB Bank
- Vietcombank
- Techcombank
- ACB
- BIDV
- VietinBank
- ZaloPay
- ShopeePay

Also potentially:

- encrypted backup
- cloud sync
- multi-device
- budget alerts
- recurring expense detection
- subscription detection
- optional local intelligence/ML

Do not implement these until requested.



---

## 28. Binding MVP Decisions and Local-First Contract

This section resolves optional or ambiguous wording above and takes precedence over it.

### 28.1 Scope and delivery gates

- Preserve the existing application ID `com.hipeteam.autoledger`, namespace and minSdk 33. The workspace is `C:\Projects\Apps\AutoLedger`.
- MVP uses VND, Vietnamese UI, manual DI, and a reporting timezone defaulting to `Asia/Ho_Chi_Minh`. Store Instants in UTC and persist the reporting timezone setting.
- Mandatory: capture/debug inbox, generic pipeline, safe reprocess, transaction editing, categories/rules, monthly dashboard, manual transfer linking/unlinking, CSV export, data deletion and privacy controls.
- Automated transfer matching produces suggestions requiring confirmation; it does not silently change transaction types.
- Automated refund matching, JSON backup/restore, additional currencies, app lock and database encryption are deferred. Do not label CSV export as a restorable backup.
- Foundation-ready means generic components work with synthetic fixtures; source-ready means a confirmed package mapping and anonymized real positive/negative fixtures pass. Full MVP requires all three initial sources to be source-ready.

### 28.2 Local storage, backup and deletion

- No backend, runtime network dependency, telemetry or INTERNET permission in MVP. Audit the merged release manifest and dependencies for this requirement.
- Room and DataStore remain in app-private storage. This protects access through the Android sandbox; do not claim database encryption.
- Disable automatic cloud backup and explicitly exclude financial databases, raw notifications and sensitive settings from both legacy backup rules and Android 12+ cloud/device-transfer extraction rules. Audit the current template's `allowBackup=true` before storing real samples.
- CSV export occurs only after a user action using SAF. Android's document picker can expose cloud providers; explain that the chosen destination controls where the exported file is stored. Export never runs automatically.
- Settings provides delete-all-data with confirmation, individual raw deletion and a raw retention setting. Default: retain raw data until the user deletes it; optional retention periods: 30/90 days. No hidden retention cleanup.
- Deleting raw data retains normalized transactions and nulls/removes raw links. Deleting all data clears transactions, raw records, links, rules and source selections, then reseeds default categories.
- Financial details are excluded from release logs, crash messages and analytics. Production debug inbox is opt-in; copy/export requires preview and explicit action.
- Sanitize account identifiers, names, phone numbers, balances and references before sharing samples. Preserve format structure with synthetic replacements and validate the preview; never promise perfect automatic redaction.

### 28.3 Source discovery and capture boundary

- Before package IDs are confirmed, onboarding allows the user to explicitly select source applications from installed launchable apps or enter an exact package ID. Avoid broad package visibility permission.
- User selection permits capture only; it does not establish verified TPBank/VIB/MoMo identity. Keep unverified mappings visibly labeled and source `UNKNOWN` until confirmed.
- Persist only notifications from enabled, user-selected or confirmed packages. Never persist all notifications to discover sources.
- Capture selection, parser availability and notification access are separate states shown in Settings. Disabling a source stops future capture but preserves existing data.
- Extract title, text, bigText, subText and textLines where available, plus package, notification key/id/tag, postTime, receipt time, group key and summary flag. Do not retain icons, actions or binary extras.
- Retain revisions with changed text. Repeated identical delivery of the same notification revision reuses one raw record. Group summaries remain raw input but are unsupported by default unless a tested source parser explicitly handles them.

### 28.4 Reliable processing and lifecycle

- Wait for listener connection before reading active notifications; handle disconnection, request rebind when appropriate and expose access/connection status without claiming uninterrupted capture.
- On reconnect, active notifications may be ingested through the same idempotent capture path. Notifications already dismissed during downtime cannot be guaranteed recoverable; show this limitation in onboarding.
- Extract quickly in callbacks and perform persistence off the main thread using supervised coroutines. Catch malformed extras and report sanitized technical errors.
- Store raw input before parsing. Raw records are the durable work queue: resume PENDING/RETRYABLE_ERROR records on reconnect/startup with bounded retry and batched processing. Retry failures remain inspectable.
- Commit transaction upsert, provenance links and final parse state in one Room transaction. A crash after raw persistence leaves recoverable pending work.
- Storage-full/write failures must produce a visible capture error when UI is available; no guarantee of raw preservation is possible when persistence fails.

### 28.5 Schema and processing states

- Define `ParseStatus`: PENDING, PARSED, UNSUPPORTED, INVALID, AMBIGUOUS, RETRYABLE_ERROR. Remove the redundant `processed` boolean or derive it from status.
- Raw records include content hash, parser identity/version, attemptedAt, sanitized reason code, attempt count and notification revision metadata. Parser placeholders return UNSUPPORTED, not success.
- Transaction has ACTIVE/IGNORED status, positive amount, CREDIT/DEBIT direction, optional source reference, timestamp origin (SOURCE or RECEIVED_FALLBACK), createdAt/updatedAt and separate parsed values/user overrides for editable type, category and description.
- Confidence is informative; a low-confidence result must not become a booked transaction merely because a numeric threshold is passed. Ambiguous input stays raw.
- Use `transaction_raw_links` for multiple raw revisions/evidence linked to one transaction. The sample `rawNotificationId` field above is illustrative and does not replace this relation.
- `transfer_links` stores both transaction IDs, confirmation origin and creation time. A transaction belongs to at most one active transfer pair. Reject self-links, currency/amount mismatch and identical directions.
- Add indexes for raw processing status, receivedAt, transaction occurredAt, source/account and category. Declare foreign keys and delete behavior explicitly; no destructive production migrations.
- Export Room schema and test migrations when schema changes are introduced.

### 28.6 Dedupe and reprocessing

- Notification delivery identity and financial transaction identity are distinct. Content fingerprint is a lookup signal, not an unconditional unique constraint over all transactions.
- Prefer a confirmed source transaction reference scoped by source/account. Without a reference, use notification revision lineage for safe updates; two independent notifications with equal amount/description/time remain separate unless stronger tested evidence proves duplication.
- Preserve two genuine identical transactions, including those within the same rounded timestamp window. Deduplication never relies on mutable user-edited fields.
- Reprocess updates the existing parser-derived values and provenance without replacing user overrides. Incrementing parser version or rerunning the same batch never creates duplicates.
- Rules affect derived category only; manual overrides win. A previously parsed record that becomes ambiguous on reprocess retains its existing transaction and is flagged for review; do not silently delete financial history.
- Support reprocess by source/status/version, cancellation between batches and progress/error reporting. Do not run unbounded work in a listener callback.

### 28.7 Accounting, edits and monthly reporting

- Use the effective user-overridden type/category/description in UI and reporting. Record original parsed values for traceability.
- An internal transfer pair requires user confirmation; preserve original CREDIT/DEBIT direction. Unlinking restores prior types unless subsequently overridden.
- ACTIVE INCOME contributes to income; ACTIVE EXPENSE contributes to gross expenses; ACTIVE REFUND contributes to refunds received. Net expenses = gross expenses minus refunds; net cash flow = income minus gross expenses plus refunds.
- TRANSFER, UNKNOWN and IGNORED contribute zero to these dashboard totals. Refunds are counted in their receipt month; they do not rewrite a previous month's expenses. Show refund amount separately so negative net expenses are understandable.
- Expense category charts show gross expenses and refunds separately; an unassigned category has a visible uncategorized bucket.
- Monthly intervals are start-inclusive/end-exclusive in the configured reporting timezone. Source timestamps without explicit timezone use a documented source timezone; missing timestamps use receivedAt and expose the fallback.
- Use checked integer arithmetic for amounts and sums; display a controlled error on overflow.
- Editing type validates direction: INCOME/REFUND require CREDIT; EXPENSE requires DEBIT. Transfer classification preserves direction. Ignored is a reversible status, not a transaction type.

### 28.8 Rules, categories and export

- MVP rule operators: description CONTAINS/EQUALS, optionally scoped to source. Match case-insensitively after whitespace normalization; no user regex in MVP.
- Highest numeric priority wins; equal priorities use the smallest rule ID. Disabled rules never apply. Manual category overrides always win.
- Rule changes apply to future transactions. Applying rules to history requires an explicit action and preserves manual overrides.
- Seed stable category IDs once. Hiding a category preserves historical assignments and rules; related rules pause until the category is enabled again. New assignments require enabled categories. Default categories can be hidden, not deleted.
- CSV exports the explicitly selected date range/all-data scope, with UTF-8 BOM and columns: id, source, type, status, direction, amount_vnd, currency, occurred_at_utc, reporting_timezone, category, description.
- Escape quotes, delimiters and newlines; neutralize spreadsheet formula prefixes in text cells. Do not include raw notification bodies or full account identifiers by default.

### 28.9 Required acceptance cases

In addition to earlier tests, verify:

1. Unselected app notifications are never persisted; selected unverified sources can be collected without invented package mappings.
2. Exact duplicate callback and changed notification revision behave differently; independent identical real transactions both survive.
3. A crash between raw capture and transaction commit is recoverable, and replay produces one transaction.
4. Reprocess preserves manual edits, ignored status and confirmed transfer relationships.
5. Positive fixtures parse correctly; OTP, marketing, group summaries and ambiguous financial text do not create transactions.
6. Dashboard covers refunds in later months, unknown/ignored entries, confirmed/unconfirmed transfers and timezone month boundaries.
7. Permission revocation/disconnection, malformed extras and database write errors produce controlled states.
8. Export handles Vietnamese text, multiline descriptions, quotes and formula-like text; cancellation does not change stored data.
9. Raw deletion, retention cleanup and delete-all have the specified foreign-key behavior.
10. Release manifest/backup configuration excludes automatic financial-data backup and unexpected network access.

### 28.10 Real notification sample collection

- Samples are required before claiming production TPBank/VIB/MoMo parsing; they do not block foundation development.
- For each source, collect confirmed package ID and app version, title/text/bigText/subText/textLines, received time/timezone and notification postTime if available.
- Include distinct credit/debit variants, refunds/transfers when available, different number/date formats, notification updates and non-transaction messages. One example per app is insufficient evidence of broad support.
- Replace real names, account numbers, phone numbers and reference IDs with consistent synthetic values; preserve separators, labels and line breaks. Change amounts and dates consistently if needed.
- Do not share credentials, OTPs or live authentication links. Negative OTP fixtures should use fully synthetic content.
- Record supported variants and unsupported cases in parser documentation. Obtain further samples when unknown variants appear; never extrapolate them as confirmed formats.


## 29. Observed Parser Inputs and Current Ingestion Scope

- TPBank: user supplied two complete transaction bodies, with PS signed amount, two balances, account mask, date/time, description and SO GD. Implement the supplied layout conservatively with anonymized fixtures; other layouts remain unsupported.
- VIB: user supplied a credit-card charge layout. Treat four masked characters followed by four digits as last4; fixture uses synthetic digits in place of `xxxx`. Reject statement/debt informational messages, including `phát sinh dư nợ kỳ sao kê tháng`.
- MoMo: user supplied action phrases only (`Chuyển đến`, `Thanh toán cho`, `Nhận từ`). These establish DEBIT/DEBIT/CREDIT respectively, but do not establish an amount/date/reference layout. Store selected-source raw bodies and return AMBIGUOUS until a complete real notification is supplied. Never infer the transaction amount from an arbitrary currency token.
- TPBank/VIB package identifiers remain user-configured. MoMo collection is restricted to com.mservice.momotransfer, verified against the official Google Play listing; full notification layouts remain unverified.
- Implement ingestion in the existing package structure with Room, DataStore, Repository/Flow and Compose/ViewModel. This task does not mark all dashboard/category/export phases as implemented.
- Notification updates without a source reference use package/key/postTime plus explicitly parsed transaction time, account and direction for lineage. Separate keys preserve independent identical transactions. Updated messages with a new explicit transaction timestamp remain separate events.
- Cross-source equal amount/time is only a transfer suggestion. A user must confirm ownership of both accounts. Same-direction notifications with a shared reference are duplicate-evidence suggestions requiring explicit confirmation. Opposite transfer legs are never physically merged or deleted.
- Authentication/OTP messages are excluded before raw persistence. Confirmed transfer membership is projected to TRANSFER for all repository consumers and therefore excluded from accounting totals.
- Deleting raw evidence restores the common transaction model's rawText from remaining linked evidence, or clears it after the last linked raw record is deleted, while preserving normalized financial fields.

- With no source reference, a reused key at a new posting time is not enough evidence to merge. Retain it as a separate event; future complete samples may establish stronger identity. This deliberately avoids losing genuine repeated card charges.

### 29.1 Local verification and implementation review (2026-10-02)

- Local Android API 33 simulation uses Robolectric. Shared Room contracts also compile for device instrumentation; full emulator/device notification delivery remains unverified.
- Recent-list queries return at most 200 lightweight summaries without raw bodies. Accounting totals aggregate all active records independently of that limit. Transfer matching runs off the UI thread and returns at most 50 suggestions.
- Raw capture commits before acquiring the processing mutex. Reprocessing snapshots its upper record ID, processes batches of 50, releases the mutex between records and supports cancellation without rolling back earlier commits.
- Authentication filtering checks every extracted text field before persistence. Cancellation propagates through parser, startup and listener work.
- Verification: 36 local tests passed; debug and instrumentation APKs built; lint has zero errors and 14 dependency version notices. Full details and outstanding limitations are in docs/CODE_REVIEW.md.

### 29.2 MoMo development collection

- Persist redacted field-preserving NotificationSample data in the existing raw inbox before parsing; expose the latest 100 official-package samples through a dedicated debug panel.
- Reject other packages at source selection, repository intake and parser boundaries. MoMo collection requires user activation and notification permission.
- Keep unverified layouts unsupported/ambiguous with zero transaction imports. Activate received/sent/payment/QR/bank-transfer/refund/status variants only after full real samples and corresponding fixtures/tests are collected.
- Share checked whole-VND normalization; keep sign separate from magnitude and accounting type separate from CREDIT/DEBIT direction. No arbitrary currency-token extraction.
- Collection procedure and redaction limits: docs/MOMO_SAMPLE_COLLECTION.md.

### 29.3 Verified MoMo Túi Thần Tài fixture

- User supplied a real title/body for incoming bank transfers into Túi Thần Tài. Parser v3 supports that complete layout with variable positive whole-VND dot-grouped amounts.
- Extend AccountType with MOMO_GOD_OF_WEALTH. Preserve CREDIT direction with INCOME accounting type and TRANSFER category; do not infer ownership or suppress totals merely from the category.
- Preserve supplied title/text in the existing inbox and combined rawText. No private identifiers occur in this sample. No source time/reference/counterparty is invented; receivedAt fallback is explicitly marked.
- Positive variants: 10.000, 100.000, 1.000.000 and additional amounts; negative cases cover malformed/overflow/missing amount, wrong title/package, promotional content and conflicting body variants. Room contract verifies complete persisted fields, dedupe and replay.

## 30. Local-first MVP UI and management implementation

- Four Compose destinations: monthly overview, paginated/filterable transaction history, categories/rules, settings/source/debug management. Light/dark emerald theme, reusable responsive dialogs and labeled navigation.
- Transaction detail exposes original evidence and timestamp origin. Validated type/category/description/status overrides survive parser replay; reset restores derived values. Confirmed relation members must be unlinked before edits.
- Categories and rules live in Room. Defaults have stable IDs; custom names can be edited. Hiding categories preserves references/rules after confirmation and pauses their rules for new transactions. CONTAINS/EQUALS rules use normalized Unicode case folding, priority descending and ID ascending; applying to history is explicit and preserves manual overrides and archived assignments.
- Schema 2 includes categories/rules plus original parsedCategory. Explicit migration 1→2 preserves existing transactions, raw/provenance, overrides and statuses. No destructive fallback migration.
- Monthly reporting uses start-inclusive/end-exclusive UTC boundaries derived from persisted reporting timezone. One SQL category/type aggregate supplies dashboard totals and breakdown. Checked arithmetic and controlled error UI; excluded transfer/unknown amounts are not summed.
- History uses bounded 50-row pages; filtered by source/type/category/status/date and description search. Recent read models exclude raw bodies. CSV uses batches of 500, UTF-8 BOM, escaped text/formula protection and effective user values. Export scope is selected month or all records, excluding raw/account identifiers; not a restorable backup.
- Manual own-account transfer linking retains both opposite legs and requires ownership confirmation. Relation membership is projected consistently in reporting/history/export.
- Raw retention is explicit: retain indefinitely by default; 30/90-day cleanup requires confirmation. Delete-all disables sources, invalidates pending capture epochs, clears Room history/rules/raw/relations and reseeds defaults. Stale callbacks cannot repopulate erased history.
- Reprocessing supports source/status/older-parser-version filtering, progress, bounded snapshot and cancellation. Lifecycle subscriptions stop inactive-screen queries. DB and export work are off the UI thread.
- Testing includes shared Room contracts, schema migration, pure logic, real notification fixtures and Compose UI flows with rendered simulation screenshots. Actual OS notification permission/delivery, device performance and signed release acceptance remain outstanding.
