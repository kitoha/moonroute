package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import jakarta.persistence.EntityManager
import org.hibernate.Hibernate
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@Import(TestcontainersConfiguration::class)
@SpringBootTest(properties = ["spring.jpa.properties.hibernate.generate_statistics=true"])
@Transactional
class MeetingPersistenceTest(
    @Autowired private val meetings: MeetingRepository,
    @Autowired private val participants: ParticipantRepository,
    @Autowired private val entityManager: EntityManager,
    @Autowired private val jdbc: JdbcClient,
) {
    @Test
    fun findsSavedMeetingByCode() {
        meetings.save(meeting("k3x9q2ab"))
        flushAndClear()

        val found = assertNotNull(meetings.findByCode("k3x9q2ab"))

        assertEquals("강남역 송년회", found.title)
        assertEquals("강남역 2호선", found.placeName)
        assertEquals(37.4979, found.placeLat)
        assertEquals(127.0276, found.placeLng)
        assertEquals(LocalDate.of(2026, 12, 23), found.meetDate)
        assertEquals(DayType.WEEKDAY, found.dayType)
        assertNotNull(found.createdAt)
        assertNull(meetings.findByCode("notfound"))
    }

    @Test
    fun linkClosesWhenSecondDayAfterMeetingEndsInSeoul() {
        meetings.save(meeting("k3x9q2ab"))
        flushAndClear()

        assertEquals(Instant.parse("2026-12-25T15:00:00Z"), meetings.findByCode("k3x9q2ab")?.expiresAt)
    }

    @Test
    fun rejectsDuplicateCode() {
        meetings.saveAndFlush(meeting("k3x9q2ab"))

        assertFailsWith<DataIntegrityViolationException> {
            meetings.saveAndFlush(meeting("k3x9q2ab"))
        }
    }

    @Test
    fun savesMeetingWithSingleStatement() {
        val statements =
            countStatements {
                meetings.save(meeting("k3x9q2ab"))
                entityManager.flush()
            }

        assertEquals(1, statements)
    }

    @Test
    fun loadsOnlyOwnParticipantsInDeadlineOrderWithSingleStatement() {
        val target = meetings.save(meeting("k3x9q2ab"))
        val other = meetings.save(meeting("zzzz9999"))
        participants.save(participant(target, "서연", "2026-12-23T15:05:00Z"))
        participants.save(participant(target, "미지원", null, ParticipantStatus.UNSUPPORTED))
        participants.save(participant(target, "민지", "2026-12-23T14:12:00Z"))
        participants.save(participant(other, "다른 모임", "2026-12-23T14:00:00Z"))
        flushAndClear()

        lateinit var found: List<Participant>
        val statements =
            countStatements {
                found = participants.findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(target.id!!)
            }

        assertEquals(listOf("민지", "서연", "미지원"), found.map { it.nickname })
        assertEquals(ParticipantStatus.UNSUPPORTED, found.last().status)
        assertEquals(1, statements)
        assertFalse(Hibernate.isInitialized(found.first().meeting))
    }

    @Test
    fun allowsClearingPersonalData() {
        val meeting = meetings.save(meeting("k3x9q2ab"))
        participants.save(participant(meeting, "민지", "2026-12-23T14:12:00Z"))
        flushAndClear()

        jdbc.sql("update meeting set title = null, owner_token_hash = null").update()
        jdbc
            .sql(
                """
                update participant
                set nickname = null, home_label = null, edit_token_hash = null,
                    route_summary = null, other_options = null
                """.trimIndent(),
            ).update()

        val cleared = participants.findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meeting.id!!).single()
        assertNull(meetings.findByCode("k3x9q2ab")?.title)
        assertNull(cleared.nickname)
        assertNull(cleared.homeLabel)
        assertEquals(Instant.parse("2026-12-23T14:12:00Z"), cleared.deadlineAt)
    }

    @Test
    fun participantHasMeetingIdIndex() {
        val indexDefinitions =
            jdbc
                .sql("select indexdef from pg_indexes where tablename = 'participant'")
                .query(String::class.java)
                .list()

        assertEquals(1, indexDefinitions.count { it?.endsWith("(meeting_id)") == true })
    }

    private fun meeting(code: String) = Meeting(
        code = code,
        title = "강남역 송년회",
        placeName = "강남역 2호선",
        placeLat = 37.4979,
        placeLng = 127.0276,
        meetDate = LocalDate.of(2026, 12, 23),
        dayType = DayType.WEEKDAY,
        ownerTokenHash = "a".repeat(64),
    )

    private fun participant(
        meeting: Meeting,
        nickname: String,
        deadlineAt: String?,
        status: ParticipantStatus = ParticipantStatus.DONE,
    ) = Participant(
        meeting = meeting,
        nickname = nickname,
        homeLabel = "잠실동",
        editTokenHash = "b".repeat(64),
        status = status,
        deadlineAt = deadlineAt?.let(Instant::parse),
        arriveAt = null,
        hasEstimate = false,
    )

    private fun flushAndClear() {
        entityManager.flush()
        entityManager.clear()
    }

    private fun countStatements(block: () -> Unit): Long {
        val statistics = entityManager.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()
        block()
        return statistics.prepareStatementCount
    }
}
