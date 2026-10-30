package com.hipeteam.autoledger.parser

import com.hipeteam.autoledger.notification.CapturePolicy
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.LearnedNotificationRule
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.normalize.ParsingValues
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import java.text.Normalizer
import java.util.Locale

/** Conservative offline recognition for explicitly selected apps, independent of bank branding. */
object GenericNotificationParser {
    const val VERSION = 6
    private val combiningMarks = Regex("\\p{M}+")
    private val whitespace = Regex("\\s+")
    private val numbers = Regex("[0-9][0-9.,]*")
    private val foreignCurrency = Regex("\\b(?:usd|eur|gbp|jpy|cny|aud|sgd|thb)\\b|[$\u20ac\u00a3]")
    private val summary = Regex("summary|tong (?:thu|chi|giao dich)|daily total|monthly total")
    private val cardPurchase = Regex("purchase|chi tieu|giao dich the|\\bat\\b|\\btai\\b|merchant|\\bpos\\b")
    fun normalize(text: String): String = Normalizer.normalize(ParsingValues.normalize(text),Normalizer.Form.NFD)
        .replace(combiningMarks,"").replace('đ','d').replace('Đ','D').lowercase(Locale.ROOT)
        .replace('−','-').replace(whitespace," ").trim()
    private val money = Regex("(?<![a-z0-9.,])([+-]?)\\s*([0-9][0-9.,]*)\\s*(?:vnd|₫|dong|d)(?![a-z])")
    private val balance = Regex("(?:so du|balance|han muc|limit|du no|outstanding|sd)\\s*(?:con lai|kha dung|available)?\\s*[:=]?\\s*$")
    private val blocked = Regex("\\b(?:otp|pending|failed|declined|unsuccessful|unpaid|not paid|not yet paid|payment due|promotion|cashback offer)\\b|(?:uu dai|khuyen mai|chuong trinh) cashback|that bai|tu choi|khong thanh cong|dang xu ly|cho xu ly|du kien|sap toi|khuyen mai|uu dai|sao ke|statement|minimum payment|thanh toan toi thieu|den han|due date|du no|repayment|tra no|thanh toan (?:du no|the tin dung)|da thanh toan the")
    private val cancelled = Regex("\\b(?:cancelled|canceled|cancel|cancellation|rejected|aborted|void|voided|not completed|not processed|not successful)\\b|\\b(?:da |bi |yeu cau )?huy(?: bo)?\\b|chua (?:thuc hien|hoan tat|thanh cong)|khong (?:thuc hien|hoan tat)")
    private val refund = Regex("hoan tien|hoan tra|refund(?:ed)?|reversal|tra tien hang|hoan phi|hoan lai|tien thuong|huy don va hoan|giao dich dao|cashback")
    fun isRefundText(text: String): Boolean {
        val norm = normalize(text)
        return refund.containsMatchIn(norm)
    }

    fun extractMerchantOrDescription(rawText: String): String {
        val clean = rawText.replace("\r", " ").trim()
        val stopBoundary = "(?=[.,;\\n]|\\s+(?:so tien|so du|luc|vao luc|ref|ma gd|noi dung)|$)"
        val atMerchant = Regex("\\b(?:tai\\s+POS|tai|merchant:?|o)\\s+([^.,;\\n]+?)" + stopBoundary, RegexOption.IGNORE_CASE)
        val match = atMerchant.find(clean)
        if (match != null) {
            val merchant = match.groupValues[1].trim()
            if (merchant.length >= 2 && !merchant.all(Char::isDigit)) {
                return merchant
            }
        }
        val paymentFor = Regex("\\b(?:thanh toan cho|chuyen den|chuyen cho)\\s+([^.,;\\n]+?)" + stopBoundary, RegexOption.IGNORE_CASE)
        val matchPay = paymentFor.find(clean)
        if (matchPay != null) {
            val target = matchPay.groupValues[1].trim()
            if (target.length in 2..50 && !target.all(Char::isDigit)) return target
        }
        return clean.take(500)
    }

    private val credit = Regex("ghi co|bao co|nhan (?:duoc )?(?:tien|chuyen khoan)|tien vao|\\bcredited\\b|\\b(?:money|payment|funds|credit) received\\b|\\breceived (?:money|payment|funds|credit)\\b|credit entry")
    private val debit = Regex("ghi no|bao no|tien ra|da thanh toan|thanh toan thanh cong|payment successful|\\bpaid\\b|\\bpurchase\\b|\\bdebited\\b|chi tieu|rut tien|da chuyen|chuyen tien thanh cong")
    private val activity = Regex("giao dich|bien dong|transaction|ghi [cn]o|bao [cn]o|nhan tien|chuyen tien|thanh toan|chi tieu|rut tien|credited|debited|payment|paid|purchase|received|refund|hoan tien|\\b(?:ps|tk)\\b")

