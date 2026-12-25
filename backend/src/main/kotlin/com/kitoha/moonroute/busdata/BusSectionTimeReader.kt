package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.timetable.CsvRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val FIRST_HOUR = 20
private const val LAST_HOUR = 27
private const val HOURS_PER_DAY = 24

data class BusSectionTime(
    val routeId: String,
    val seq: Int,
    val fromStopId: Long,
    val toStopId: Long,
    val travelSecByHour: Map<Int, Int>,
)

data class BusSectionTimes(val baseDate: LocalDate, val sections: List<BusSectionTime>)

object BusSectionTimeReader {
    private const val DATE_COLUMN = "기준_날짜"
    private const val ROUTE_COLUMN = "노선_ID"
    private const val FROM_STOP_COLUMN = "출발_정류장_ID"
    private const val TO_STOP_COLUMN = "도착_정류장_ID"
    private const val FROM_SEQ_COLUMN = "출발_정류장_순서"
    private const val TO_SEQ_COLUMN = "도착_정류장_순서"

    private val hourColumns = (FIRST_HOUR..LAST_HOUR).associateWith { "운행시간_%02d시".format(it % HOURS_PER_DAY) }

    private data class SectionKey(val routeId: String, val seq: Int)

    private class Observations(val fromStopId: Long, val toStopId: Long) {
        var lastDate: LocalDate = LocalDate.MIN
        val secsByHour = sortedMapOf<Int, MutableList<Int>>()
    }

    fun read(lines: Sequence<String>, routeIds: Set<String>): BusSectionTimes {
        val rows = lines.iterator()
        require(rows.hasNext()) { "구간 운행시간 파일이 비어 있음" }
        val columns = CsvRow.parse(rows.next()).withIndex().associate { (index, name) -> name to index }
        val required =
            listOf(DATE_COLUMN, ROUTE_COLUMN, FROM_STOP_COLUMN, TO_STOP_COLUMN, FROM_SEQ_COLUMN, TO_SEQ_COLUMN) +
                hourColumns.values
        val missing = required - columns.keys
        require(missing.isEmpty()) { "구간 운행시간 파일에 없는 열: $missing" }

        val observed = HashMap<SectionKey, MutableMap<Pair<Long, Long>, Observations>>()
        var baseDate = LocalDate.MIN
        rows.forEachRemaining { line ->
            val cells = CsvRow.parse(line)
            fun cell(name: String) = cells[columns.getValue(name)]
            val routeId = cell(ROUTE_COLUMN)
            if (routeId !in routeIds) return@forEachRemaining
            val seq = cell(FROM_SEQ_COLUMN).toInt()
            if (cell(TO_SEQ_COLUMN).toInt() != seq + 1) return@forEachRemaining
            val date = LocalDate.parse(cell(DATE_COLUMN), DateTimeFormatter.BASIC_ISO_DATE)
            baseDate = maxOf(baseDate, date)
            val stops = cell(FROM_STOP_COLUMN).toLong() to cell(TO_STOP_COLUMN).toLong()
            val section =
                observed
                    .getOrPut(SectionKey(routeId, seq)) { HashMap(1) }
                    .getOrPut(stops) { Observations(stops.first, stops.second) }
            section.lastDate = maxOf(section.lastDate, date)
            hourColumns.forEach { (hour, column) ->
                val sec = cell(column).toDoubleOrNull()?.toInt() ?: 0
                if (sec > 0) section.secsByHour.getOrPut(hour) { mutableListOf() } += sec
            }
        }
        require(observed.isNotEmpty()) { "구간 운행시간 파일에 서울 노선이 없음" }
        return BusSectionTimes(baseDate, observed.mapNotNull { (key, byStops) -> sectionOf(key, byStops.values) })
    }

    private fun sectionOf(key: SectionKey, candidates: Collection<Observations>): BusSectionTime? {
        val latest = candidates.maxBy { it.lastDate }
        if (latest.secsByHour.isEmpty()) return null
        return BusSectionTime(
            key.routeId,
            key.seq,
            latest.fromStopId,
            latest.toStopId,
            latest.secsByHour.mapValues { (_, secs) -> secs.sorted()[secs.size / 2] },
        )
    }
}
