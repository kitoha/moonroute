package com.kitoha.moonroute.busdata

import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

private const val SUCCESS_CODE = "0"
private const val NO_DATA_CODE = "4"
private const val KEY_ERROR_CODE = "7"
private const val QUOTA_CODE = "8"

private val quotaMessage =
    Regex("""LIMITED[_ ]NUMBER[_ ]OF[_ ]SERVICE[_ ]REQUESTS|returnReasonCode\W+22\b|에러코드\(22\)""")
private val keyMessage =
    Regex(
        """SERVICE[_ ]KEY[_ ]IS|SERVICE[_ ]ACCESS[_ ]DENIED|DEADLINE[_ ]HAS[_ ]EXPIRED|""" +
            """returnReasonCode\W+(20|30|31|32)\b|에러코드\((20|30|31|32)\)""",
    )

class BusResponse private constructor(private val root: JsonNode) {
    private val headerCode: String = root.path("msgHeader").path("headerCd").asString("")

    val items: List<JsonNode>
        get() {
            val itemList = root.path("msgBody").path("itemList")
            return if (itemList.isArray) itemList.values().toList() else listOf(itemList).filter { it.isObject }
        }

    val isNoData: Boolean get() = headerCode == NO_DATA_CODE

    val isSuccess: Boolean get() = headerCode == SUCCESS_CODE

    val isQuotaExceeded: Boolean get() = headerCode == QUOTA_CODE

    val isKeyRejected: Boolean get() = headerCode == KEY_ERROR_CODE

    companion object {
        fun parse(json: JsonMapper, body: String): BusResponse? = try {
            json.readTree(body).takeIf { it.isObject }?.let(::BusResponse)
        } catch (_: JacksonException) {
            null
        }

        fun saysQuotaExceeded(body: String): Boolean = quotaMessage.containsMatchIn(body)

        fun saysKeyRejected(body: String): Boolean = keyMessage.containsMatchIn(body)
    }
}
