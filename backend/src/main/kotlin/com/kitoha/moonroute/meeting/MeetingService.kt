package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import org.hibernate.exception.ConstraintViolationException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

private const val MAX_CODE_ATTEMPTS = 5
private const val CODE_UNIQUE_CONSTRAINT = "meeting_code_key"

@Service
class MeetingService(
    private val meetings: MeetingRepository,
    private val participants: ParticipantRepository,
    private val dayTypes: DayTypeResolver,
    private val linkCodes: LinkCodeGenerator,
    private val tokens: AccessTokens,
    private val dailyLimit: DailyMeetingLimit,
    private val lastTrain: TimeLimitedLastTrain,
    private val clock: Clock,
    transactionManager: PlatformTransactionManager,
) {
    private val newTransaction =
        TransactionTemplate(transactionManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }

    fun create(request: CreateMeetingRequest): CreateMeetingResponse {
        requireSelectableDate(request.meetDate)
        val dayType = dayTypes.resolve(request.meetDate)
        val ownerToken = tokens.issue()
        val ownerTokenHash = tokens.hash(ownerToken)
        repeat(MAX_CODE_ATTEMPTS) {
            val meeting =
                Meeting(
                    code = linkCodes.generate(),
                    title = request.title,
                    placeName = request.place.name,
                    placeLat = request.place.lat,
                    placeLng = request.place.lng,
                    meetDate = request.meetDate,
                    dayType = dayType,
                    ownerTokenHash = ownerTokenHash,
                )
            if (saveUnlessCodeTaken(meeting)) return CreateMeetingResponse(meeting.code, ownerToken)
        }
        error("Could not find an unused link code in $MAX_CODE_ATTEMPTS attempts")
    }

    @Transactional(readOnly = true)
    fun find(code: String): MeetingResponse {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        val meetingId = checkNotNull(meeting.id)
        return MeetingResponse.of(meeting, participants.findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(meetingId))
    }

    fun loadTimetable(code: String) {
        val meeting = meetings.findByLinkCode(code).orThrowUnlessOpen(clock.instant())
        lastTrain.loadTimetable(meeting.meetDate, meeting.dayType)
    }

    @Transactional
    fun update(code: String, ownerToken: String?, request: UpdateMeetingRequest): MeetingResponse {
        val meeting = lockOwned(code, ownerToken)
        val entered = participants.findAllByMeetingIdOrderByDeadlineAtAscCreatedAtAsc(checkNotNull(meeting.id))
        val newDate = request.meetDate?.takeIf { it != meeting.meetDate }
        if (entered.isNotEmpty() && (request.place != null || newDate != null)) {
            throw ApiException(ErrorCode.MEETING_HAS_PARTICIPANTS)
        }
        meeting.title = request.title
        request.place?.let {
            meeting.placeName = it.name
            meeting.placeLat = it.lat
            meeting.placeLng = it.lng
        }
        newDate?.let {
            requireSelectableDate(it)
            meeting.moveTo(it, dayTypes.resolve(it))
        }
        return MeetingResponse.of(meeting, entered)
    }

    @Transactional
    fun delete(code: String, ownerToken: String?) {
        val meeting = lockOwned(code, ownerToken)
        participants.deleteRowsByMeetingId(checkNotNull(meeting.id))
        meetings.delete(meeting)
    }

    private fun lockOwned(code: String, ownerToken: String?): Meeting {
        val meeting = (
            if (isLinkCode(
                    code,
                )
            ) {
                meetings.findLockedByCode(code)
            } else {
                null
            }
            ).orThrowUnlessOpen(clock.instant())
        if (!tokens.matches(ownerToken, meeting.ownerTokenHash)) throw ApiException(ErrorCode.FORBIDDEN)
        return meeting
    }

    private fun requireSelectableDate(meetDate: LocalDate) {
        val today = LocalDate.now(clock.withZone(SEOUL))
        if (meetDate !in today.minusDays(1)..today.plusYears(1)) throw ApiException(ErrorCode.INVALID_REQUEST)
    }

    private fun saveUnlessCodeTaken(meeting: Meeting): Boolean = try {
        newTransaction.executeWithoutResult {
            dailyLimit.countOrReject()
            meetings.saveAndFlush(meeting)
        }
        true
    } catch (exception: DataIntegrityViolationException) {
        if (!exception.isCodeTaken()) throw exception
        false
    }

    private fun DataIntegrityViolationException.isCodeTaken(): Boolean =
        (cause as? ConstraintViolationException)?.constraintName == CODE_UNIQUE_CONSTRAINT
}

internal fun MeetingRepository.findByLinkCode(code: String): Meeting? = if (isLinkCode(code)) findByCode(code) else null

internal fun Meeting?.orThrowUnlessOpen(now: Instant): Meeting = when {
    this == null -> throw ApiException(ErrorCode.MEETING_NOT_FOUND)
    isExpiredAt(now) -> throw ApiException(ErrorCode.MEETING_EXPIRED)
    else -> this
}
