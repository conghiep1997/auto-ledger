# MyVIB recognition — 1.0.6

## Recovery and order intake update — 2026-10-11

Default source suggestions and bulk selection now include banks/wallets only.
Grab, Be, Shopee/ShopeeFood and XanhSM are available only through explicit search
or the all-apps list. Existing selections and transactions are preserved.

Recovery now retries previously unsupported VIB/extended-source notifications
from older parsers when they match the complete dated debit sentence below.
Linked transactions, manual revisions, dismissed evidence, card credits and
unclear/invalid dates are preserved. Repeated recovery does not duplicate entries.
This resolves retained old failures without requiring manual reprocessing;
recognition of new MyVIB notifications still uses the existing strict parser.

Order sources such as Grab now require a valid explicit VND amount before
encrypted intake. Status-only notifications, authentication messages, balance-only
messages and promotions are skipped. Prices, fees and refunds retain the full
notification for review/matching; a price alone never proves payment. Previously
captured order noise without any linked/manual transaction moves to dismissed
history during recovery, retaining its evidence. Existing bank matching and
provisional-booking rules remain in effect for eligible payment notifications.

The supplied notification uses a space between the four masking bullets and
the card suffix. VIB parser v1 required these to be adjacent and therefore
returned UNKNOWN_VIB_FORMAT. VIB parser v2 accepts optional whitespace there
and after the amount sign, and accepts đ, ₫ or VND as the currency marker.

Generic parser v4 also recognizes this complete dated credit-card booking
sentence for an already configured extended source. It preserves the selected
source identity/package and uses the source timestamp and credit-card account
type. It does not change source configuration or remove learned rules.
Credit-card credits through this generic path still require review because a
positive entry can represent a card payment rather than income.

The supplied negative booking amounts are 35,500, 124,170, 44,843 and 366,000
VND. The exact structured sentence selects the booking amount rather than an
available-limit amount appended afterwards. A bare '+10,000 điểm' does not
match this sentence or the generic currency pattern, so it is not recognized
as monetary income by these automatic rules.

Existing unsupported notifications require explicit reprocessing in Money
sources > Advanced after updating. New OS notifications use the updated
parsers. The screenshot was from MyVIB's internal inbox; only notifications
actually delivered by Android can enter AutoLedger's notification listener.

No tests were added or run for this revision. Build/lint results are recorded
separately; matching the screenshot's text is a code review observation, not
a live-device recognition result.

Debug and signed release builds passed; lint reported zero errors and two
warnings. Log: `app/build/reports/verification/20261008-200719-465361-local.log`.
The wrapper's 201-test XML count is cached from an earlier revision, not a test
run for this change. Release APK: `app/build/outputs/apk/release/app-release.apk`.
