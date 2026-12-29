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
        val result = calculateFor(meeting, request.home)
        val editToken = tokens.issue()
        val saved =
            transaction.execute {
                val lockedMeeting = meetings.findLockedByCode(code).orThrowUnlessOpen(clock.instant())
                requireSeat(lockedMeeting)
                if (lockedMeeting.hasSamePlaceAndDate(meeting)) {
                    participants.save(participantOf(lockedMeeting, request, result, tokens.hash(editToken)))
                } else {
                    null
                }
            } ?: return add(code, request)
        return AddParticipantResponse(checkNotNull(saved.id), editToken, ParticipantResponse.of(saved))
    }

    fun update(
        code: String,
        participantId: UUID,
        editToken: String?,
        request: UpdateParticipantRequest,
    ): ParticipantResponse {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        val meetingId = checkNotNull(meeting.id)
        val current = participants.findByIdAndMeetingId(participantId, meetingId).orThrowIfMissing()
        if (!tokens.matches(editToken, current.editTokenHash)) throw ApiException(ErrorCode.FORBIDDEN)
        val result = request.home?.let { calculateFor(meeting, it) }
        return checkNotNull(
            transaction.execute {
                meetings.findLockedByCode(code).orThrowUnlessOpen(clock.instant())
                val participant = participants.findLockedByIdAndMeetingId(participantId, meetingId).orThrowIfMissing()
                participant.nickname = request.nickname
                if (request.home != null && result != null) participant.moveHome(request.home.label, result)
                ParticipantResponse.of(participant)
            },
        )
    }

    @Transactional
    fun delete(code: String, participantId: UUID, editToken: String?, ownerToken: String?) {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        val participant = participants.findByIdAndMeetingId(participantId, checkNotNull(meeting.id)).orThrowIfMissing()
        val allowed =
            tokens.matches(editToken, participant.editTokenHash) || tokens.matches(ownerToken, meeting.ownerTokenHash)
        if (!allowed) throw ApiException(ErrorCode.FORBIDDEN)
        if (participants.deleteRowById(participantId) == 0) throw ApiException(ErrorCode.PARTICIPANT_NOT_FOUND)
    }

    private fun calculateFor(meeting: Meeting, home: HomeRequest): LastTrainResult = lastTrain.calculate(
        LastTrainQuery(
            place = GeoPoint(meeting.placeLat, meeting.placeLng),
            home = GeoPoint(home.lat, home.lng),
            meetDate = meeting.meetDate,
            dayType = meeting.dayType,
        ),
    )

    private fun Participant?.orThrowIfMissing(): Participant =
        this ?: throw ApiException(ErrorCode.PARTICIPANT_NOT_FOUND)

    private fun Participant.moveHome(label: String, result: LastTrainResult) {
        homeLabel = label
        status = result.status
        deadlineAt = result.deadlineAt
        arriveAt = result.arriveAt
        hasEstimate = result.hasEstimate
        routeSummary = result.route
        otherOptions = result.otherOptions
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
