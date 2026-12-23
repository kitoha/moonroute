package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import java.time.LocalDate

data class ParsedStop(val stationName: String, val arrivalSec: Int?, val departureSec: Int?) {
    val hasTime: Boolean get() = arrivalSec != null || departureSec != null
    val firstSec: Int get() = requireNotNull(arrivalSec ?: departureSec)
    val lastSec: Int get() = requireNotNull(departureSec ?: arrivalSec)
}

data class ParsedTrain(
    val trainNo: String,
    val dayTypes: Set<DayType>,
    val express: Boolean,
    val stops: List<ParsedStop>,
    val corrected: Boolean = false,
)

data class SkippedTrain(val trainNo: String, val dayTypes: Set<DayType>, val latestSec: Int)

data class LineTimetable(
    val line: MetroLine,
    val source: String,
    val baseDate: LocalDate,
    val trains: List<ParsedTrain>,
    val skipped: List<SkippedTrain>,
)

data class StationLocation(val line: MetroLine, val name: String, val lat: Double, val lng: Double)

data class TransferWalk(val fromLine: MetroLine, val toLine: MetroLine, val stationName: String, val walkSec: Int)
