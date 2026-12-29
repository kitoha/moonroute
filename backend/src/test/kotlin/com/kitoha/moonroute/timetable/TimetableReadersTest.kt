package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDate
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
                    compact("U1", "김포골드라인", "토+공휴일", "001-고촌+002-풍무", "001-23:50/002-24:01"),
                    compact("U2", "김포골드라인", "토+공휴일", "001-고촌+002-풍무", "001-23:58/002-:"),
                    compact("A1", "인천국제공항선", "평일", "001-서울+002-공덕", "001-22:00/002-22:05", "직통"),
                ),
            )

        val lines = NationalTimetableReader(file).read().associateBy { it.line }

        assertEquals(setOf(MetroLine.SUIN_BUNDANG, MetroLine.GIMPO_GOLD), lines.keys)
        val bundang = lines.getValue(MetroLine.SUIN_BUNDANG)
        assertEquals(LocalDate.of(2026, 9, 1), bundang.baseDate)
        assertEquals(listOf("서현", "수원"), bundang.trains.single().stops.map { it.stationName })
        assertEquals(864 + SECONDS_PER_DAY, bundang.trains.single().stops.last().arrivalSec)
        val gimpo = lines.getValue(MetroLine.GIMPO_GOLD)
        assertEquals(setOf(DayType.SATURDAY, DayType.HOLIDAY), gimpo.trains.first().dayTypes)
        assertEquals(listOf(false, true), gimpo.trains.map { it.corrected })
        assertEquals(clock("24:09"), gimpo.trains.last().stops.last().arrivalSec)
    }

    @Test
    fun readsOperatorTrainsWithTerminalArrival() {
        directory.resolve("SHINBUNDANG_20261106_weekend_down.csv").writeText(
            """
            시발역,종착역,열차번호,신사,논현,신논현
            신사,신논현,D001,23:58,24:00,24:01
            신사,논현,D002,00:10,00:11,
            논현,신논현,D003,,00:20:30,00:22:00
            """.trimIndent(),
            Charset.forName("MS949"),
        )

        val line = OperatorTimetableReader(directory).read().single()

        assertEquals(MetroLine.SHINBUNDANG, line.line)
        assertEquals(LocalDate.of(2026, 11, 6), line.baseDate)
        assertTrue(line.trains.all { it.dayTypes == setOf(DayType.SATURDAY, DayType.HOLIDAY) })
        assertEquals(
            listOf(stop("신사", "23:58"), stop("논현", "24:00"), stop("신논현", null, "24:01")),
            line.trains[0].stops,
        )
        assertEquals(listOf(stop("신사", "24:10"), stop("논현", null, "24:11")), line.trains[1].stops)
        assertEquals(listOf("논현", "신논현"), line.trains[2].stops.map { it.stationName })
    }

    @Test
    fun estimatesOperatorTerminalArrivalWhenOnlyTerminalNameIsKnown() {
        directory.resolve("INCHEON_1_20250412_weekday_up.csv").writeText(
            """
            시발역,종착역,열차번호,임학,박촌,귤현,계양,아라
            임학,아라,1308,23:50:00,23:52:00,23:54:00,23:57:00,24:03:00
            임학,계양,1310,00:18:00,00:20:00,00:22:00,,
            """.trimIndent(),
            Charset.forName("MS949"),
        )

        val trains = OperatorTimetableReader(directory).read().single().trains

        assertEquals(listOf(false, true), trains.map { it.corrected })
        assertEquals(stop("귤현", "24:22"), trains[1].stops[2])
        assertEquals(stop("계양", null, "24:25"), trains[1].stops[3])
    }

    @Test
    fun rejectsOperatorFilesWithUnknownNameOrMixedBaseDates() {
        val header = "시발역,종착역,열차번호,신사,논현"
        val unknown = directory.resolve("shinbundang.csv").apply { writeText(header, Charset.forName("MS949")) }
        assertFailsWith<IllegalArgumentException> { OperatorTimetableReader(directory).read() }

        unknown.deleteExisting()
        directory.resolve("SHINBUNDANG_20261106_weekday_up.csv").writeText(header, Charset.forName("MS949"))
        directory.resolve("SHINBUNDANG_20260601_weekend_up.csv").writeText(header, Charset.forName("MS949"))
        assertFailsWith<IllegalArgumentException> { OperatorTimetableReader(directory).read() }
    }

    @Test
    fun takesLine9FromNationalDataAndOperatorLinesFromOperatorFiles() {
        val seoulMetro = directory.resolve("seoul.txt")
        seoulMetro.writeText(
            """
            "고유번호","호선","역사코드","역사명","주중주말","방향","급행여부","열차코드","열차도착시간","열차출발시간","출발역","도착역"
            1,"2","0222",강남,DAY,IN,"0",2001,"24:12:30","24:13:00",성수,삼성
            2,"9","0925",신논현,END,UP,"0",9001,"23:13:30","23:14:00",중앙보훈병원,개화
            """.trimIndent(),
            Charset.forName("MS949"),
        )
        val national =
            writeXlsx(
                directory.resolve("national.xlsx"),
                listOf(
                    compact("C9001", "서울 도시철도 9호선", "휴일", "4125-신논현+4124-사평", "4125-23:07+4124-23:09"),
                    compact("B001", "신분당선", "평일", "D04-신사+D05-논현", "D04-23:00+D05-23:02"),
                    compact("U001", "의정부", "평일", "001-발곡+002-회룡", "001-23:00+002-23:02"),
                    compact("I001", "인천지하철 1호선", "평일", "I110-계양+I111-귤현", "I110-23:00+I111-23:02"),
                ),
            )
        directory.resolve("SHINBUNDANG_20261106_weekday_down.csv").writeText(
            "시발역,종착역,열차번호,신사,논현\n신사,논현,D001,23:58,24:00",
            Charset.forName("MS949"),
        )

        val timetables =
            TimetableFiles(
                seoulMetro = seoulMetro,
                seoulMetroBaseDate = LocalDate.of(2026, 9, 1),
                national = national,
                operators = directory,
                stations = directory,
                transfers = directory,
            ).readTimetables()

        assertEquals(
            listOf(MetroLine.LINE_2, MetroLine.LINE_9, MetroLine.SHINBUNDANG),
            timetables.map { it.line },
        )
        val line9 = timetables[1].trains.single()
        assertEquals(setOf(DayType.SATURDAY, DayType.HOLIDAY), line9.dayTypes)
        assertEquals(clock("23:07"), line9.stops.first().departureSec)
        assertEquals("D001", timetables[2].trains.single().trainNo)
    }

    @Test
    fun readsStationLocationsAndMovesGyeongwonStationsOutsideLine1() {
        val file =
            writeXlsx(
                directory.resolve("stations.xlsx"),
                listOf(
                    station("까치산", "5호선"),
                    station("청량리", "경원선"),
                    station("회기", "경원선"),
                    station("옥수", "경원선"),
                    station("용산", "경원선"),
                    station("총신대입구(이수)", "7호선"),
                    station("해운대", "부산 2호선"),
                ),
            )

        val names = StationLocationReader(file).read().map { it.line to it.name }

        assertTrue(MetroLine.LINE_2 to "까치산" in names)
        assertTrue(MetroLine.GYEONGCHUN to "청량리" in names)
        assertTrue(MetroLine.LINE_7 to "이수" in names)
        assertFalse(MetroLine.LINE_1 to "옥수" in names)
        assertTrue(MetroLine.GYEONGUI_JUNGANG to "옥수" in names)
        assertTrue(MetroLine.GYEONGUI_JUNGANG to "용산" in names)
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
