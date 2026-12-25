package com.kitoha.moonroute.timetable

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.nio.file.Path
import java.time.Clock
import java.time.LocalDate

data class TimetableFiles(
    val seoulMetro: Path,
    val seoulMetroBaseDate: LocalDate,
    val national: Path,
    val operators: Path,
    val stations: Path,
    val transfers: Path,
) {
    fun readTimetables(): List<LineTimetable> =
        SeoulMetroTimetableReader(seoulMetro, seoulMetroBaseDate).read().filter { it.line != MetroLine.LINE_9 } +
            NationalTimetableReader(national).read() +
            OperatorTimetableReader(operators).read()
}

data class LineLoadReport(
    val line: MetroLine,
    val trainCount: Int,
    val correctedCount: Int,
    val skippedCount: Int,
    val problems: List<String>,
) {
    val loaded: Boolean get() = problems.isEmpty()
}

@Service
class TimetableLoader(private val store: TimetableStore) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun load(files: TimetableFiles): List<LineLoadReport> {
        val locations = StationLocationReader(files.stations).read()
        val transfers = TransferPlanner.plan(locations, TransferWalkReader(files.transfers).read())
        val timetables = files.readTimetables()
        val validator = TimetableValidator(locations)
        store.saveStations(locations, transfers)
        log.info("역 {}개, 환승 {}개 저장", locations.size, transfers.size)

        val timetablesByLine = timetables.associateBy { it.line }
        return MetroLine.entries.filter { it.supported }.map { line ->
            val timetable = timetablesByLine[line]
            if (timetable == null) missing(line) else loadLine(ServiceScope.apply(timetable), validator)
        }
    }

    private fun loadLine(timetable: LineTimetable, validator: TimetableValidator): LineLoadReport {
        val problems = validator.problemsOf(timetable, store.activeTrainCount(timetable.line))
        if (problems.isEmpty()) store.activate(timetable, Clock.systemUTC())
        return LineLoadReport(
            timetable.line,
            timetable.trainCountByDay(),
            timetable.trains.count {
                it.corrected
            },
            timetable.skipped.size,
            problems,
        )
    }

    private fun missing(line: MetroLine) = LineLoadReport(line, 0, 0, 0, listOf("원본에 시간표가 없음"))
}
