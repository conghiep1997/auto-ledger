package com.hipeteam.autoledger.category

import com.hipeteam.autoledger.data.db.CategoryRuleEntity
import java.util.Locale
import com.hipeteam.autoledger.transaction.normalize.ParsingValues

object CategoryRules {
    fun category(source: String, description: String?, rules: List<CategoryRuleEntity>): String? {
        return matcher(rules)(source,description)
    }

    /** Prepare once per batch; preserve priority/id ordering and source scoping. */
    fun matcher(rules: List<CategoryRuleEntity>): (String,String?) -> String? {
        val prepared = rules.filter { it.enabled }
            .sortedWith(compareByDescending<CategoryRuleEntity> { it.priority }.thenBy { it.id })
            .map { it to ParsingValues.normalize(it.pattern).lowercase(Locale.ROOT) }
            .filter { it.second.isNotEmpty() }
        return { source,description ->
            val text = ParsingValues.normalize(description.orEmpty()).lowercase(Locale.ROOT)
            prepared.firstOrNull { (rule,pattern) ->
                (rule.source == null || rule.source == source) && when(rule.operator) {
                    "CONTAINS" -> text.contains(pattern)
                    "EQUALS" -> text == pattern
                    else -> false
                }
            }?.first?.categoryId
        }
    }
}
