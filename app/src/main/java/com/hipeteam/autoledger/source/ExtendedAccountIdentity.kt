package com.hipeteam.autoledger.source

/** Package scope plus an observed card suffix; no digits are invented for masked cards. */
object ExtendedAccountIdentity {
    fun card(packageName: String,lastFour: String?): String =
        if(lastFour == null) packageName else "$packageName#card:$lastFour"
    fun packageName(identifier: String?): String? = identifier?.substringBefore("#card:")
    fun cardSuffix(identifier: String?): String? = identifier?.substringAfter("#card:","")?.takeIf { it.isNotEmpty() }
}
