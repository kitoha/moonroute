package com.kitoha.moonroute.ratelimit

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.meeting.AdjustableClock
import com.kitoha.moonroute.meeting.MeetingApiTestConfiguration
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ADMIN_TOKEN = "count-test-token"

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(properties = ["moonroute.rate-limit.enabled=true", "moonroute.admin-token=$ADMIN_TOKEN"])
@AutoConfigureMockMvc
class SharedRequestCounterTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: AdjustableClock,
) {
    private val client = ClientNetwork("203.0.113.7")
    private val servers = List(2) { SharedRequestCounter(jdbc, clock) }

    @BeforeEach
    fun reset() {
        jdbc.sql("delete from request_count").update()
        clock.now = Instant.parse("2026-12-24T12:00:50Z")
    }

    @Test
    fun addsUpRequestsOfAllServersExactly() {
        val accepted = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            executor
                .invokeAll(
                    List(100) {
                        Callable { servers[it % 2].isWithinLimit(client, RequestKind.ADD_PARTICIPANT) }
                    },
                )
                .count { it.get() }
        }

        assertEquals(RequestKind.ADD_PARTICIPANT.perMinute, accepted)
    }

    @Test
    fun countsEachClientAndKindSeparatelyAndStartsOverNextMinute() {
        repeat(10) { assertTrue(servers[it % 2].isWithinLimit(client, RequestKind.CREATE_MEETING)) }
        servers.forEach { assertFalse(it.isWithinLimit(client, RequestKind.CREATE_MEETING)) }

        assertTrue(servers[0].isWithinLimit(client, RequestKind.ADD_PARTICIPANT))
        assertTrue(servers[0].isWithinLimit(ClientNetwork("203.0.113.8"), RequestKind.CREATE_MEETING))
        clock.now += Duration.ofSeconds(10)
        assertTrue(servers[0].isWithinLimit(client, RequestKind.CREATE_MEETING))
    }

    @Test
    fun keepsOnlyRecentCountsWithoutTheAddress() {
        servers[0].isWithinLimit(client, RequestKind.CREATE_MEETING)
        assertFalse(
            client.address in jdbc.sql("select requester_hash from request_count").query(String::class.java).single(),
        )

        clock.now += Duration.ofMinutes(2)
        servers[0].isWithinLimit(client, RequestKind.CREATE_MEETING)

        assertEquals(1, storedCount())
    }

    @Test
    fun dailyEraseRemovesCountsLeftBehind() {
        servers[0].isWithinLimit(client, RequestKind.CREATE_MEETING)
        clock.now += Duration.ofMinutes(2)

        mockMvc.post("/internal/expired-meetings/erase") { header("X-Admin-Token", ADMIN_TOKEN) }
            .andExpect { status { isOk() } }

        assertEquals(0, storedCount())
    }

    @Test
    fun rejectsClientThatUsedUpItsLimitOnAnotherServer() {
        repeat(10) { servers[0].isWithinLimit(ClientNetwork("127.0.0.1"), RequestKind.CREATE_MEETING) }

        mockMvc
            .post("/api/meetings") {
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isTooManyRequests() }
                header { string("Retry-After", "10") }
            }
    }

    @Test
    fun countsOnlyCreationsAndHomesInTheDatabase() {
        mockMvc.post("/api/places/search") {
            contentType = MediaType.APPLICATION_JSON
            content = "{}"
        }

        assertEquals(0, storedCount())
    }

    private fun storedCount(): Int = jdbc.sql("select count(*) from request_count").query(Int::class.java).single()
}
