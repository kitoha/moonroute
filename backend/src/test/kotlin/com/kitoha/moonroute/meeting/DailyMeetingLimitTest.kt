package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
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
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val LIMIT = 3

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(properties = ["moonroute.meeting.daily-limit=$LIMIT"])
@AutoConfigureMockMvc
class DailyMeetingLimitTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val service: MeetingService,
    @Autowired private val eraser: ExpiredMeetingEraser,
    @Autowired private val meetings: MeetingRepository,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: AdjustableClock,
    @Autowired private val linkCodes: ScriptedLinkCodes,
) {
    @BeforeEach
    fun reset() {
        jdbc.sql("delete from meeting").update()
        jdbc.sql("delete from meeting_creation_count").update()
        clock.now = MEETING_DAY_NOON
        linkCodes.reset()
    }

    @Test
    fun rejectsMeetingsOverTheLimitUntilKoreanMidnight() {
        repeat(LIMIT) { create() }
        clock.now = Instant.parse("2026-12-23T14:58:58.500Z")

        mockMvc
            .post("/api/meetings") {
                contentType = MediaType.APPLICATION_JSON
                content =
                    """{"title":"송년회","place":{"name":"강남역","lat":37.4979,"lng":127.0276},"meetDate":"2026-12-23"}"""
            }.andExpect {
                status { isTooManyRequests() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                header { string("Retry-After", "62") }
                jsonPath("$.status") { value(429) }
                jsonPath("$.code") { value("DAILY_MEETING_LIMIT") }
            }
        assertEquals(LIMIT.toLong(), meetings.count())

        clock.now = Instant.parse("2026-12-23T15:00:00Z")
        create()
        assertEquals(LIMIT + 1L, meetings.count())
    }

    @Test
    fun staysWithinTheLimitWhenRequestedAtTheSameTime() {
        val outcomes =
            Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                executor.invokeAll(List(20) { Callable { runCatching { create() } } }).map { it.get() }
            }

        assertEquals(LIMIT, outcomes.count { it.isSuccess })
        assertEquals(
            setOf<ErrorCode?>(ErrorCode.DAILY_MEETING_LIMIT),
            outcomes.filter { it.isFailure }.map { (it.exceptionOrNull() as? ApiException)?.code }.toSet(),
        )
        assertEquals(LIMIT.toLong(), meetings.count())
    }

    @Test
    fun countsOnlySavedMeetings() {
        linkCodes.reset("aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "bbbbbbbb")
        repeat(2) { create() }
        assertFailsWith<ApiException> { create(LocalDate.of(2026, 12, 1)) }

        create()

        assertEquals(LIMIT.toLong(), meetings.count())
        assertFailsWith<ApiException> { create() }
    }

    @Test
    fun doesNotFreeUpWhenMeetingsAreErased() {
        repeat(LIMIT) { create() }
        jdbc.sql("update meeting set expires_at = created_at - interval '10 years'").update()
        assertEquals(LIMIT, eraser.erase().meetingCount)

        assertFailsWith<ApiException> { create() }
    }

    private fun create(meetDate: LocalDate = LocalDate.of(2026, 12, 23)) =
        service.create(CreateMeetingRequest("송년회", PlaceRequest("강남역", 37.4979, 127.0276), meetDate))
}
