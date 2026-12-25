package com.kitoha.moonroute.meeting

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class ExpiredMeetingEraser(
    private val meetings: MeetingRepository,
    private val participants: ParticipantRepository,
    private val clock: Clock,
) {
    @Transactional
    fun erase(): EraseReport {
        val now = clock.instant()
        val meetingCount = meetings.erasePersonalDataExpiredAt(now)
        val participantCount = participants.erasePersonalDataExpiredAt(now)
        return EraseReport(meetingCount, participantCount)
    }
}

data class EraseReport(val meetingCount: Int, val participantCount: Int)
