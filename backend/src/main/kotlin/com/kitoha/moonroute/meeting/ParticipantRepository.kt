package com.kitoha.moonroute.meeting

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface ParticipantRepository : JpaRepository<Participant, UUID> {
    fun findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meetingId: UUID): List<Participant>

    fun findByIdAndMeetingId(id: UUID, meetingId: UUID): Participant?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participant p where p.id = :id and p.meeting.id = :meetingId")
    fun findLockedByIdAndMeetingId(id: UUID, meetingId: UUID): Participant?

    fun countByMeetingId(meetingId: UUID): Long

    @Modifying
    @Query("delete from Participant p where p.meeting.id = :meetingId")
    fun deleteRowsByMeetingId(meetingId: UUID): Int

    @Modifying
    @Query("delete from Participant p where p.id = :id")
    fun deleteRowById(id: UUID): Int
}
