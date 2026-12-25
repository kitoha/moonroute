package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType

class TimetableValidator(locations: List<StationLocation>) {
    private val locationsByLine =
        locations.groupBy { it.line }.mapValues { (_, stations) -> stations.associateBy { it.name } }

    fun problemsOf(timetable: LineTimetable, previousTrainCount: Int?): List<String> = unknownStations(timetable) +
        unorderedTrains(timetable) +
        duplicatedTrains(timetable) +
        stationsWithoutEveningTrain(timetable) +
        implausibleSpeeds(timetable) +
        tooManySkipped(timetable) +
        shrunkSincePrevious(timetable, previousTrainCount)

    private fun unknownStations(timetable: LineTimetable): List<String> =
        timetable.stationNames().filter { it !in stationsOf(timetable) }.map { "좌표를 모르는 역: $it" }

    private fun unorderedTrains(timetable: LineTimetable): List<String> =
        timetable.trains.filterNot { it.stops.runsForward() }.map { "시각 순서가 어긋난 열차: ${it.trainNo}" }

    private fun duplicatedTrains(timetable: LineTimetable): List<String> = timetable.trains
        .flatMap { train -> train.dayTypes.map { it to train } }
        .groupBy { (dayType, train) -> Triple(dayType, train.trainNo, train.stops) }
        .filterValues { it.size > 1 }
        .keys
        .map { (dayType, trainNo) -> "중복된 열차: $trainNo ($dayType)" }

    private fun stationsWithoutEveningTrain(timetable: LineTimetable): List<String> =
        DayType.entries.flatMap { dayType ->
            val served =
                timetable.trains
                    .filter { dayType in it.dayTypes }
                    .flatMap { train -> train.stops.filter { it.lastSec >= EVENING_START_SEC } }
                    .map { it.stationName }
                    .toSet()
            stationsOf(timetable)
                .keys
                .filter { ServiceScope.isServed(timetable.line, it) }
                .filterNot { it in served }
                .map { "20시 이후 열차가 없는 역: $it ($dayType)" }
        }

    private fun implausibleSpeeds(timetable: LineTimetable): List<String> {
        val stations = stationsOf(timetable)
        return timetable.trains
            .flatMap { it.stops.zipWithNext() }
            .mapNotNull { (from, to) ->
                val origin = stations[from.stationName] ?: return@mapNotNull null
                val target = stations[to.stationName] ?: return@mapNotNull null
                val seconds = maxOf(to.firstSec - from.lastSec, 0) + CLOCK_ROUNDING_SEC
                val metersPerSecond = origin.metersTo(target) / seconds
                "${from.stationName} → ${to.stationName}".takeIf { metersPerSecond > MAX_METERS_PER_SECOND }
            }.distinct()
            .map { "너무 빠른 구간: $it" }
    }

    private fun tooManySkipped(timetable: LineTimetable): List<String> {
        val total = timetable.trains.size + timetable.skipped.size
        val allowed = total * MAX_SKIPPED_RATIO
        return if (timetable.skipped.size >
            allowed
        ) {
            listOf("제외한 열차가 너무 많음: ${timetable.skipped.size}/$total")
        } else {
            emptyList()
        }
    }

    private fun shrunkSincePrevious(timetable: LineTimetable, previousTrainCount: Int?): List<String> {
        val current = timetable.trainCountByDay()
        if (previousTrainCount == null || current >= previousTrainCount * MIN_REMAINING_RATIO) return emptyList()
        return listOf("이전 버전보다 열차가 크게 줄어듦: $previousTrainCount → $current")
    }

    private fun stationsOf(timetable: LineTimetable) = locationsByLine[timetable.line].orEmpty()

    private companion object {
        const val CLOCK_ROUNDING_SEC = 60
        const val MAX_METERS_PER_SECOND = 45.0
        const val MAX_SKIPPED_RATIO = 0.05
        const val MIN_REMAINING_RATIO = 0.8
    }
}

fun LineTimetable.stationNames(): Set<String> = trains.flatMap { it.stops }.map { it.stationName }.toSet()

fun LineTimetable.trainCountByDay(): Int = trains.sumOf { it.dayTypes.size }
