package com.hipeteam.autoledger.source

import com.hipeteam.autoledger.transaction.model.AccountType
import com.hipeteam.autoledger.transaction.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject

enum class SourcePurpose { FINANCIAL, ORDERS }

/** Package identity is stable; labels never establish trust or transaction identity. */
data class ExtendedSource(
    val packageName: String,
    val label: String,
    val accountType: AccountType = AccountType.BANK_ACCOUNT,
    val enabled: Boolean = true,
    val rules: List<LearnedNotificationRule> = emptyList(),
    val purpose: SourcePurpose = SourcePurpose.FINANCIAL,
) {
    fun validate() {
        require(Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(packageName) && packageName.length <= 255)
        require(label.isNotBlank() && label.length <= 80)
        require(accountType in listOf(AccountType.BANK_ACCOUNT,AccountType.CREDIT_CARD,AccountType.WALLET))
        require(rules.size <= 20)
        rules.forEach { it.validate() }
    }
}

/** Fingerprints of normalized template halves; no original notification text is stored here. */
data class LearnedNotificationRule(val before: String,val after: String,val type: TransactionType,val variableFields: Boolean = false) {
    fun validate() {
        require(Regex("[0-9a-f]{64}").matches(before) && Regex("[0-9a-f]{64}").matches(after))
        require(type in listOf(TransactionType.INCOME,TransactionType.EXPENSE,TransactionType.REFUND))
    }
}

object ExtendedSourceCodec {
    fun encode(sources: List<ExtendedSource>): String {
        require(sources.size <= 50 && sources.map { it.packageName }.distinct().size == sources.size)
        return JSONArray().apply { sources.forEach { source ->
            source.validate()
            put(JSONObject().put("package",source.packageName).put("label",source.label).put("kind",source.accountType.name)
                .put("enabled",source.enabled).put("purpose",source.purpose.name).put("rules",JSONArray().apply { source.rules.forEach {
                    put(JSONObject().put("before",it.before).put("after",it.after).put("type",it.type.name).put("variableFields",it.variableFields))
                } }))
        } }.toString()
    }
    fun decode(value: String?): List<ExtendedSource> {
        if(value.isNullOrBlank()) return emptyList()
        val array = JSONArray(value)
        require(array.length() <= 50)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val rules = item.getJSONArray("rules")
            require(rules.length() <= 20)
            ExtendedSource(item.getString("package"),item.getString("label"),AccountType.valueOf(item.getString("kind")),item.getBoolean("enabled"),
                (0 until rules.length()).map { rules.getJSONObject(it).let { rule ->
                    LearnedNotificationRule(rule.getString("before"),rule.getString("after"),TransactionType.valueOf(rule.getString("type")),rule.optBoolean("variableFields",false))
                } }, if(item.has("purpose")) SourcePurpose.valueOf(item.getString("purpose")) else
                    suggestedSourcePurpose(InstalledSourceApp(item.getString("package"),item.getString("label"))))
                .also { it.validate() }
        }.also { require(it.map { source -> source.packageName }.distinct().size == it.size) }
    }
}
