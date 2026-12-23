package com.kitoha.moonroute.busdata

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.http.HttpStatus
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient

private const val ROUTE_INFO_PATH = "/api/rest/busRouteInfo"
private val urlSafeText = Regex("(?:[A-Za-z0-9._~-]|%[0-9A-Fa-f]{2})+")

@Component
@EnableConfigurationProperties(BusDataProperties::class)
class SeoulBusApi(private val properties: BusDataProperties, private val json: JsonMapper) : BusApi {
    private val key = properties.serviceKey.trim()
    private val encodedKey = if (urlSafeText.matches(key)) key else URLEncoder.encode(key, Charsets.UTF_8)
    private val client =
        RestClient
            .builder()
            .requestFactory(
                JdkClientHttpRequestFactory(
                    HttpClient.newBuilder().connectTimeout(properties.connectTimeout).build(),
                ).apply { setReadTimeout(properties.readTimeout) },
            ).build()

    override fun routeList(): BusApiReply = request("getBusRouteList", "") { it.items.isNotEmpty() }

    override fun routeStops(routeId: String): BusApiReply =
        request("getStaionByRoute", "&busRouteId=${URLEncoder.encode(routeId, Charsets.UTF_8)}") { response ->
            response.isNoData || response.isStopsOf(routeId)
        }

    private fun BusResponse.isStopsOf(routeId: String) =
        items.isNotEmpty() && items.all { it.path("busRouteId").asString("") == routeId }

    private fun request(operation: String, parameters: String, isUsable: (BusResponse) -> Boolean): BusApiReply {
        if (key.isEmpty()) return BusApiReply.KeyRejected
        return try {
            val uri =
                URI.create(
                    "${properties.baseUrl}$ROUTE_INFO_PATH/$operation?serviceKey=$encodedKey&resultType=json$parameters",
                )
            client.get().uri(uri).exchange { _, response ->
                val body = response.body.readAllBytes().toString(Charsets.UTF_8)
                replyOf(response.statusCode.value(), body, isUsable)
            }
        } catch (exception: Exception) {
            BusApiReply.Failed("연결 실패(${exception.javaClass.simpleName})")
        }
    }

    private fun replyOf(status: Int, body: String, isUsable: (BusResponse) -> Boolean): BusApiReply {
        val response = BusResponse.parse(json, body)
        val succeeded = status == HttpStatus.OK.value() && response != null
        if (succeeded && (response.isSuccess || response.isNoData)) {
            return when {
                containsKey(body) -> BusApiReply.Failed("응답에 서비스 키가 들어 있음")
                isUsable(response) -> BusApiReply.Received(body)
                else -> BusApiReply.Failed("응답 내용이 비었거나 요청과 다름")
            }
        }
        return when {
            isQuotaExceeded(status, body, response) -> BusApiReply.QuotaExceeded
            isKeyRejected(status, body, response) -> BusApiReply.KeyRejected
            else -> BusApiReply.Failed("오류 응답(HTTP $status)")
        }
    }

    private fun isQuotaExceeded(status: Int, body: String, response: BusResponse?) =
        status == HttpStatus.TOO_MANY_REQUESTS.value() ||
            response?.isQuotaExceeded == true ||
            BusResponse.saysQuotaExceeded(body)

    private fun isKeyRejected(status: Int, body: String, response: BusResponse?) =
        status == HttpStatus.UNAUTHORIZED.value() ||
            status == HttpStatus.FORBIDDEN.value() ||
            response?.isKeyRejected == true ||
            BusResponse.saysKeyRejected(body)

    private fun containsKey(body: String) = key in body || encodedKey in body
}
