package com.hipeteam.autoledger.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(@PrimaryKey val id: String, val name: String, val isDefault: Boolean = false, val enabled: Boolean = true)

@Entity(tableName = "category_rules")
data class CategoryRuleEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: String, val pattern: String, val operator: String = "CONTAINS",
    val source: String? = null, val priority: Int = 0, val enabled: Boolean = true)

data class CategoryTotal(val category: String?, val type: String, val total: Long)

object DefaultCategories {
    val values = listOf("FOOD" to "Ăn uống", "SHOPPING" to "Mua sắm", "TRANSPORT" to "Di chuyển",
        "BILLS" to "Hóa đơn", "HEALTH" to "Sức khỏe", "ENTERTAINMENT" to "Giải trí",
        "GROCERIES" to "Đi chợ / siêu thị", "HOUSING" to "Nhà ở", "EDUCATION" to "Học tập",
        "FAMILY" to "Gia đình", "PERSONAL" to "Chăm sóc cá nhân", "TRAVEL" to "Du lịch",
        "GIFTS" to "Quà tặng", "SALARY" to "Lương", "BONUS" to "Thưởng",
        "FREELANCE" to "Làm thêm / kinh doanh", "INVESTMENT" to "Lãi / đầu tư",
        "WITHDRAWAL" to "Rút tiền mặt", "TRANSFER" to "Chuyển nội bộ", "OTHER" to "Khác")
        .map { CategoryEntity(it.first, it.second, isDefault = true) }

    val expenseIds = listOf("FOOD","GROCERIES","TRANSPORT","WITHDRAWAL","SHOPPING","BILLS","HOUSING",
        "HEALTH","EDUCATION","FAMILY","PERSONAL","ENTERTAINMENT","TRAVEL","GIFTS")
    val incomeIds = listOf("SALARY","BONUS","FREELANCE","INVESTMENT","GIFTS")

    fun idsFor(type: String): List<String> = when(type) {
        "INCOME" -> incomeIds + "OTHER"
        "TRANSFER" -> listOf("TRANSFER","OTHER")
        else -> expenseIds + "OTHER"
    }
}

data class RuleTarget(val id: Long, val source: String, val description: String?, val parsedCategory: String?, val category: String?,val type: String)
