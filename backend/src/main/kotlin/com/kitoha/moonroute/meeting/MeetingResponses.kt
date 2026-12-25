package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.lasttrain.RouteOption
import com.kitoha.moonroute.lasttrain.RouteSummary
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

internal val CALCULATED_STATUSES = setOf(ParticipantStatus.DONE, ParticipantStatus.PARTIAL)

class CreateMeetingResponse(val code: String, val ownerToken: String)

class AddParticipantResponse(val participantId: UUID, val editToken: String, val participant: ParticipantResponse)

class MeetingResponse(
    val code: String,
    val title: String?,
    val placeName: String,
    val meetDate: LocalDate,
    val dayType: DayType,
    val expiresAt: Instant,
    val endAt: Instant?,
    val participantCount: Int,
    val calculatedCount: Int,
    val participants: List<ParticipantResponse>,
) {
    companion object {
        fun of(meeting: Meeting, participants: List<Participant>): MeetingResponse {
            val calculated = participants.filter { it.status in CALCULATED_STATUSES }
            return MeetingResponse(
                code = meeting.code,
                title = meeting.title,
                placeName = meeting.placeName,
                meetDate = meeting.meetDate,
                dayType = meeting.dayType,
                expiresAt = meeting.expiresAt,
                endAt = calculated.mapNotNull { it.deadlineAt }.minOrNull(),
                participantCount = participants.size,
                calculatedCount = calculated.size,
                participants = participants.map(ParticipantResponse::of),
            )
        }
    }
}

class ParticipantResponse(
    val id: UUID,
    val nickname: String?,
    val homeLabel: String?,
    val status: ParticipantStatus,
    val deadlineAt: Instant?,
    val arriveAt: Instant?,
    val hasEstimate: Boolean,
    val route: RouteSummary?,
    val otherOptions: List<RouteOption>,
) {
    companion object {
        fun of(participant: Participant) = ParticipantResponse(
            id = checkNotNull(participant.id),
            nickname = participant.nickname,
            homeLabel = participant.homeLabel,
            status = participant.status,
            deadlineAt = participant.deadlineAt,
            arriveAt = participant.arriveAt,
            hasEstimate = participant.hasEstimate,
            route = participant.routeSummary,
            otherOptions = participant.otherOptions.orEmpty(),
        )
    }
}
