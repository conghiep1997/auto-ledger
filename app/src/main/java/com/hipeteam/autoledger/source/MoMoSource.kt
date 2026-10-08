package com.hipeteam.autoledger.source

/** Official Google Play application ID; no text-based source detection. */
object MoMoSource {
    const val PACKAGE_NAME = "com.mservice.momotransfer"
    fun accepts(packageName: String) = packageName == PACKAGE_NAME
}