    // Only explicitly labelled, delimited values vary; amounts and booking words remain checked globally.
    private val variableValue = Regex("(?i)(\\b(?:merchant|recipient|sender|description|account|nguoi nhan|nguoi gui|noi dung|tai khoan|cua hang)\\s*[:=]\\s*)([^;|\\n]{1,160})")
    private fun templateText(sample: String,variableFields: Boolean,normalized: String): String {
        if(!variableFields) return normalized
        val lines = java.text.Normalizer.normalize(sample,java.text.Normalizer.Form.NFD)
            .replace(combiningMarks,"").replace('đ','d').replace('Đ','D')
        return normalize(variableValue.replace(lines) { match ->
            val value = normalize(match.groupValues[2])
            if(money.containsMatchIn(value) || blocked.containsMatchIn(value) || cancelled.containsMatchIn(value) || credit.containsMatchIn(value) || debit.containsMatchIn(value) || refund.containsMatchIn(value)) match.value
            else match.groupValues[1] + "{field}"
        })
    }

    fun learn(sample: String,amountText: String,type: TransactionType,variableFields: Boolean = false): LearnedNotificationRule {
        val evidence = normalize(sample)
        val text = templateText(sample,variableFields,evidence)
        val amount = normalize(amountText)
        require(text.length <= 2048 && text.any(Char::isLetter) && ParsingValues.vnd(amount) != null)
        require(!blocked.containsMatchIn(evidence) && !cancelled.containsMatchIn(evidence))
        require(!refund.containsMatchIn(evidence) || type == TransactionType.REFUND)
        require(type != TransactionType.EXPENSE || !credit.containsMatchIn(evidence))
        require(type == TransactionType.EXPENSE || !debit.containsMatchIn(evidence) || refund.containsMatchIn(evidence))
        val occurrences = Regex("(?<![0-9.,])${Regex.escape(amount)}(?![0-9.,])").findAll(text).toList()
        require(occurrences.size == 1)
        val match = occurrences.single()
        val sign = text.substring(0,match.range.first).trimEnd().lastOrNull()
        require(!(sign == '+' && type == TransactionType.EXPENSE || sign == '-' && type != TransactionType.EXPENSE))
        val rule = LearnedNotificationRule(templateFingerprint(text.substring(0,match.range.first)),templateFingerprint(text.substring(match.range.last+1)),type,variableFields)
        rule.validate()
        return rule
    }

    private fun templateFingerprint(text: String): String = TransactionFingerprint.hash(numbers.replace(text,"#"))

