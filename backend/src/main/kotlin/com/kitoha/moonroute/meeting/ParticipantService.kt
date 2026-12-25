package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import com.kitoha.moonroute.lasttrain.GeoPoint
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionOperations
import java.time.Clock
import java.util.UUID

private const val MAX_PARTICIPANTS = 30

@Service
class ParticipantService(
    private val meetings: MeetingRepository,
    private val participants: ParticipantRepository,
    private val lastTrain: TimeLimitedLastTrain,
    private val tokens: AccessTokens,
    private val clock: Clock,
    private val transaction: TransactionOperations,
) {
    fun add(code: String, request: AddParticipantRequest): AddParticipantResponse {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        requireSeat(meeting)
        val result =
            lastTrain.calculate(
                LastTrainQuery(
                    place = GeoPoint(meeting.placeLat, meeting.placeLng),
                    home = GeoPoint(request.home.lat, request.home.lng),
                    meetDate = meeting.meetDate,
                    dayType = meeting.dayType,
                ),
            )
        val editToken = tokens.issue()
        val saved =
            checkNotNull(
                transaction.execute {
                    val lockedMeeting = meetings.findLockedByCode(code).orThrowUnlessOpen(clock.instant())
                    requireSeat(lockedMeeting)
                    participants.save(participantOf(lockedMeeting, request, result, tokens.hash(editToken)))
                },
            )
        return AddParticipantResponse(checkNotNull(saved.id), editToken, ParticipantResponse.of(saved))
    }

    @Transactional
    fun delete(code: String, participantId: UUID, editToken: String?, ownerToken: String?) {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        val participant =
            participants.findByIdAndMeetingId(participantId, checkNotNull(meeting.id))
                ?: throw ApiException(ErrorCode.PARTICIPANT_NOT_FOUND)
        val allowed =
            tokens.matches(editToken, participant.editTokenHash) || tokens.matches(ownerToken, meeting.ownerTokenHash)
        if (!allowed) throw ApiException(ErrorCode.FORBIDDEN)
        if (participants.deleteRowById(participantId) == 0) throw ApiException(ErrorCode.PARTICIPANT_NOT_FOUND)
    }

    private fun requireSeat(meeting: Meeting) {
        if (participants.countByMeetingId(checkNotNull(meeting.id)) >= MAX_PARTICIPANTS) {
            throw ApiException(ErrorCode.MEETING_FULL)
        }
    }

    private fun participantOf(
        meeting: Meeting,
        request: AddParticipantRequest,
        result: LastTrainResult,
        editTokenHash: String,
    ) = Participant(
        meeting = meeting,
        nickname = request.nickname,
        homeLabel = request.home.label,
        editTokenHash = editTokenHash,
        status = result.status,
        deadlineAt = result.deadlineAt,
        arriveAt = result.arriveAt,
        hasEstimate = result.hasEstimate,
        routeSummary = result.route,
        otherOptions = result.otherOptions,
    )
}
