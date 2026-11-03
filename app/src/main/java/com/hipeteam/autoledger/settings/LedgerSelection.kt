package com.hipeteam.autoledger.settings

import com.hipeteam.autoledger.data.repository.HistoryFilter
import org.json.JSONObject
import java.time.YearMonth

data class LedgerSelection(val month: String? = null, val filter: HistoryFilter = HistoryFilter(),
    val period: String = "MONTH",val anchor: String? = null,val customEnd: String? = null,
    val savedAt: Long = 0L) {
    fun encode(): String = JSONObject().put("month",month).put("source",filter.source)
        .put("type",filter.type).put("category",filter.category).put("status",filter.status)
        .put("search",filter.search).put("start",filter.start).put("end",filter.end)
        .put("page",filter.page).put("account",filter.account).put("period",period).put("anchor",anchor).put("customEnd",customEnd)
        .put("savedAt",savedAt).toString()

    companion object {
        fun decode(value: String?): LedgerSelection = try {
            if (value == null) LedgerSelection() else {
                val json = JSONObject(value)
                val month = json.getString("month").also { YearMonth.parse(it) }
                val filter = HistoryFilter(json.getString("source"),json.getString("type"),
                    json.getString("category"),json.getString("status"),json.getString("search"),
                    json.getLong("start"),json.getLong("end"),json.getInt("page"),json.optString("account",""))
                require(filter.source in listOf("","TPBANK","VIB","MOMO","GENERIC","UNKNOWN"))
                require(filter.type in listOf("","INCOME","EXPENSE","REFUND","TRANSFER","UNKNOWN"))
                require(filter.status in listOf("","ACTIVE","IGNORED","PROVISIONAL"))
                require(filter.category.length <= 200 && filter.search.length <= 2000)
                require(filter.account.length <= 300)
                require(filter.start < filter.end && filter.page in 0..1000000)
                val period = json.optString("period","MONTH")
                com.hipeteam.autoledger.ui.ledger.ReportPeriod.valueOf(period)
                val anchor = json.optString("anchor").takeIf { it.isNotBlank() && it != "null" }?.also { java.time.LocalDate.parse(it) }
                val end = json.optString("customEnd").takeIf { it.isNotBlank() && it != "null" }?.also { java.time.LocalDate.parse(it) }
                if(period == "CUSTOM") require(anchor != null && end != null && anchor <= end)
                val savedAt = json.optLong("savedAt", 0L)
                LedgerSelection(month,filter,period,anchor,end,savedAt)
            }
        } catch (_: Exception) { LedgerSelection() }
    }
}
