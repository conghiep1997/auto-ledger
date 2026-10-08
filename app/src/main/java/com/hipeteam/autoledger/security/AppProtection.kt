package com.hipeteam.autoledger.security

import android.content.Context

/** Independent from financial-data reset so deleting history never disables protection. */
class AppProtection(context: Context) {
    private val preferences = context.getSharedPreferences("app_protection",Context.MODE_PRIVATE)
    val lockEnabled get() = preferences.getBoolean("lock",false)
    val screenProtected get() = preferences.getBoolean("screen",false)
    private fun save(key: String,value: Boolean) {
        check(preferences.edit().putBoolean(key,value).commit())
    }
    fun setLock(value: Boolean) = save("lock",value)
    fun setScreen(value: Boolean) = save("screen",value)
}
