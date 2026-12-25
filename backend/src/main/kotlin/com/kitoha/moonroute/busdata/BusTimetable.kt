package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import java.time.LocalDate

data class BusTimetable(
    val baseDate: LocalDate,
    val routes: List<ListedBusRoute>,
    val stopsByDay: Map<DayType, Map<String, List<BusRouteStop>>>,
)
