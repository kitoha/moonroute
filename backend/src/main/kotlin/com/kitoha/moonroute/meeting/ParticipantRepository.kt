package com.kitoha.moonroute.meeting

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface ParticipantRepository : JpaRepository<Participant, UUID> {
    fun findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meetingId: UUID): List<Participant>

    fun findByIdAndMeetingId(id: UUID, meetingId: UUID): Participant?

    fun countByMeetingId(meetingId: UUID): Long

    @Modifying
    @Query("delete from Participant p where p.id = :id")
    fun deleteRowById(id: UUID): Int

    @Modifying
    @Query(
        """
        update Participant p
        set p.nickname = null, p.homeLabel = null, p.editTokenHash = null, p.deadlineAt = null, p.arriveAt = null,
            p.routeSummary = null, p.otherOptions = null
        where p.nickname is not null
            and p.meeting.id in (select m.id from Meeting m where m.expiresAt <= :now)
        """,
    )
    fun erasePersonalDataExpiredAt(now: Instant): Int
}
