package com.kitoha.moonroute.lasttrain

import java.time.Instant

enum class LegType { SUBWAY, BUS }

data class RouteLeg(
    val type: LegType,
    val line: String,
    val from: String,
    val to: String,
    val departAt: Instant,
    val arriveAt: Instant,
)

data class RouteSummary(val legs: List<RouteLeg>, val remainingMeters: Int?)

enum class RouteOptionType { LAST_RESORT, LATER_BUS, NIGHT_BUS }

data class RouteOption(
    val type: RouteOptionType,
    val deadlineAt: Instant,
    val arriveAt: Instant,
    val legs: List<RouteLeg>,
)
