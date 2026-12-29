package com.kitoha.moonroute.timetable

import java.nio.file.Path

class StationLocationReader(private val file: Path) {
    fun read(): List<StationLocation> {
        val listed = mutableListOf<StationLocation>()
        XlsxSheetReader(file).forEachRow { row ->
            val listedLine = linesByName[row.getOrElse(LINE_COLUMN) { "" }] ?: return@forEachRow
            val lat = row.getOrElse(LAT_COLUMN) { "" }.toDoubleOrNull() ?: return@forEachRow
            val lng = row.getOrElse(LNG_COLUMN) { "" }.toDoubleOrNull() ?: return@forEachRow
            val name = StationNames.onLine(listedLine, StationNames.normalize(row[NAME_COLUMN]))
            val isOffLine1 = listedLine == MetroLine.LINE_1 && name in gyeongwonStationsOffLine1
            val line = if (isOffLine1) MetroLine.GYEONGUI_JUNGANG else listedLine
            listed += StationLocation(line, name, lat, lng)
        }
        return (listed + borrowed(listed)).distinctBy { it.line to it.name }
    }

    private fun borrowed(listed: List<StationLocation>): List<StationLocation> =
        stationsLocatedByOtherLine.map { (line, name, sourceLine) ->
            listed.first { it.line == sourceLine && it.name == name }.copy(line = line)
        }

    private companion object {
        const val NAME_COLUMN = 1
        const val LINE_COLUMN = 3
        const val LAT_COLUMN = 9
        const val LNG_COLUMN = 10
        val gyeongwonStationsOffLine1 = setOf("서빙고", "옥수", "왕십리", "응봉", "이촌", "한남")
        val stationsLocatedByOtherLine =
            listOf(
                Triple(MetroLine.LINE_2, "까치산", MetroLine.LINE_5),
                Triple(MetroLine.GYEONGCHUN, "청량리", MetroLine.LINE_1),
                Triple(MetroLine.GYEONGCHUN, "회기", MetroLine.LINE_1),
                Triple(MetroLine.SUIN_BUNDANG, "청량리", MetroLine.LINE_1),
                Triple(MetroLine.GYEONGUI_JUNGANG, "용산", MetroLine.LINE_1),
            )
        val linesByName =
            mapOf(
                "1호선" to MetroLine.LINE_1,
                "경부선" to MetroLine.LINE_1,
                "경인선" to MetroLine.LINE_1,
                "경원선" to MetroLine.LINE_1,
                "장항선" to MetroLine.LINE_1,
                "2호선" to MetroLine.LINE_2,
                "3호선" to MetroLine.LINE_3,
                "일산선" to MetroLine.LINE_3,
                "4호선" to MetroLine.LINE_4,
                "안산과천선" to MetroLine.LINE_4,
                "진접선" to MetroLine.LINE_4,
                "5호선" to MetroLine.LINE_5,
                "6호선" to MetroLine.LINE_6,
                "7호선" to MetroLine.LINE_7,
                "도시철도 7호선" to MetroLine.LINE_7,
                "8호선" to MetroLine.LINE_8,
                "수도권 광역철도 8호선" to MetroLine.LINE_8,
                "서울 도시철도 9호선" to MetroLine.LINE_9,
                "수도권  도시철도 9호선" to MetroLine.LINE_9,
                "분당선" to MetroLine.SUIN_BUNDANG,
                "수인선" to MetroLine.SUIN_BUNDANG,
                "경춘선" to MetroLine.GYEONGCHUN,
                "서해선" to MetroLine.SEOHAE,
                "경강선" to MetroLine.GYEONGGANG,
                "신분당선" to MetroLine.SHINBUNDANG,
                "인천국제공항선" to MetroLine.AIRPORT,
                "인천지하철 1호선" to MetroLine.INCHEON_1,
                "김포도시철도" to MetroLine.GIMPO_GOLD,
                "수도권 경량도시철도 신림선" to MetroLine.SILLIM,
                "우이신설선" to MetroLine.UI_SINSEOL,
                "의정부" to MetroLine.UIJEONGBU,
                "경의중앙선" to MetroLine.GYEONGUI_JUNGANG,
                "인천지하철 2호선" to MetroLine.INCHEON_2,
                "에버라인" to MetroLine.EVERLINE,
            )
    }
}
