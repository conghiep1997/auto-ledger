package com.hipeteam.autoledger.i18n

import android.app.Application
import androidx.annotation.StringRes
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.data.db.CategoryEntity
import java.util.Locale

/** Application resources follow Android's persisted per-app locale, also outside composition. */
object AppText {
    private var application = java.lang.ref.WeakReference<Application>(null)
    fun initialize(app: Application) { application = java.lang.ref.WeakReference(app); messages = null }
    fun text(@StringRes id: Int,vararg args: Any?): String =
        requireNotNull(application.get()) { "Localized resources are not initialized" }.getString(id,*args)
    fun quantity(@androidx.annotation.PluralsRes id: Int,count: Int): String =
        requireNotNull(application.get()).resources.getQuantityString(id,count,count)
    fun locale(): Locale = application.get()?.resources?.configuration?.locales?.get(0) ?: Locale.forLanguageTag("vi-VN")
    private data class Message(val pattern: Regex,val id: Int)
    private var messages: List<Message>? = null
    fun localizeMessage(value: String): String {
        val app = requireNotNull(application.get())
        val patterns = messages ?: buildList {
            val array = app.resources.obtainTypedArray(R.array.localized_messages)
            try {
                for(tag in listOf("vi","en")) {
                    val config = android.content.res.Configuration(app.resources.configuration)
                    config.setLocales(android.os.LocaleList.forLanguageTags(tag))
                    val resources = app.createConfigurationContext(config).resources
                    for(i in 0 until array.length()) {
                        val id = array.getResourceId(i,0)
                        val pieces = resources.getString(id).split(Regex("%[0-9]+\\\$s"))
                        add(Message(Regex(pieces.joinToString("(.+?)") { Regex.escape(it) }),id))
                    }
                }
            } finally { array.recycle() }
        }.also { messages = it }
        for(message in patterns) {
            val match = message.pattern.matchEntire(value) ?: continue
            return text(message.id,*match.groupValues.drop(1).toTypedArray())
        }
        return value
    }
}

fun tr(@StringRes id: Int,vararg args: Any?): String = AppText.text(id,*args)

internal fun trOrFallback(@StringRes id: Int, fallback: String): String = runCatching { tr(id) }.getOrDefault(fallback)

/** IDs remain stable in Room; user-created names are never translated. */
fun categoryLabel(category: CategoryEntity): String {
    if(!category.isDefault) return category.name
    val id = when(category.id) {
        "WITHDRAWAL" -> R.string.category_withdrawal
        "FOOD" -> R.string.category_food
        "SHOPPING" -> R.string.category_shopping
        "TRANSPORT" -> R.string.category_transport
        "BILLS" -> R.string.category_bills
        "HEALTH" -> R.string.category_health
        "ENTERTAINMENT" -> R.string.category_entertainment
        "SALARY" -> R.string.category_salary
        "TRANSFER" -> R.string.category_transfer
        "OTHER" -> R.string.category_other
        "GROCERIES" -> R.string.category_groceries
        "HOUSING" -> R.string.category_housing
        "EDUCATION" -> R.string.category_education
        "FAMILY" -> R.string.category_family
        "PERSONAL" -> R.string.category_personal
        "TRAVEL" -> R.string.category_travel
        "GIFTS" -> R.string.category_gifts
        "BONUS" -> R.string.category_bonus
        "FREELANCE" -> R.string.category_freelance
        "INVESTMENT" -> R.string.category_investment
        else -> return category.name
    }
    return tr(id)
}
