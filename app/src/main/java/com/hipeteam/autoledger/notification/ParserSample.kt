package com.hipeteam.autoledger.notification

import org.json.JSONArray
import org.json.JSONObject

/** Collection template only; preparing a sample does not add a supported parser format. */
object ParserSample {
    fun prepare(input: NotificationInput,appVersion: String,parserVersion: Int?): String {
        val sanitized = MoMoSampleSanitizer.sanitize(input)
        return JSONObject().put("fixtureVersion",1).put("source",input.source.name)
            .put("packageName",input.packageName).put("appVersion",appVersion.trim().take(100))
            .put("parserVersion",parserVersion ?: JSONObject.NULL).put("receivedAt",input.receivedAt.toString())
            .put("postTime",input.postTime).put("groupSummary",input.groupSummary)
            .put("title",sanitized.title ?: JSONObject.NULL).put("text",sanitized.text ?: JSONObject.NULL)
            .put("bigText",sanitized.bigText ?: JSONObject.NULL).put("subText",sanitized.subText ?: JSONObject.NULL)
            .put("textLines",JSONArray(sanitized.textLines)).put("reviewed",false)
            .put("expectedResult","REQUIRES_MANUAL_REVIEW").toString(2)
    }
}
