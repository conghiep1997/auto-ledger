package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.parser.GenericNotificationParser

/** Intake/review relevance only; never authorizes a transaction or guesses its direction. */
object MonetaryEvidence {
    private val balance = Regex("(?:so du|balance|han muc|limit|du no|outstanding|sd)\\s*(?:con lai|kha dung|available)?\\s*[:=]?\\s*$")

    // Alerts that are never personal balance fluctuations.
    private val nonTransactionAlert = Regex(
        "\\b(?:livestream|nang cap he thong|bao tri(?: he thong)?|tam(?: thoi)?(?: bi)? gian doan|tam dung dich vu|bao cao chien luoc|nhan dinh thi truong|ban tin (?:tai chinh|thi truong))\\b"
    )

    // Purely promotional messages without actual transaction indicators.
    private val promotionalOffer = Regex(
        "\\b(?:khuyen mai|uu dai|voucher|coupon|hoan tien den|giam den|co hoi nhan|tang ngay|tang ban|nhan ngay|mo the|mo tai khoan|dang ky ngay)\\b"
    )

    // Indicators of real movements or statements.
    private val transactionIndicator = Regex(
        "\\b(?:ps|gd|tk|so du|sd|bien dong|giao dich|da thanh toan|thanh toan thanh cong|chuyen khoan|chuyen tien|rut tien|nhan tien|nap tien|tra lai|lai tiet kiem|phi dich vu|thu phi|ghi no|ghi co|debited|credited|paid|payment successful|transferred)\\b"
    )

    // Numbers with currency: e.g. 50.000 VND, 35,500 đ, $12.50, USD 42000
    private val currencyAmount = Regex("(?<![a-z0-9.,])(?:([0-9][0-9.,]*)\\s*(vnd|dong|d|₫|usd|eur|gbp|jpy|cny|aud|sgd|thb)(?![a-z])|(vnd|usd|eur|gbp|jpy|cny|aud|sgd|thb|[$€£])\\s*([0-9][0-9.,]*))")

    // Signed numbers without currency: e.g. PS: +50.000, Giao dich -100.000
    private val signedAmount = Regex("(?<![a-z0-9.,])([+-])\\s*([0-9][0-9.,]*)")

    // Preceding banking keywords required for a signed number without currency
    private val bankingContext = Regex("\\b(?:ps|gd|tk|bien dong|giao dich|phat sinh|so du|sd|thanh toan|chuyen|rut tien|nhan tien|paid|payment|debited|credited)\\b")

    // Range separators: e.g. "26/10/2026 - 30/10/2026" or "20h00 - 20h10"
    private val rangeSeparator = Regex("(?:[0-9]+[h:/.-]|[0-9]+)\\s*[-–—]\\s*$")

    // Dotted dates to reject: e.g. 23.10.2026, 16.10.2026
    private val dottedDate = Regex("^[0-9]{1,2}\\.[0-9]{1,2}\\.[0-9]{2,4}$")

    // Percentage suffix: e.g. +3%, 5 percent, 10 phan tram
    private val percentSuffix = Regex("^\\s*(?:%|percent|phan tram)(?![a-z])")

    // Time suffixes: e.g. 20h10, 20:10
    private val timeSuffix = Regex("^(?:h[0-9]{2}|:[0-9]{2})")

    fun hasAmount(input: NotificationInput): Boolean {
        if(input.groupSummary) return false
        val text = input.normalizedText
        if(nonTransactionAlert.containsMatchIn(text)) return false
        if(promotionalOffer.containsMatchIn(text) && !transactionIndicator.containsMatchIn(text)) return false

        // Check currency amounts first
        val hasCurrency = currencyAmount.findAll(text).any { match ->
            val isSuffixUnit = match.groupValues[1].isNotEmpty()
            val value = if(isSuffixUnit) match.groupValues[1] else match.groupValues[4]
            val unit = if(isSuffixUnit) match.groupValues[2] else match.groupValues[3]
            val prefix = text.substring(0, match.range.first)
            val suffix = text.substring(match.range.last + 1)

            // If unit is bare 'd' (from đ/d), reject 1-2 digit numbers (e.g. 30d, 7d) without separators
            if(unit.equals("d", ignoreCase = true) && !value.contains('.') && !value.contains(',') && value.length < 3) {
                return@any false
            }

            isValidAmount(value, prefix, suffix)
        }
        if(hasCurrency) return true

        // Check signed amounts without currency (require banking context and formatted amount)
        return signedAmount.findAll(text).any { match ->
            val value = match.groupValues[2]
            val prefix = text.substring(0, match.range.first)
            val suffix = text.substring(match.range.last + 1)

            if(rangeSeparator.containsMatchIn(prefix)) return@any false

            val contextPrefix = prefix.takeLast(70)
            if(!bankingContext.containsMatchIn(contextPrefix)) return@any false

            // Must look like a formatted monetary amount (not a bare single/double digit like "+3")
            val isFormatted = value.contains('.') || value.contains(',') || value.length >= 3
            if(!isFormatted) return@any false

            isValidAmount(value, prefix, suffix)
        }
    }

    private fun isValidAmount(value: String, prefix: String, suffix: String): Boolean {
        if(!value.any { it in '1'..'9' }) return false
        if(percentSuffix.containsMatchIn(suffix)) return false
        if(dottedDate.matches(value)) return false
        if(suffix.startsWith("/") || prefix.endsWith("/")) return false
        if(timeSuffix.containsMatchIn(suffix)) return false
        if(balance.containsMatchIn(prefix.takeLast(70))) return false
        return true
    }
}
