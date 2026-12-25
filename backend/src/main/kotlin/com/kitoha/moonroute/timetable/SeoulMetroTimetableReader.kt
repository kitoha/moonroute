package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

class SeoulMetroTimetableReader(private val file: Path, private val baseDate: LocalDate) {
    private data class TrainKey(
        val line: MetroLine,
        val dayType: DayType,
        val direction: String,
        val trainNo: String,
        val express: Boolean,
    )

    fun read(): List<LineTimetable> {
        val stopsByTrain = LinkedHashMap<TrainKey, MutableList<ParsedStop>>()
        Files.newBufferedReader(file, Charset.forName("MS949")).use { reader ->
            val columns = CsvRow.parse(requireNotNull(reader.readLine()) { "빈 파일입니다: ${file.fileName}" })
            reader.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                val row = columns.zip(CsvRow.parse(line)).toMap()
                val stop = toStop(row) ?: return@forEach
                stopsByTrain.getOrPut(toKey(row)) { mutableListOf() } += stop
            }
        }
        return stopsByTrain.entries
            .groupBy({ it.key.line }, { toTrain(it.key, it.value) })
            .map { (line, trains) -> LineTimetable(line, SOURCE, baseDate, trains, emptyList()) }
    }

    private fun toKey(row: Map<String, String>) = TrainKey(
        line = requireNotNull(MetroLine.ofLabel("${row.getValue("호선")}호선")) { "모르는 호선: ${row["호선"]}" },
        dayType = dayTypes.getValue(row.getValue("주중주말")),
        direction = row.getValue("방향"),
        trainNo = row.getValue("열차코드"),
        express = row.getValue("급행여부") != "0",
    )

    private fun toStop(row: Map<String, String>): ParsedStop? {
        val arrival = parseClock(row.getValue("열차도착시간")).takeUnless { it == 0 }
        val departure = parseClock(row.getValue("열차출발시간")).takeUnless { it == 0 }
        if (arrival == null && departure == null) return null
        val plausibleArrival = arrival.takeUnless { arrival != null && departure != null && arrival > departure }
        return ParsedStop(StationNames.normalize(row.getValue("역사명")), plausibleArrival, departure)
    }

    private fun toTrain(key: TrainKey, stops: List<ParsedStop>) = ParsedTrain(
        trainNo = key.trainNo,
        dayTypes = setOf(key.dayType),
        express = key.express,
        stops = stops.sortedWith(compareBy({ it.lastSec }, { it.firstSec })),
    )

    private companion object {
        const val SOURCE = "서울교통공사 열차시각표"
        val dayTypes = mapOf("DAY" to DayType.WEEKDAY, "SAT" to DayType.SATURDAY, "END" to DayType.HOLIDAY)
    }
}
