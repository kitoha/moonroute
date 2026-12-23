package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus
import org.springframework.stereotype.Component

@Component
class UnavailableLastTrainCalculator : LastTrainCalculator {
    override fun calculate(query: LastTrainQuery): LastTrainResult = LastTrainResult(
        status = ParticipantStatus.FAILED,
        deadlineAt = null,
        arriveAt = null,
        route = null,
        otherOptions = emptyList(),
        hasEstimate = false,
    )
}
