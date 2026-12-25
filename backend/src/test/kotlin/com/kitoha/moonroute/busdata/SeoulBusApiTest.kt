package com.kitoha.moonroute.busdata

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.slf4j.LoggerFactory
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import tools.jackson.module.kotlin.jacksonMapperBuilder
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val DECODED_KEY = "fake+fake/fake=="
private const val ENCODED_KEY = "fake%2Bfake%2Ffake%3D%3D"

@ExtendWith(OutputCaptureExtension::class)
class SeoulBusApiTest {
    private val requests = CopyOnWriteArrayList<String>()
    private lateinit var server: HttpServer

    @Volatile
    private var status = 200

    @Volatile
    private var body = ""

    @Volatile
    private var delay = Duration.ZERO

    @BeforeEach
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = Executors.newVirtualThreadPerTaskExecutor()
        server.createContext("/") { exchange ->
            requests += exchange.requestURI.toString()
            Thread.sleep(delay)
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterEach
    fun stopServer() = server.stop(0)

    @Test
    fun receivesOriginalBodyOfRouteStops() {
        body = busFixture("route-stops-100100522")

        val reply = assertIs<BusApiReply.Received>(api().routeStops("100100522"))

        assertEquals(body, reply.body)
        assertEquals(
            "/api/rest/busRouteInfo/getStaionByRoute?serviceKey=$ENCODED_KEY&resultType=json&busRouteId=100100522",
            requests.single(),
        )
    }

    @Test
    fun requestsWholeRouteListWithoutSearchWord() {
        body = """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[{"busRouteId":"100100522"}]}}"""

        assertIs<BusApiReply.Received>(api().routeList())
        assertEquals(
            "/api/rest/busRouteInfo/getBusRouteList?serviceKey=$ENCODED_KEY&resultType=json",
            requests.single(),
        )
    }

    @Test
    fun doesNotEncodeAlreadyEncodedKeyAgain() {
        body = busFixture("route-stops-100100522")

        api(key = ENCODED_KEY).routeStops("100100522")

        assertEquals(1, requests.count { "serviceKey=$ENCODED_KEY&" in it })
    }

    @Test
    fun acceptsAnswerThatRouteHasNoData() {
        body = """{"msgHeader":{"headerMsg":"결과가 없습니다.","headerCd":"4"},"msgBody":{"itemList":null}}"""

        assertIs<BusApiReply.Received>(api().routeStops("100100522"))
        assertIs<BusApiReply.Failed>(api().routeList())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"msgHeader":{"headerMsg":"한도 초과","headerCd":"8"},"msgBody":{"itemList":null}}""",
            """{"msgHeader":{"headerMsg":"LIMITED NUMBER OF SERVICE REQUESTS EXCEEDS ERROR.[인증모듈 에러코드(22)]",
                "headerCd":"7"}}""",
            "<OpenAPI_ServiceResponse><cmmMsgHeader><returnAuthMsg>" +
                "LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>",
            "<cmmMsgHeader><returnReasonCode>22</returnReasonCode></cmmMsgHeader>",
        ],
    )
    fun recognizesExceededQuota(answer: String) {
        body = answer

        assertEquals(BusApiReply.QuotaExceeded, api().routeStops("100100522"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"msgHeader":{"headerMsg":"SERVICE KEY IS NOT REGISTERED ERROR.[인증모듈 에러코드(30)]","headerCd":"7"}}""",
            "<cmmMsgHeader><returnReasonCode>30</returnReasonCode></cmmMsgHeader>",
        ],
    )
    fun recognizesRejectedKey(answer: String) {
        body = answer

        assertEquals(BusApiReply.KeyRejected, api().routeStops("100100522"))
    }

    @ParameterizedTest
    @ValueSource(ints = [429, 401, 403, 500, 503])
    fun classifiesErrorStatus(errorStatus: Int) {
        status = errorStatus
        body = "error"

        val expected =
            when (errorStatus) {
                429 -> BusApiReply.QuotaExceeded
                401, 403 -> BusApiReply.KeyRejected
                else -> BusApiReply.Failed("오류 응답(HTTP $errorStatus)")
            }
        assertEquals(expected, api().routeStops("100100522"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "<html>점검 중</html>",
            "[]",
            """{"msgHeader":{"headerCd":"1"}}""",
            """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[]}}""",
            """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[{"busRouteId":"999"}]}}""",
        ],
    )
    fun failsOnUnusableBody(answer: String) {
        body = answer

        assertIs<BusApiReply.Failed>(api().routeStops("100100522"))
    }

    @Test
    fun failsWhenServerIsTooSlowOrGone() {
        body = busFixture("route-stops-100100522")
        delay = Duration.ofSeconds(3)
        assertIs<BusApiReply.Failed>(api(readTimeout = Duration.ofMillis(200)).routeStops("100100522"))

        server.stop(0)
        assertIs<BusApiReply.Failed>(api().routeStops("100100522"))
    }

    @Test
    fun rejectsBodyContainingServiceKey() {
        body = """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[{"busRouteId":"1","echo":"$DECODED_KEY"}]}}"""

        assertIs<BusApiReply.Failed>(api().routeStops("1"))
    }

    @Test
    fun doesNotCallWithoutKey() {
        assertEquals(BusApiReply.KeyRejected, api(key = " ").routeList())
        assertEquals(emptyList(), requests)
    }

    @Test
    fun keepsServiceKeyOutOfLogsAndReplies(output: CapturedOutput) {
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        val previousLevel = root.level
        root.level = Level.TRACE
        val fakeServerLog = LoggerFactory.getLogger("com.sun.net.httpserver") as Logger
        fakeServerLog.level = Level.OFF
        val replies =
            try {
                status = 500
                body = "failed: serviceKey=$ENCODED_KEY"
                val refused = api().routeStops("100100522")
                delay = Duration.ofSeconds(3)
                val timedOut = api(readTimeout = Duration.ofMillis(200)).routeStops("100100522")
                server.stop(0)
                listOf(refused, timedOut, api().routeList(), api(key = "fake%ZZ+fake").routeList())
            } finally {
                root.level = previousLevel
                fakeServerLog.level = null
            }

        val exposed = output.all + replies
        assertTrue("TRACE" in output.all || "DEBUG" in output.all)
        assertFalse(listOf(DECODED_KEY, ENCODED_KEY, "fake%").any { it in exposed })
    }

    private fun api(key: String = DECODED_KEY, readTimeout: Duration = Duration.ofSeconds(5)) = SeoulBusApi(
        BusDataProperties(
            baseUrl = "http://localhost:${server.address.port}",
            serviceKey = key,
            connectTimeout = Duration.ofSeconds(2),
            readTimeout = readTimeout,
            retryDelay = Duration.ZERO,
        ),
        jacksonMapperBuilder().build(),
    )
}
