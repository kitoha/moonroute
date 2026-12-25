package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus
import java.time.Instant

data class LastTrainResult(
    val status: ParticipantStatus,
    val deadlineAt: Instant?,
    val arriveAt: Instant?,
    val route: RouteSummary?,
    val otherOptions: List<RouteOption>,
    val hasEstimate: Boolean,
)
