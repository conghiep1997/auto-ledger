package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.ui.ledger.reviewPurposes
import com.hipeteam.autoledger.ui.ledger.restoredPurpose
import org.junit.Assert.*
import org.junit.Test

class ReviewPurposeOptionsTest {
    @Test fun choicesFollowCatalogWithoutDuplicateCategories() {
        for(type in listOf("", "EXPENSE", "INCOME", "REFUND")) {
            val choices = reviewPurposes(type)
            assertEquals(DefaultCategories.idsFor(type).filter { it != "OTHER" },choices.map { it.category })
            assertEquals(choices.size,choices.map { it.key }.distinct().size)
            assertTrue(choices.all { it.type == type.ifBlank { "EXPENSE" } })
        }
        assertTrue(reviewPurposes("TRANSFER").isEmpty())
    }

    @Test fun olderPurposeKeysRestoreToTheirExistingCategory() {
        assertEquals("FOOD",restoredPurpose("coffee","FOOD"))
        assertEquals("FOOD",restoredPurpose("lunch","FOOD"))
        assertEquals("TRANSPORT",restoredPurpose("taxi","TRANSPORT"))
        assertEquals("BILLS",restoredPurpose("bill_refund","BILLS"))
        assertEquals("OTHER",restoredPurpose("OTHER","OTHER"))
        assertEquals("category:mine",restoredPurpose("category:mine","mine"))
        assertEquals("",restoredPurpose("","FOOD"))
    }
}
