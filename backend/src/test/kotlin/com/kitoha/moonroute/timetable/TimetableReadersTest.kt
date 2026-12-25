package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDate
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimetableReadersTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun readsSeoulMetroTrainsInTravelOrder() {
        val file = directory.resolve("seoul.csv")
        file.writeText(
            """
            "고유번호","호선","역사코드","역사명","주중주말","방향","급행여부","열차코드","열차도착시간","열차출발시간","출발역","도착역"
            1,"2","0222",강남,DAY,IN,"0",2001,"24:12:30","24:13:00",성수,삼성
            2,"2","0221",역삼,DAY,IN,"0",2001,"24:14:40","24:14:00",성수,삼성
            3,"2","0220",선릉,DAY,IN,"0",2001,"24:16:00","00:00:00",성수,삼성
            4,"2","0222",강남,END,IN,"0",2001,"23:12:30","23:13:00",성수,삼성
            """.trimIndent(),
            Charset.forName("MS949"),
        )

        val line = SeoulMetroTimetableReader(file, LocalDate.of(2026, 9, 1)).read().single()

        assertEquals(MetroLine.LINE_2, line.line)
        assertEquals(listOf(setOf(DayType.WEEKDAY), setOf(DayType.HOLIDAY)), line.trains.map { it.dayTypes })
        val stops = line.trains.first().stops
        assertEquals(listOf("강남", "역삼", "선릉"), stops.map { it.stationName })
        assertEquals(clock("24:13"), stops[0].departureSec)
        assertNull(stops[1].arrivalSec)
        assertNull(stops[2].departureSec)
    }

    @Test
    fun readsNationalTimetableInBothLayouts() {
        val file =
            writeXlsx(
                directory.resolve("national.xlsx"),
                listOf(
                    oneStop("K1", "서현", "0.98", "0.981"),
                    oneStop("K1", "신수원", "0.01", ""),
                    compact("U1", "의정부", "토+공휴일", "001-발곡+002-회룡", "001-23:50/002-24:01"),
                    compact("U2", "의정부", "토+공휴일", "001-발곡+002-회룡", "001-23:58/002-:"),
                    compact("A1", "인천국제공항선", "평일", "001-서울+002-공덕", "001-22:00/002-22:05", "직통"),
                ),
            )

        val lines = NationalTimetableReader(file).read().associateBy { it.line }

        assertEquals(setOf(MetroLine.SUIN_BUNDANG, MetroLine.UIJEONGBU), lines.keys)
        val bundang = lines.getValue(MetroLine.SUIN_BUNDANG)
        assertEquals(LocalDate.of(2026, 9, 1), bundang.baseDate)
        assertEquals(listOf("서현", "수원"), bundang.trains.single().stops.map { it.stationName })
        assertEquals(864 + SECONDS_PER_DAY, bundang.trains.single().stops.last().arrivalSec)
        val uijeongbu = lines.getValue(MetroLine.UIJEONGBU)
        assertEquals(setOf(DayType.SATURDAY, DayType.HOLIDAY), uijeongbu.trains.first().dayTypes)
        assertEquals(listOf(false, true), uijeongbu.trains.map { it.corrected })
        assertEquals(clock("24:09"), uijeongbu.trains.last().stops.last().arrivalSec)
    }

    @Test
    fun readsStationLocationsAndSkipsGyeongwonStationsOutsideLine1() {
        val file =
            writeXlsx(
                directory.resolve("stations.xlsx"),
                listOf(
                    station("까치산", "5호선"),
                    station("청량리", "경원선"),
                    station("회기", "경원선"),
                    station("옥수", "경원선"),
                    station("총신대입구(이수)", "7호선"),
                    station("해운대", "부산 2호선"),
                ),
            )

        val names = StationLocationReader(file).read().map { it.line to it.name }

        assertTrue(MetroLine.LINE_2 to "까치산" in names)
        assertTrue(MetroLine.GYEONGCHUN to "청량리" in names)
        assertTrue(MetroLine.LINE_7 to "이수" in names)
        assertFalse(MetroLine.LINE_1 to "옥수" in names)
        assertFalse(names.any { it.second == "해운대" })
    }

    @Test
    fun readsTransferWalksAndIgnoresGtx() {
        val file = directory.resolve("transfer.csv")
        file.writeText(
            """
            연번,호선,환승역명,환승노선,환승거리(m),환승소요시간
            1,2,강남,신분당선,150,02:05
            2,2,왕십리,국철,100,01:23
            3,3,연신내,GTX-A,200,03:00
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                TransferWalk(MetroLine.LINE_2, MetroLine.SHINBUNDANG, "강남", 125),
                TransferWalk(MetroLine.LINE_2, MetroLine.SUIN_BUNDANG, "왕십리", 83),
            ),
            TransferWalkReader(file).read(),
        )
    }

    private fun oneStop(trainNo: String, station: String, arrival: String, departure: String) = listOf(
        trainNo, "", "수인분당선", "왕십리", "수원", "일반", "평일", station, arrival, departure, "", "", "2026-09-01",
    )

    private fun compact(
        trainNo: String,
        line: String,
        days: String,
        stations: String,
        departures: String,
        operation: String = "일반",
    ) = listOf(trainNo, "", line, "가", "나", operation, days, stations, "", departures, "", "", "2026-09-01")

    private fun station(name: String, line: String) = listOf("1", name, "", line, "", "", "", "", "", "37.5", "127.0")
}
