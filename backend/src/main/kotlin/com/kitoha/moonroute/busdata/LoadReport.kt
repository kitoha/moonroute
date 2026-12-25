package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType

data class LoadReport(
    val loaded: Boolean,
    val problems: List<String>,
    val days: List<LoadedDay>,
    val nightRouteCount: Int,
)

data class LoadedDay(
    val dayType: DayType,
    val routeCount: Int,
    val missingRouteCount: Int,
    val stopsWithoutLastDeparture: Int,
    val excludedRoutes: List<ExcludedRoute>,
)

data class ExcludedRoute(val routeId: String, val name: String, val reason: String)
