package com.kitoha.moonroute.config

import com.kitoha.moonroute.TestcontainersConfiguration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.core.Ordered
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.web.filter.CorsFilter
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublisher
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import kotlin.jvm.optionals.getOrNull
import kotlin.test.assertContains
import kotlin.test.assertEquals

private const val LIMIT = 16 * 1024
private const val FRONTEND = "https://moonroute.example"

@Import(TestcontainersConfiguration::class, RequestSizeApiTest.CrossOriginFilter::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["moonroute.cors.allowed-origins=$FRONTEND"],
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RequestSizeApiTest(@LocalServerPort private val port: Int) {
    private val http = HttpClient.newHttpClient()

    @AfterAll
    fun closeClient() = http.close()

    @ParameterizedTest
    @ValueSource(strings = ["/api/meetings", "/api/meetings/zzzzzzzz/participants", "/api/places/search"])
    fun rejectsBodyOverTheLimitWithAndWithoutDeclaredLength(path: String) {
        listOf(declaredLength(query(LIMIT + 1)), chunked(query(LIMIT + 1))).forEach { body ->
            val response = send(path, body)

            assertEquals(413, response.statusCode())
            assertEquals("application/problem+json", response.header("Content-Type"))
            assertContains(response.body(), "\"status\":413")
            assertContains(response.body(), "\"code\":\"REQUEST_TOO_LARGE\"")
            assertEquals(FRONTEND, response.header("Access-Control-Allow-Origin"))
        }
    }

    @Test
    fun acceptsBodyExactlyAtTheLimit() {
        listOf(declaredLength(query(LIMIT)), chunked(query(LIMIT))).forEach { body ->
            val response = send("/api/places/search", body)

            assertEquals(200, response.statusCode())
            assertEquals("""{"places":[],"unsupportedStations":[]}""", response.body())
        }
    }

    @Test
    fun stopsReadingEndlessBodyAtTheLimit() {
        Socket("localhost", port).use { socket ->
            socket.soTimeout = 5_000
            val chunk = "4000\r\n${"a".repeat(0x4000)}\r\n"
            socket.outputStream.write((chunkedHeaders() + chunk + chunk).toByteArray())

            assertContains(socket.inputStream.bufferedReader().readLine(), "413")
        }
    }

    @Test
    fun answersInvalidRequestForBrokenChunks() {
        Socket("localhost", port).use { socket ->
            socket.soTimeout = 5_000
            socket.outputStream.write("${chunkedHeaders()}not-a-size\r\n".toByteArray())

            assertContains(socket.inputStream.bufferedReader().readLine(), "400")
        }
    }

    private fun chunkedHeaders() = "POST /api/places/search HTTP/1.1\r\nHost: localhost\r\n" +
        "Content-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n"

    private fun query(bytes: Int): String {
        val body = """{"query":"없는곳"}"""
        return body + " ".repeat(bytes - body.toByteArray().size)
    }

    private fun declaredLength(body: String): BodyPublisher = BodyPublishers.ofString(body)

    private fun chunked(body: String): BodyPublisher = BodyPublishers.ofInputStream { body.byteInputStream() }

    private fun send(path: String, body: BodyPublisher): HttpResponse<String> = http.send(
        HttpRequest
            .newBuilder(URI("http://localhost:$port$path"))
            .header("Content-Type", "application/json")
            .header("Origin", FRONTEND)
            .POST(body)
            .build(),
        BodyHandlers.ofString(),
    )

    private fun HttpResponse<*>.header(name: String): String? = headers().firstValue(name).getOrNull()

    @TestConfiguration(proxyBeanMethods = false)
    class CrossOriginFilter {
        @Bean
        fun outermostCrossOriginFilter(): FilterRegistrationBean<CorsFilter> {
            val policy = CorsConfiguration().apply { allowedOrigins = listOf(FRONTEND) }.applyPermitDefaultValues()
            val policies = UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/api/**", policy) }
            return FilterRegistrationBean(CorsFilter(policies)).apply { order = Ordered.HIGHEST_PRECEDENCE }
        }
    }
}
