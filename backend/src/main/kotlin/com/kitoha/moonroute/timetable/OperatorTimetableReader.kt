package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readLines

class OperatorTimetableReader(private val directory: Path) {
    private data class OperatorFile(
        val path: Path,
        val line: MetroLine,
        val baseDate: LocalDate,
        val dayTypes: Set<DayType>,
    )

    fun read(): List<LineTimetable> = directory
        .listDirectoryEntries("*.csv")
        .sortedBy { it.name }
        .map(::describe)
        .groupBy { it.line }
        .map { (line, files) -> toLineTimetable(line, files) }

    private fun describe(path: Path): OperatorFile {
        val match = requireNotNull(fileNamePattern.matchEntire(path.name)) { "모르는 파일 이름: ${path.name}" }
        val (line, baseDate, days) = match.destructured
        return OperatorFile(
            path = path,
            line = MetroLine.valueOf(line),
            baseDate = LocalDate.parse(baseDate, DateTimeFormatter.BASIC_ISO_DATE),
            dayTypes = dayTypesByLabel.getValue(days),
        )
    }

    private fun toLineTimetable(line: MetroLine, files: List<OperatorFile>): LineTimetable {
        val baseDates = files.map { it.baseDate }.distinct()
        require(baseDates.size == 1) { "${line.label} 시각표의 기준일이 서로 다름: $baseDates" }
        val trains = files.flatMap(::readTrains)
        val corrector = StopTimeCorrector.learnFrom(trains.map { it.stops })
        val parsed = mutableListOf<ParsedTrain>()
        val skipped = mutableListOf<SkippedTrain>()
        trains.forEach { train ->
            val usable = corrector.correct(train.stops)
            if (usable == null) {
                skipped +=
                    SkippedTrain(train.trainNo, train.dayTypes, train.stops.filter { it.hasTime }.maxOf { it.lastSec })
            } else {
                parsed += train.copy(stops = usable, corrected = usable != train.stops)
            }
        }
        return LineTimetable(line, SOURCE, baseDates.single(), parsed, skipped)
    }

    private fun readTrains(file: OperatorFile): List<ParsedTrain> {
        val rows =
            file.path
                .readLines(Charset.forName("MS949"))
                .filter { it.isNotBlank() }
                .map(CsvRow::parse)
        val stationNames = rows.first().drop(DESCRIPTION_COLUMNS).map(StationNames::normalize)
        return rows.drop(1).map { row ->
            ParsedTrain(
                trainNo = row[TRAIN_NO_COLUMN],
                dayTypes = file.dayTypes,
                express = false,
                stops =
                toStops(
                    stationNames,
                    row.drop(DESCRIPTION_COLUMNS),
                    StationNames.normalize(row[TERMINAL_COLUMN]),
                ),
            )
        }
    }

    private fun toStops(stationNames: List<String>, times: List<String>, terminalName: String): List<ParsedStop> {
        val stops =
            stationNames
                .zip(times)
                .mapNotNull { (name, time) -> parseClock(time)?.let { ParsedStop(name, null, it) } }
                .onServiceDay()
        val last = stops.last()
        return if (last.stationName == terminalName) {
            stops.dropLast(1) + ParsedStop(terminalName, last.departureSec, null)
        } else {
            stops + ParsedStop(terminalName, null, null)
        }
    }

    private companion object {
        const val SOURCE = "운영사 열차시각표"
        const val TERMINAL_COLUMN = 1
        const val TRAIN_NO_COLUMN = 2
        const val DESCRIPTION_COLUMNS = 3
        val fileNamePattern = Regex("([A-Z0-9_]+)_(\\d{8})_(weekday|weekend)_(?:up|down)\\.csv")
        val dayTypesByLabel =
            mapOf(
                "weekday" to setOf(DayType.WEEKDAY),
                "weekend" to setOf(DayType.SATURDAY, DayType.HOLIDAY),
            )
    }
}
