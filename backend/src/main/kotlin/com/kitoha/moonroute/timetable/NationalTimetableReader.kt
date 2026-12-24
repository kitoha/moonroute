package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import java.nio.file.Path
import java.time.LocalDate
import kotlin.math.roundToInt

class NationalTimetableReader(private val file: Path) {
    private data class TrainKey(
        val line: MetroLine,
        val trainNo: String,
        val origin: String,
        val terminal: String,
        val dayTypes: Set<DayType>,
        val express: Boolean,
    )

    private data class CompactStop(val code: String, val name: String)

    fun read(): List<LineTimetable> {
        val stopsByTrain = LinkedHashMap<TrainKey, MutableList<ParsedStop>>()
        val baseDates = mutableMapOf<MetroLine, LocalDate>()
        XlsxSheetReader(file).forEachRow { row ->
            val line = linesByName[row.getOrElse(LINE_COLUMN) { "" }] ?: return@forEachRow
            if (row[OPERATION_COLUMN] == AIRPORT_NONSTOP) return@forEachRow
            val baseDate = parseBaseDate(row[BASE_DATE_COLUMN])
            baseDates.merge(line, baseDate, ::maxOf)
            val stops = stopsByTrain.getOrPut(toKey(line, row)) { mutableListOf() }
            if (line in linesWithOneStopPerRow) stops += toSingleStop(row) else stops += toCompactStops(row)
        }
        return stopsByTrain.entries
            .groupBy { it.key.line }
            .map { (line, trains) -> toLineTimetable(line, baseDates.getValue(line), trains) }
    }

    private fun toLineTimetable(
        line: MetroLine,
        baseDate: LocalDate,
        trains: List<Map.Entry<TrainKey, List<ParsedStop>>>,
    ): LineTimetable {
        val stopsByTrain = trains.map { (key, stops) -> key to stops.onServiceDay() }
        val corrector = StopTimeCorrector.learnFrom(stopsByTrain.map { (_, stops) -> stops })
        val parsed = mutableListOf<ParsedTrain>()
        val skipped = mutableListOf<SkippedTrain>()
        stopsByTrain.forEach { (key, stops) ->
            val usable = corrector.correct(stops)
            if (usable == null) {
                skipped += SkippedTrain(key.trainNo, key.dayTypes, stops.filter { it.hasTime }.maxOf { it.lastSec })
            } else {
                parsed += ParsedTrain(key.trainNo, key.dayTypes, key.express, usable, corrected = usable != stops)
            }
        }
        return LineTimetable(line, SOURCE, baseDate, parsed, skipped)
    }

    private fun toKey(line: MetroLine, row: List<String>) = TrainKey(
        line = line,
        trainNo = row[TRAIN_NO_COLUMN],
        origin = row[ORIGIN_COLUMN],
        terminal = row[TERMINAL_COLUMN],
        dayTypes = parseDayTypes(row[DAY_COLUMN]),
        express = row[OPERATION_COLUMN] == "급행",
    )

    private fun toSingleStop(row: List<String>) = ParsedStop(
        stationName = StationNames.normalize(row[STATIONS_COLUMN]),
        arrivalSec = parseDayFraction(row[ARRIVAL_COLUMN]),
        departureSec = parseDayFraction(row[DEPARTURE_COLUMN]),
    )

    private fun toCompactStops(row: List<String>): List<ParsedStop> {
        val arrivals = parseCompactTimes(row[ARRIVAL_COLUMN])
        val departures = parseCompactTimes(row[DEPARTURE_COLUMN])
        return row[STATIONS_COLUMN]
            .split('+', ',', '/')
            .filter { '-' in it }
            .map { CompactStop(it.substringBefore('-').trim(), it.substringAfter('-')) }
            .map { ParsedStop(StationNames.normalize(it.name), arrivals[it.code], departures[it.code]) }
    }

    private fun parseCompactTimes(text: String): Map<String, Int?> = compactTimePattern
        .findAll(text)
        .associate { it.groupValues[1] to parseClock(it.groupValues[2]) }

    private fun parseDayFraction(text: String): Int? = text.toDoubleOrNull()?.let {
        (it * SECONDS_PER_DAY).roundToInt()
    }

    private fun parseDayTypes(text: String): Set<DayType> = when (text) {
        "평일" -> setOf(DayType.WEEKDAY)
        "토요일" -> setOf(DayType.SATURDAY)
        "공휴일" -> setOf(DayType.HOLIDAY)
        in weekendLabels -> setOf(DayType.SATURDAY, DayType.HOLIDAY)
        else -> error("모르는 요일 구분: $text")
    }

    private fun parseBaseDate(text: String): LocalDate =
        text.toLongOrNull()?.let(EXCEL_EPOCH::plusDays) ?: LocalDate.parse(text)

    private companion object {
        const val SOURCE = "전국도시철도운행정보표준데이터"
        const val AIRPORT_NONSTOP = "직통"
        const val TRAIN_NO_COLUMN = 0
        const val LINE_COLUMN = 2
        const val ORIGIN_COLUMN = 3
        const val TERMINAL_COLUMN = 4
        const val OPERATION_COLUMN = 5
        const val DAY_COLUMN = 6
        const val STATIONS_COLUMN = 7
        const val ARRIVAL_COLUMN = 8
        const val DEPARTURE_COLUMN = 9
        const val BASE_DATE_COLUMN = 12
        val EXCEL_EPOCH: LocalDate = LocalDate.of(1899, 12, 30)
        val compactTimePattern = Regex("(?:^|[+,/])\\s*([A-Z]?\\d+)[-+]([^+,/]*)")
        val weekendLabels = setOf("휴일", "토요일+휴일", "주말+공휴일", "토+공휴일", "토요일+일요일+공휴일")
        val linesByName =
            mapOf(
                "수인분당선" to MetroLine.SUIN_BUNDANG,
                "경춘선" to MetroLine.GYEONGCHUN,
                "서해선" to MetroLine.SEOHAE,
                "경강선" to MetroLine.GYEONGGANG,
                "신분당선" to MetroLine.SHINBUNDANG,
                "인천국제공항선" to MetroLine.AIRPORT,
                "인천지하철 1호선" to MetroLine.INCHEON_1,
                "김포골드라인" to MetroLine.GIMPO_GOLD,
                "수도권 경량도시철도 신림선" to MetroLine.SILLIM,
                "수도권 경량도시철도 우이신설선" to MetroLine.UI_SINSEOL,
                "의정부" to MetroLine.UIJEONGBU,
            )
        val linesWithOneStopPerRow =
            setOf(MetroLine.SUIN_BUNDANG, MetroLine.GYEONGCHUN, MetroLine.SEOHAE, MetroLine.GYEONGGANG)
    }
}
