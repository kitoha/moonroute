package com.kitoha.moonroute.config

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.ratelimit.FixedClockConfiguration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class, FixedClockConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.main.cloud-platform=kubernetes",
        "moonroute.rate-limit.enabled=true",
        "moonroute.rate-limit.trusted-proxy-count=1",
    ],
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DeployedServerTest(@LocalServerPort private val port: Int, @Autowired private val json: JsonMapper) {
    private val http = HttpClient.newHttpClient()

    @AfterAll
    fun closeClient() = http.close()

    @Test
    fun countsRequestsByAddressAddedByProxyNotByClient() {
        val statuses = (1..11).map { createMeeting("9.9.9.$it, 1.1.1.1") }

        assertEquals(List(10) { 400 } + 429, statuses)
        assertEquals(400, createMeeting("9.9.9.1, 2.2.2.2"))
    }

    @Test
    fun showsOnlyOverallHealth() {
        val response = get("/actuator/health")

        assertEquals(200, response.statusCode())
        assertEquals("UP", json.readTree(response.body())["status"].asString())
        assertEquals(emptySet(), json.readTree(response.body()).propertyNames().toSet() - setOf("status", "groups"))
        assertEquals(404, get("/actuator/health/db").statusCode())
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "/env", "/info", "/metrics", "/configprops", "/beans", "/loggers", "/heapdump"])
    fun hidesOtherOperationsEndpoints(path: String) {
        assertEquals(404, get("/actuator$path").statusCode())
    }

    private fun createMeeting(forwardedFor: String): Int = exchange("/api/meetings") {
        header("X-Forwarded-For", forwardedFor)
        header("X-Forwarded-Proto", "https")
        header("Content-Type", "application/json")
        POST(BodyPublishers.ofString("{}"))
    }.statusCode()

    private fun get(path: String) = exchange(path) { GET() }

    private fun exchange(path: String, configure: HttpRequest.Builder.() -> Unit): HttpResponse<String> = http.send(
        HttpRequest.newBuilder(URI("http://localhost:$port$path")).apply(configure).build(),
        BodyHandlers.ofString(),
    )
}
