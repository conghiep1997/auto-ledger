package com.hipeteam.autoledger.notification

/** Authentication messages are not transaction evidence and must never enter the raw inbox. */
object CapturePolicy {
    const val MAX_CONTENT_CHARS = 65536
    const val MAX_TEXT_LINES = 100
    private val combiningMarks = Regex("\\p{M}+")
    private val authentication = Regex("\\botp\\b|ma (?:xac thuc|dang nhap|bao mat)|one.time password|verification code|password reset|authentication code|security code|passcode", RegexOption.IGNORE_CASE)
    fun withinLimits(input: NotificationInput): Boolean {
        if(input.textLines.size > MAX_TEXT_LINES || input.notificationKey.length > 4096 ||
            input.packageName.length > 255 || (input.groupKey?.length ?: 0) > 4096) return false
        val fields = listOfNotNull(input.title,input.text,input.bigText,input.subText) + input.textLines
        return fields.sumOf { it.length.toLong() } <= MAX_CONTENT_CHARS
    }
    fun mayStore(input: NotificationInput): Boolean {
        if(!withinLimits(input)) return false
        return (listOfNotNull(input.title,input.text,input.bigText,input.subText) + input.textLines).none {
            val normalized = java.text.Normalizer.normalize(it,java.text.Normalizer.Form.NFD)
                .replace(combiningMarks,"").replace('đ','d').replace('Đ','D')
            authentication.containsMatchIn(normalized)
        }
    }
}
