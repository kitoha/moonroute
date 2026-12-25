package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import java.nio.file.Path
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.outputStream

fun writeXlsx(file: Path, rows: List<List<String>>): Path {
    val body =
        rows.joinToString("") { row ->
            row
                .mapIndexed { index, value -> "<c r=\"${'A' + index}1\" t=\"inlineStr\"><is><t>$value</t></is></c>" }
                .joinToString("", "<row>", "</row>")
        }
    ZipOutputStream(file.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
        zip.write("<worksheet><sheetData>$body</sheetData></worksheet>".toByteArray())
        zip.closeEntry()
    }
    return file
}

fun clock(text: String): Int = requireNotNull(parseClock(text))

fun stop(name: String, departure: String?, arrival: String? = null) =
    ParsedStop(name, arrival?.let(::clock), departure?.let(::clock))

fun train(trainNo: String, vararg stops: ParsedStop, dayTypes: Set<DayType> = DayType.entries.toSet()) =
    ParsedTrain(trainNo, dayTypes, express = false, stops = stops.toList())

fun timetable(line: MetroLine, vararg trains: ParsedTrain, skipped: List<SkippedTrain> = emptyList()) =
    LineTimetable(line, "테스트", LocalDate.of(2026, 9, 1), trains.toList(), skipped)
