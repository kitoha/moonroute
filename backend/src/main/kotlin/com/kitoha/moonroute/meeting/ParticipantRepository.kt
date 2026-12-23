package com.kitoha.moonroute.meeting

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ParticipantRepository : JpaRepository<Participant, UUID> {
    fun findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meetingId: UUID): List<Participant>
}
