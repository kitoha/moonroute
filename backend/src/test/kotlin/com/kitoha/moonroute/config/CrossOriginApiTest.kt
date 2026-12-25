package com.kitoha.moonroute.config

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.ratelimit.FixedClockConfiguration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import kotlin.jvm.optionals.getOrNull
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val FRONTEND = "https://moonroute.example"
private const val OTHER_SITE = "https://other.example"
private const val MISSING_MEETING = "/api/meetings/zzzzzzzz"

@Import(TestcontainersConfiguration::class, FixedClockConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "moonroute.cors.allowed-origins=$FRONTEND",
        "moonroute.rate-limit.enabled=true",
        "moonroute.rate-limit.trusted-proxy-count=1",
    ],
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CrossOriginApiTest(@LocalServerPort private val port: Int) {
    private val http = HttpClient.newHttpClient()

    @AfterAll
    fun closeClient() = http.close()

    @ParameterizedTest
    @CsvSource(
        "GET, $MISSING_MEETING, 404",
        "GET, /api/unknown, 404",
        "POST, /api/meetings, 400",
        "DELETE, $MISSING_MEETING/participants/not-a-uuid, 400",
    )
    fun letsFrontendReadEvenFailedResponses(method: String, path: String, status: Int) {
        val response = send(method, path, FRONTEND, client = "1.0.0.1")

        assertEquals(status, response.statusCode())
        assertEquals(FRONTEND, response.allowedOrigin())
        assertEquals("Retry-After", response.header("Access-Control-Expose-Headers"))
        assertNull(response.header("Access-Control-Allow-Credentials"))
    }

    @Test
    fun letsFrontendReadRetryAfterWithoutCountingPreflights() {
        repeat(301) { assertEquals(200, preflight("POST", "/api/meetings", client = "1.0.0.2").statusCode()) }
        repeat(10) { assertEquals(400, send("POST", "/api/meetings", FRONTEND, client = "1.0.0.2").statusCode()) }
        assertEquals(404, send("GET", MISSING_MEETING, FRONTEND, client = "1.0.0.2").statusCode())

        val rejected = send("POST", "/api/meetings", FRONTEND, client = "1.0.0.2")

        assertEquals(429, rejected.statusCode())
        assertEquals("45", rejected.header("Retry-After"))
        assertEquals(FRONTEND, rejected.allowedOrigin())
        assertEquals("Retry-After", rejected.header("Access-Control-Expose-Headers"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["GET", "POST", "DELETE"])
    fun acceptsPreflightForUsedMethodsAndHeaders(method: String) {
        val response = preflight(method, MISSING_MEETING, headers = "content-type,x-edit-token,x-owner-token")

        assertEquals(200, response.statusCode())
        assertEquals(FRONTEND, response.allowedOrigin())
        assertEquals("GET,POST,DELETE", response.header("Access-Control-Allow-Methods"))
        assertEquals(
            "content-type, x-edit-token, x-owner-token",
            response.header("Access-Control-Allow-Headers")?.lowercase(),
        )
        assertEquals("3600", response.header("Access-Control-Max-Age"))
        assertNull(response.header("Access-Control-Allow-Credentials"))
    }

    @ParameterizedTest
    @CsvSource("PUT, content-type", "PATCH, content-type", "POST, x-admin-token", "POST, authorization")
    fun refusesPreflightForAnythingElse(method: String, header: String) {
        val response = preflight(method, "/api/meetings", headers = header)

        assertEquals(403, response.statusCode())
        assertNull(response.allowedOrigin())
    }

    @ParameterizedTest
    @ValueSource(strings = [OTHER_SITE, "http://moonroute.example", "https://moonroute.example.other.example", "null"])
    fun blocksOtherOrigins(origin: String) {
        val responses = listOf(
            preflight("POST", "/api/meetings", origin = origin),
            send("GET", MISSING_MEETING, origin),
            send("POST", "/api/meetings", origin),
        )

        assertEquals(listOf(403, 403, 403), responses.map { it.statusCode() })
        assertEquals(listOf(null, null, null), responses.map { it.allowedOrigin() })
    }

    @ParameterizedTest
    @CsvSource(
        "POST, /internal/expired-meetings/erase",
        "POST, /internal/bus-data/load",
        "GET, /actuator/health",
    )
    fun keepsOperationsClosedToEveryOrigin(method: String, path: String) {
        assertNull(send(method, path, FRONTEND).allowedOrigin())
        assertNull(preflight(method, path).allowedOrigin())
    }

    @Test
    fun servesRequestsWithoutOrigin() {
        assertEquals(404, send("GET", MISSING_MEETING, origin = null).statusCode())
    }

    private fun preflight(
        method: String,
        path: String,
        origin: String = FRONTEND,
        headers: String = "content-type",
        client: String = "1.0.0.3",
    ) = exchange(path) {
        method("OPTIONS", BodyPublishers.noBody())
        header("Origin", origin)
        header("Access-Control-Request-Method", method)
        header("Access-Control-Request-Headers", headers)
        header("X-Forwarded-For", client)
    }

    private fun send(method: String, path: String, origin: String?, client: String = "1.0.0.3") = exchange(path) {
        method(method, if (method == "GET") BodyPublishers.noBody() else BodyPublishers.ofString("{}"))
        header("Content-Type", "application/json")
        header("X-Forwarded-For", client)
        origin?.let { header("Origin", it) }
    }

    private fun exchange(path: String, configure: HttpRequest.Builder.() -> Unit): HttpResponse<String> = http.send(
        HttpRequest.newBuilder(URI("http://localhost:$port$path")).apply(configure).build(),
        BodyHandlers.ofString(),
    )

    private fun HttpResponse<*>.header(name: String): String? = headers().firstValue(name).getOrNull()

    private fun HttpResponse<*>.allowedOrigin(): String? = header("Access-Control-Allow-Origin")
}
