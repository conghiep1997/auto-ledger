package com.hipeteam.autoledger.data.repository

data class ReprocessFilter(val source: String? = null, val status: String? = null, val olderThanVersion: Int? = null) {
    init {
        require(source == null || source in listOf("TPBANK","VIB","MOMO","GENERIC"))
        require(status == null || status in listOf("PENDING","PARSED","UNSUPPORTED","INVALID","AMBIGUOUS","RETRYABLE_ERROR"))
        require(olderThanVersion == null || olderThanVersion > 0)
    }
}
