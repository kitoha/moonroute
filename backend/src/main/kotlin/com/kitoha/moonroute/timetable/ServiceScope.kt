package com.kitoha.moonroute.timetable

object ServiceScope {
    private const val CHEONGNYANGNI = "청량리"
    private const val GWANGWOON = "광운대"

    private val unservedStations =
        setOf(MetroLine.SUIN_BUNDANG to CHEONGNYANGNI, MetroLine.GYEONGCHUN to GWANGWOON)

    fun isServed(line: MetroLine, stationName: String): Boolean =
        line.supported && (line to stationName) !in unservedStations

    fun apply(timetable: LineTimetable): LineTimetable {
        val served =
            timetable.trains
                .filterNot { timetable.line == MetroLine.GYEONGCHUN && it.touchesAtEnd(GWANGWOON) }
                .map { train -> train.copy(stops = train.stops.filter { isServed(timetable.line, it.stationName) }) }
                .filter { it.stops.size > 1 && it.stops.last().lastSec >= EVENING_START_SEC }
        return timetable.copy(
            trains = served,
            skipped = timetable.skipped.filter { it.latestSec >= EVENING_START_SEC },
        )
    }

    private fun ParsedTrain.touchesAtEnd(stationName: String) =
        stops.first().stationName == stationName || stops.last().stationName == stationName
}
