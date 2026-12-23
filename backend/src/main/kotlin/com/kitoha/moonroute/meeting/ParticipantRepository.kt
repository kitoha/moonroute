package com.kitoha.moonroute.meeting

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface ParticipantRepository : JpaRepository<Participant, UUID> {
    fun findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meetingId: UUID): List<Participant>

    fun findByIdAndMeetingId(id: UUID, meetingId: UUID): Participant?

    fun countByMeetingId(meetingId: UUID): Long

    @Modifying
    @Query("delete from Participant p where p.id = :id")
    fun deleteRowById(id: UUID): Int
}
