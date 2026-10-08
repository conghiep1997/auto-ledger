package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.data.db.DefaultCategories

internal data class ReviewPurpose(val key: String, val category: String, val type: String)

/** One choice per catalog category; labels come from categoryLabel in the current locale. */
internal fun reviewPurposes(type: String): List<ReviewPurpose> {
    if(type == "TRANSFER") return emptyList()
    val effectiveType = type.takeIf { it in listOf("INCOME", "REFUND") } ?: "EXPENSE"
    return DefaultCategories.idsFor(effectiveType).filter { it != "OTHER" }.map {
        ReviewPurpose(it, it, effectiveType)
    }
}

/** Preserve older drafts whose purpose keys were lunch/coffee/taxi rather than category IDs. */
internal fun restoredPurpose(key: String, category: String): String = when {
    key.isBlank() || key == "OTHER" || key.startsWith("category:") -> key
    category in DefaultCategories.values.map { it.id } -> category
    else -> key
}
