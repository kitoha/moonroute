package com.kitoha.moonroute.timetable

import java.nio.file.Files
import java.nio.file.Path

class TransferWalkReader(private val file: Path) {
    fun read(): List<TransferWalk> = Files.readAllLines(file).drop(1).filter { it.isNotBlank() }.mapNotNull { line ->
        val (_, fromLine, stationName, toLine, _, duration) = CsvRow.parse(line)
        val from = requireNotNull(MetroLine.ofLabel("${fromLine}호선")) { "모르는 호선: $fromLine" }
        val to = linesByAlias[toLine] ?: MetroLine.ofLabel(toLine)
        if (to == null) {
            require(toLine in linesOutsideService) { "모르는 환승 노선: $toLine" }
            return@mapNotNull null
        }
        val (minutes, seconds) = duration.split(':').map { it.toInt() }
        TransferWalk(from, to, StationNames.normalize(stationName), minutes * 60 + seconds)
    }

    private operator fun <T> List<T>.component6(): T = get(5)

    private companion object {
        val linesByAlias = mapOf("국철" to MetroLine.SUIN_BUNDANG, "경원선" to MetroLine.LINE_1)
        val linesOutsideService = setOf("GTX-A")
    }
}
