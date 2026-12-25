package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.lasttrain.LegType
import com.kitoha.moonroute.lasttrain.RouteLeg
import com.kitoha.moonroute.lasttrain.RouteOption
import com.kitoha.moonroute.lasttrain.RouteOptionType
import com.kitoha.moonroute.lasttrain.RouteSummary
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.support.TransactionOperations
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val ADMIN_TOKEN = "erase-test-token"

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(properties = ["moonroute.admin-token=$ADMIN_TOKEN"])
@AutoConfigureMockMvc
class ExpiredMeetingEraseTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val eraser: ExpiredMeetingEraser,
    @Autowired private val meetings: MeetingRepository,
    @Autowired private val participants: ParticipantRepository,
    @Autowired private val transaction: TransactionOperations,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: AdjustableClock,
) {
    private val background = Executor { Thread.startVirtualThread(it) }

    @BeforeEach
    fun reset() {
        jdbc.sql("delete from participant").update()
        jdbc.sql("delete from meeting").update()
        jdbc.sql("delete from meeting_daily_count").update()
        clock.now = MEETING_DAY_NOON
    }

    @Test
    fun erasesOnlyExpiredMeetings() {
        val expired = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        val open = saveMeeting("bbbbbbbb", LocalDate.of(2026, 12, 24))
        saveParticipant(expired)
        saveParticipant(expired)
        saveParticipant(open)
        clock.now = expired.expiresAt

        assertEquals(EraseReport(meetingCount = 1, participantCount = 2), eraser.erase())

        assertEquals(listOf("bbbbbbbb"), meetings.findAll().map { it.code })
        assertEquals(listOf(DailyCount("2026-12-23", 1, 2)), dailyCounts())
        val kept = participants.findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(assertNotNull(open.id)).single()
        assertTrue(kept.personalData().none { it == null })
        assertEquals(1, participants.count())
        assertEquals("송년회", meetings.findByCode("bbbbbbbb")?.title)
    }

    @Test
    fun keepsMeetingUntilExactExpiry() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        saveParticipant(meeting)
        clock.now = meeting.expiresAt.minusMillis(1)

        assertEquals(EraseReport(0, 0), eraser.erase())
        assertEquals(1, participants.count())
        assertEquals(emptyList(), dailyCounts())
    }

    @Test
    fun findsNothingToEraseOnSecondRun() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        saveParticipant(meeting)
        clock.now = meeting.expiresAt

        assertEquals(EraseReport(1, 1), eraser.erase())
        assertEquals(EraseReport(0, 0), eraser.erase())
        assertEquals(listOf(DailyCount("2026-12-23", 1, 1)), dailyCounts())
    }

    @Test
    fun addsUpCountsByMeetingDate() {
        saveParticipant(saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 22)))
        saveMeeting("bbbbbbbb", LocalDate.of(2026, 12, 23))
        clock.now = Instant.parse("2026-12-26T00:00:00Z")
        assertEquals(EraseReport(2, 1), eraser.erase())

        val late = saveMeeting("cccccccc", LocalDate.of(2026, 12, 23))
        repeat(3) { saveParticipant(late) }
        assertEquals(EraseReport(1, 3), eraser.erase())

        assertEquals(listOf(DailyCount("2026-12-22", 1, 1), DailyCount("2026-12-23", 2, 3)), dailyCounts())
    }

    @Test
    fun removesRowsWhosePersonalDataWasAlreadyCleared() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        saveParticipant(meeting)
        jdbc.sql("update meeting set title = null, owner_token_hash = null").update()
        jdbc
            .sql(
                """
                update participant
                set nickname = null, home_label = null, edit_token_hash = null, deadline_at = null,
                    arrive_at = null, route_summary = null, other_options = null
                """.trimIndent(),
            ).update()
        clock.now = meeting.expiresAt

        assertEquals(EraseReport(1, 1), eraser.erase())
        assertEquals(0, meetings.count())
        assertEquals(listOf(DailyCount("2026-12-23", 1, 1)), dailyCounts())
    }

    @Test
    fun countsOnceWhenErasedTwiceAtTheSameTime() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        repeat(2) { saveParticipant(meeting) }
        clock.now = meeting.expiresAt

        val erasing =
            assertNotNull(
                transaction.execute {
                    meetings.findLockedByCode("aaaaaaaa")
                    List(2) {
                        CompletableFuture.supplyAsync({ eraser.erase() }, background)
                    }.also { waitUntilBlocked(sessions = 2) }
                },
            )

        assertEquals(setOf(EraseReport(1, 2), EraseReport(0, 0)), erasing.map { it.get(10, TimeUnit.SECONDS) }.toSet())
        assertEquals(listOf(DailyCount("2026-12-23", 1, 2)), dailyCounts())
    }

    @Test
    fun forgetsErasedMeeting() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        clock.now = meeting.expiresAt
        eraser.erase()

        mockMvc.get("/api/meetings/aaaaaaaa").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("MEETING_NOT_FOUND") }
        }
    }

    @Test
    fun erasesParticipantBeingSavedWhenEraseStarts() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        clock.now = meeting.expiresAt

        val report =
            assertNotNull(
                transaction.execute {
                    val locked = assertNotNull(meetings.findLockedByCode("aaaaaaaa"))
                    val erasing = CompletableFuture.supplyAsync({ eraser.erase() }, background)
                    waitUntilBlocked(sessions = 1)
                    participants.saveAndFlush(participantOf(locked))
                    erasing
                },
            ).get(10, TimeUnit.SECONDS)

        assertEquals(EraseReport(1, 1), report)
        assertEquals(0, participants.count())
        assertEquals(listOf(DailyCount("2026-12-23", 1, 1)), dailyCounts())
    }

    @Test
    fun erasesOnlyWithAdminToken() {
        val meeting = saveMeeting("aaaaaaaa", LocalDate.of(2026, 12, 23))
        saveParticipant(meeting)
        clock.now = meeting.expiresAt

        mockMvc.post("/internal/expired-meetings/erase").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/internal/expired-meetings/erase") { header("X-Admin-Token", "wrong") }
            .andExpect { status { isUnauthorized() } }
        assertEquals("송년회", meetings.findByCode("aaaaaaaa")?.title)

        mockMvc
            .post("/internal/expired-meetings/erase") { header("X-Admin-Token", ADMIN_TOKEN) }
            .andExpect {
                status { isOk() }
                jsonPath("$.meetingCount") { value(1) }
                jsonPath("$.participantCount") { value(1) }
            }
    }

    private fun waitUntilBlocked(sessions: Int) {
        val giveUpAt = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (blockedSessionCount() < sessions) {
            check(System.nanoTime() < giveUpAt) { "Erase did not wait for the locked meeting" }
            Thread.sleep(20)
        }
    }

    private fun blockedSessionCount(): Int = jdbc
        .sql(
            """
            select count(distinct pid) from pg_locks
            where not granted and cardinality(pg_blocking_pids(pid)) > 0
            """.trimIndent(),
        ).query(Int::class.java)
        .single()

    private data class DailyCount(val meetDate: String, val meetingCount: Int, val participantCount: Int)

    private fun dailyCounts(): List<DailyCount> = jdbc
        .sql("select meet_date, meeting_count, participant_count from meeting_daily_count order by meet_date")
        .query { row, _ -> DailyCount(row.getString(1), row.getInt(2), row.getInt(3)) }
        .list()

    private fun saveMeeting(code: String, meetDate: LocalDate): Meeting = meetings.save(
        Meeting(code, "송년회", "강남역", 37.4979, 127.0276, meetDate, DayType.WEEKDAY, "owner-hash"),
    )

    private fun saveParticipant(meeting: Meeting) = participants.save(participantOf(meeting))

    private fun participantOf(meeting: Meeting): Participant {
        val departAt = Instant.parse("2026-12-23T14:20:00Z")
        val arriveAt = Instant.parse("2026-12-23T15:25:00Z")
        val leg = RouteLeg(LegType.SUBWAY, "3호선", "교대", "정발산", departAt, arriveAt)
        return Participant(
            meeting = meeting,
            nickname = "민지",
            homeLabel = "일산동",
            editTokenHash = "edit-hash",
            status = ParticipantStatus.DONE,
            deadlineAt = departAt,
            arriveAt = arriveAt,
            hasEstimate = false,
            routeSummary = RouteSummary(listOf(leg), null),
            otherOptions = listOf(RouteOption(RouteOptionType.LAST_RESORT, departAt, arriveAt, listOf(leg))),
        )
    }

    private fun Participant.personalData(): List<Any?> =
        listOf(nickname, homeLabel, editTokenHash, deadlineAt, arriveAt, routeSummary, otherOptions)
}
