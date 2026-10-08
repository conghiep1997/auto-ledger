package com.hipeteam.autoledger.notification

/** Conservative redaction for collection. Review samples before sharing: free-form names may remain. */
object MoMoSampleSanitizer {
    private val phone = Regex("(?<![\\d.,])(?:\\+84|0)[0-9][0-9 .-]{7,12}[0-9](?![\\d.,])")
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val url = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val labeledId = Regex("((?:số tài khoản|tài khoản|số điện thoại|mã giao dịch|transaction id)\\s*[:#]\\s*)[^\\s,;]+", RegexOption.IGNORE_CASE)
    private val counterparty = Regex("(?im)^(Nhận từ|Chuyển đến|Thanh toán cho)\\s+(.+?)(?=\\s+[+-]?[0-9]+(?:[.,][0-9]{3})*\\s*(?:đ|VND)|$)")
    fun redact(value: String?): String? = value?.let {
        counterparty.replace(labeledId.replace(url.replace(email.replace(phone.replace(it, "[PHONE]"), "[EMAIL]"), "[LINK]")) {
            match -> match.groupValues[1] + "[IDENTIFIER]"
        }) { match -> match.groupValues[1] + " [COUNTERPARTY]" }
    }
    fun sanitize(input: NotificationInput) = input.copy(
        title = redact(input.title), text = redact(input.text), bigText = redact(input.bigText),
        subText = redact(input.subText), textLines = input.textLines.map { redact(it).orEmpty() },
    )
}