    fun parse(input: NotificationInput,source: ExtendedSource): ParseResult {
        if(!source.enabled || input.packageName != source.packageName) return fail(ParseStatus.UNSUPPORTED,"SOURCE_DISABLED")
        if(source.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
            return if(com.hipeteam.autoledger.notification.OrderNotificationPolicy.isRelevant(input))
                fail(ParseStatus.AMBIGUOUS,"ORDER_REQUIRES_REVIEW") else fail(ParseStatus.UNSUPPORTED,"ORDER_NO_MONEY_EVIDENCE")
        if(input.groupSummary || !CapturePolicy.mayStore(input)) return fail(ParseStatus.UNSUPPORTED,"NON_TRANSACTION")
        val text = input.normalizedText
        if(text.length > 4096) return fail(ParseStatus.UNSUPPORTED,"GENERIC_CONTENT_TOO_LONG")
        if(foreignCurrency.containsMatchIn(text) || summary.containsMatchIn(text))
            return fail(ParseStatus.AMBIGUOUS,"GENERIC_CURRENCY_OR_SUMMARY")
        if(blocked.containsMatchIn(text) || cancelled.containsMatchIn(text)) return fail(ParseStatus.AMBIGUOUS,"GENERIC_NON_BOOKING_MESSAGE")
        // Recognize the complete credit-card booking sentence even for an existing
        // extended source. Never infer a bank from its display name or a bare sign.
        val cardBooking = com.hipeteam.autoledger.parser.vib.VibParser().parse(input)
        if(cardBooking is ParseResult.Success) {
            if(cardBooking.transaction.direction == Direction.CREDIT)
                return fail(ParseStatus.AMBIGUOUS,"CARD_CREDIT_REQUIRES_REVIEW")
            return ParseResult.Success(cardBooking.transaction.copy(
                source = input.source, accountIdentifier = com.hipeteam.autoledger.source.ExtendedAccountIdentity.card(source.packageName,cardBooking.transaction.accountIdentifier),
                parserVersion = VERSION, recognizedType = TransactionType.EXPENSE))
        }
        if(cardBooking is ParseResult.Failure && cardBooking.status in listOf(ParseStatus.INVALID,ParseStatus.AMBIGUOUS))
            return cardBooking
        val learned = source.rules.groupBy { it.variableFields }.flatMap { (flexible,rules) ->
            val template = templateText(input.rawText,flexible,text)
            numbers.findAll(template).flatMap { match ->
            val amount = ParsingValues.vnd(match.value)
            if(amount == null) emptySequence() else {
                val before = templateFingerprint(template.substring(0,match.range.first))
                val after = templateFingerprint(template.substring(match.range.last+1))
                rules.asSequence().filter { it.before == before && it.after == after }.map { amount to it.type }
            }
            }.toList()
        }.distinct()
        if(learned.size > 1) return fail(ParseStatus.AMBIGUOUS,"CONFLICTING_LEARNED_RULES")
        if(learned.size == 1) {
            val (amount,type) = learned.single()
            if(type != TransactionType.REFUND && refund.containsMatchIn(text) ||
                type == TransactionType.EXPENSE && credit.containsMatchIn(text) ||
                type != TransactionType.EXPENSE && debit.containsMatchIn(text) && !refund.containsMatchIn(text))
                return fail(ParseStatus.AMBIGUOUS,"LEARNED_DIRECTION_CONFLICT")
            return success(input,source,amount,type,text,learned = true)
        }
        if(!activity.containsMatchIn(text)) return fail(ParseStatus.UNSUPPORTED,"GENERIC_NO_TRANSACTION_EVIDENCE")
        val candidates = money.findAll(text).filter { match ->
            val prefix = text.substring(0,match.range.first).takeLast(70)
            !balance.containsMatchIn(prefix)
        }.toList()
        if(candidates.size != 1) return fail(ParseStatus.AMBIGUOUS,"GENERIC_UNCLEAR_AMOUNT")
        val amountMatch = candidates.single()
        val amount = ParsingValues.vnd(amountMatch.groupValues[2]) ?: return fail(ParseStatus.INVALID,"GENERIC_INVALID_AMOUNT")
        val isRefund = refund.containsMatchIn(text)
        val isCredit = credit.containsMatchIn(text)
        val isDebit = debit.containsMatchIn(text)
        val sign = amountMatch.groupValues[1]
        if(!isRefund && (isCredit && isDebit || sign == "+" && isDebit) || sign == "-" && (isCredit || isRefund))
            return fail(ParseStatus.AMBIGUOUS,"GENERIC_CONFLICTING_DIRECTION")
        val type = when {
            isRefund -> TransactionType.REFUND
            sign == "+" || isCredit -> TransactionType.INCOME
            sign == "-" || isDebit -> TransactionType.EXPENSE
            else -> return fail(ParseStatus.AMBIGUOUS,"GENERIC_UNCLEAR_DIRECTION")
        }
        return success(input,source,amount,type,text)
    }

    private fun success(input: NotificationInput,source: ExtendedSource,amount: Long,type: TransactionType,normalized: String,learned: Boolean = false): ParseResult {
        if(source.accountType == AccountType.CREDIT_CARD && type == TransactionType.INCOME)
            return fail(ParseStatus.AMBIGUOUS,"CARD_CREDIT_REQUIRES_REVIEW")
        if(source.accountType == AccountType.CREDIT_CARD && type == TransactionType.EXPENSE && !learned &&
            !cardPurchase.containsMatchIn(normalized))
            return fail(ParseStatus.AMBIGUOUS,"CARD_PAYMENT_PURPOSE_UNCLEAR")
        return ParseResult.Success(Transaction(source = input.source,accountType = source.accountType,accountIdentifier = source.packageName,
            transactionTime = input.receivedAt,direction = if(type == TransactionType.EXPENSE) Direction.DEBIT else Direction.CREDIT,
            amount = amount,description = extractMerchantOrDescription(input.rawText),rawText = input.rawText,parserVersion = VERSION,
            createdAt = input.receivedAt,timestampOrigin = TimestampOrigin.RECEIVED_FALLBACK,recognizedType = type))
    }
    private fun fail(status: ParseStatus,reason: String) = ParseResult.Failure(status,reason)
}
