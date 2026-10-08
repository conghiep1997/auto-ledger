# MoMo notification collection

## Verified source

Only `com.mservice.momotransfer` is accepted for source MOMO, matching the [official Google Play listing](https://play.google.com/store/apps/details?id=com.mservice.momotransfer). The source detector, settings validation, repository intake and parser reject other packages for MOMO. Package matching is not independent signing-certificate verification.

## Collect on Android

1. Install the debug APK and grant legitimate Android notification access.
2. On the MoMo source row, select **Lưu nguồn**. Its package is fixed; **Dừng thu MoMo** disables capture.
3. Enable **Debug: mẫu notification MoMo** to see the latest 100 MoMo records ordered by notification posting time. The query filters source and exact package before limiting; other apps cannot displace these samples.
4. Perform normal MoMo transactions manually. There is no UI scraping, automated login or credential collection.
5. Long-press/select the displayed fields to copy a sample. Review and replace any remaining names/identifiers before sharing. Delete a sample with **Xóa mẫu**.

Collection preserves `packageName`, `title`, `text`, `bigText`, `subText`, `postedAt` as a `NotificationSample` projection of the existing Room raw inbox. Text lines and notification delivery metadata remain in the inbox. No separate database/schema is introduced. Raw persistence precedes parsing. Notification posting time is not asserted to be transaction time.

Authentication content is rejected before persistence. Sample text is redacted before storage for phone/email/link patterns, labeled identifiers and counterparties in the three observed action prefixes. This is best-effort redaction: arbitrary free-form names and unrecognized identifiers require manual review. The original body is not separately stored for MoMo. Delivery dedupe uses a digest of original notification metadata/content, so distinct original messages are not collapsed merely because redaction makes their samples equal.

## Parser boundary

The independent MoMo parser is version 3. It supports the real title/body layout for incoming bank transfers into Túi Thần Tài, collected from the user. The observed phrases establish received/sent/payment direction, but other complete verified layouts are still unavailable. These return AMBIGUOUS; other layouts return UNSUPPORTED. Neither result creates a transaction. Currency-looking values in advertisements, reminders, balances, fees or status updates are never selected as transaction amounts by a generic search.

`MoMoAmount.parse` is available for future verified amount fields: it accepts whole VND values such as `50.000đ`, `50,000đ`, `50.000 VND` and explicit +/- signs; it rejects malformed grouping, zero, fractions, missing currency and overflow. The helper does not activate importing and does not select a field from notification text.

Collect full positive/negative notifications for received money, sent money, successful payment, QR payment, bank transfer, refunds and pending/success/failed/reversed status updates. Include repeated callbacks and updated notifications where possible. Label whether an amount is principal, fee, balance or refund. Then introduce each verified layout with sanitized real fixtures and tests. A status update must not create another financial event solely because it mentions an earlier amount.

The existing common model keeps CREDIT/DEBIT direction separate from INCOME/EXPENSE/TRANSFER/REFUND accounting type. Preserve that project architecture when activating verified MoMo layouts; a transfer to a bank is not automatically an own-account transfer. Ownership still requires confirmation.

Real Túi Thần Tài title/body fixtures and amount-variant/negative tests are now included. QR/refund/status layouts remain unverified. Existing parser and Android/Room regression suites are used for this collection change.

## Verified Túi Thần Tài incoming format

Title: `Nhận tiền chuyển khoản vào Túi Thần Tài`

Text: `Bạn đã nhận 10.000đ vào Túi Thần Tài bằng phương thức chuyển khoản từ ngân hàng.`

Matches the observed title and whole body, independent of amount. Parses checked positive dot-grouped whole VND amounts. Stores accountType `MOMO_GOD_OF_WEALTH`, direction `CREDIT`, derived accounting type `INCOME`, category `TRANSFER`; a category is not confirmation that both accounts belong to the user. No counterparty/account/reference is invented. The sample has no transaction timestamp, so receivedAt is used with explicit `RECEIVED_FALLBACK` origin. The supplied title/text contain no private identifiers and survive sanitation unchanged. Conflicting text/bigText amounts, malformed amounts, promotional suffixes and missing/mismatched titles do not import.
