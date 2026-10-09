package com.hipeteam.autoledger.data.repository

import com.hipeteam.autoledger.transaction.normalize.ParsingValues
import java.text.Normalizer
import java.util.Locale

data class ReviewHint(val amount: Long? = null,val type: String? = null,val category: String? = null)

/** Draft suggestions only. Never used by parsers or automatically written to the ledger. */
object ReviewSuggestions {
    // This helper runs while a review opens. Oversized evidence stays available for manual review.
    const val MAX_HINT_CHARS = 4096
    private val currency = Regex("(?<![\\w.,+'’−-])((?:[+−-][ \\t\\u00a0\\u202f]*)?[0-9][0-9.,'’ \\t\\u00a0\\u202f]*?)\\s*(?:VND|VNĐ|đ|₫)(?![\\p{L}])",RegexOption.IGNORE_CASE)
    private val marks = Regex("\\p{M}+")
    private val balancePrefix = Regex("(?:so du|balance|available|han muc)[^0-9]*$")
    private val wordPatterns = java.util.concurrent.ConcurrentHashMap<String,Regex>()
    private fun normalized(text: String) = marks.replace(Normalizer.normalize(text,Normalizer.Form.NFD),"")
        .replace('đ','d').replace('Đ','D').lowercase(Locale.ROOT)
    // Vocabulary comes exclusively from the fixed lists below; cache size is bounded.
    private fun matches(text: String,vararg words: String) = words.any {
        wordPatterns.getOrPut(it) { Regex("(?<![a-z])${Regex.escape(it)}(?![a-z])") }.containsMatchIn(text)
    }
    fun from(text: String): ReviewHint {
        if(text.length > MAX_HINT_CHARS) return ReviewHint()
        val n = normalized(text)
        if(matches(n,"that bai","khong thanh cong","chua thanh toan","khong thanh toan","da huy","bi huy","dang xu ly","cho xu ly","failed","failure","declined","cancelled","canceled","pending","unsuccessful","not paid","not completed")) return ReviewHint()
        // Offers, balances, fees and summaries are not reliable purchase-amount evidence.
        val unsafe = matches(n,"khuyen mai","uu dai","voucher","discount","promotion","toi da","up to","giam gia","hoan tien","refund","cashback","tong cong","total","phi giao dich","transaction fee")
        val tokens = currency.findAll(text).filter { match ->
            val prefix = normalized(text.substring(maxOf(0,match.range.first-35),match.range.first))
            !balancePrefix.containsMatchIn(prefix)
        }.toList()
        val fields = tokens.map { it.groupValues[1].replace('−','-') }
        val amounts = fields.map { ParsingValues.vnd(it.removePrefix("+").removePrefix("-")) }
        val amount = if(!unsafe && tokens.size == 1) amounts.single() else null
        val debit = matches(n,"thanh toan","da chi","chi tieu","payment","paid","purchase","ghi no","bao no")
        val credit = matches(n,"nhan tien","nhan tu","tien vao","received","credited","ghi co","bao co")
        val transfer = matches(n,"chuyen khoan","chuyen tien","transfer")
        if(fields.any { it.startsWith("-") && credit || it.startsWith("+") && debit }) return ReviewHint()
        val signed = fields.singleOrNull()?.trim()
        val booking = matches(n,"phat sinh","giao dich","bien dong","transaction","ghi no","ghi co","bao no","bao co")
        val card = matches(n,"the tin dung","credit card")
        val type = when {
            unsafe || transfer || debit && credit -> null
            card && signed?.startsWith("+") == true -> null
            amount != null && booking && signed?.startsWith("-") == true -> "EXPENSE"
            amount != null && booking && signed?.startsWith("+") == true -> "INCOME"
            debit != credit -> if(debit) "EXPENSE" else "INCOME"
            else -> null
        }
        val categories = listOf(
            "FOOD" to arrayOf("cafe","coffee","ca phe","an trua","an sang","an toi","restaurant","grabfood"),
            "TRANSPORT" to arrayOf("taxi","grabcar","bus","xe buyt","parking","gui xe"),
            "SHOPPING" to arrayOf("shopee","lazada","mua sam","shopping"),
            "BILLS" to arrayOf("tien dien","tien nuoc","electricity","internet bill"),
            "HEALTH" to arrayOf("nha thuoc","pharmacy","benh vien","hospital"))
            .filter { (_,words) -> matches(n,*words) }.map { it.first }
        val category = if(type == "EXPENSE") categories.singleOrNull() else null
        return ReviewHint(amount,type,category)
    }
}
