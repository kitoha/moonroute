package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import java.time.Instant

enum class CollectStop {
    COMPLETED,
    REQUESTED_LIMIT,
    TIME_BUDGET,
    DAILY_CAP,
    QUOTA_EXCEEDED,
    KEY_REJECTED,
    ROUTE_LIST_FAILED,
    SOME_ROUTES_FAILED,
    TOO_MANY_FAILURES,
    DAY_TYPE_CHANGED,
}

data class CollectReport(
    val dayType: DayType,
    val stoppedBy: CollectStop,
    val collectionStartedAt: Instant?,
    val receivedCount: Int,
    val remainingCount: Int?,
    val callsToday: Int,
    val failedRoutes: List<FailedRoute>,
)

data class FailedRoute(val routeId: String, val reason: String)
