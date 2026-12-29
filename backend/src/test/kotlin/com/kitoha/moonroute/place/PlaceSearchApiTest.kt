package com.kitoha.moonroute.place

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.busdata.BusRouteStop
import com.kitoha.moonroute.busdata.BusRouteType
import com.kitoha.moonroute.busdata.BusStopLocation
import com.kitoha.moonroute.busdata.BusTimetable
import com.kitoha.moonroute.busdata.BusTimetableStore
import com.kitoha.moonroute.busdata.ListedBusRoute
import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.timetable.MetroLine
import com.kitoha.moonroute.timetable.StationLocation
import com.kitoha.moonroute.timetable.TimetableStore
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.BadSqlGrammarException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension::class)
class PlaceSearchApiTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: TimetableStore,
    @Autowired private val places: PlaceSearch,
    @Autowired private val busTimetables: BusTimetableStore,
    @Autowired private val jdbc: JdbcClient,
) {
    @BeforeEach
    fun saveStations() = store.saveStations(
        listOf(
            StationLocation(MetroLine.LINE_2, "강남", 37.4979, 127.0276),
            StationLocation(MetroLine.SHINBUNDANG, "강남", 37.4968, 127.0282),
            StationLocation(MetroLine.LINE_7, "강남구청", 37.5171, 127.0413),
            StationLocation(MetroLine.LINE_5, "양평", 37.5256, 126.8862),
            StationLocation(MetroLine.GYEONGUI_JUNGANG, "양평", 37.4927, 127.4918),
            StationLocation(MetroLine.GYEONGUI_JUNGANG, "강매", 37.6128, 126.8436),
            StationLocation(MetroLine.LINE_3, "고속터미널", 37.5049, 127.0049),
            StationLocation(MetroLine.LINE_6, "디지털미디어시티", 37.5770, 126.8990),
            StationLocation(MetroLine.LINE_1, "서동탄", 37.1957, 127.0517),
        ) + (1..12).map { StationLocation(MetroLine.LINE_1, "가상$it", 37.0 + it, 127.0) },
        emptyList(),
    )

    @Test
    fun returnsOnePlacePerStationWithItsLines() {
        search("""{"query":"강남역"}""").andExpect {
            status { isOk() }
            jsonPath("$.places.length()") { value(2) }
            jsonPath("$.places[0].name") { value("강남역") }
            jsonPath("$.places[0].label") { value("강남역") }
            jsonPath("$.places[0].description") { value("2호선 · 신분당선") }
            jsonPath("$.places[0].lat") { value(37.4979) }
            jsonPath("$.places[1].name") { value("강남구청역") }
        }
    }

    @Test
    fun separatesSameNamedStationsFarApart() {
        assertEquals(listOf("5호선", "경의중앙선"), places.search("양평").map { it.description })
    }

    @Test
    fun findsUnsupportedStationsBecausePeopleLiveThere() {
        assertEquals(listOf("강매역"), places.search("강매").map { it.name })
    }

    @Test
    fun marksStationsThatOnlyHaveUnsupportedLines() {
        assertFalse(places.search("강매").single().supported)
        assertEquals(listOf(true, false), places.search("양평").map { it.supported })
    }

    @ParameterizedTest
    @CsvSource("고터,고속터미널역", "디엠시,디지털미디어시티역", "dmc,디지털미디어시티역")
    fun findsStationsByNickname(nickname: String, stationName: String) {
        assertEquals(listOf(stationName), places.search(nickname).map { it.name })
    }

    @Test
    fun tellsThatGtxStationIsNotSupported() {
        search("""{"query":"동탄역"}""").andExpect {
            jsonPath("$.places[0].name") { value("서동탄역") }
            jsonPath("$.unsupportedStations[0]") { value("동탄역") }
        }
        search("""{"query":"강남역"}""").andExpect {
            jsonPath("$.unsupportedStations.length()") { value(0) }
        }
    }

    @Test
    fun returnsAtMostTenPlacesAndNothingForUnknownNames() {
        assertEquals(10, places.search("가상").size)
        assertEquals(emptyList(), places.search("없는곳"))
        assertEquals(emptyList(), places.search("   "))
        assertEquals(emptyList(), places.search("%"))
    }

    @Test
    fun listsBusStopsAfterStationsWithRoutesOfBothSides() {
        saveBusRoutes(
            "163" to listOf(stop(1, "강남역사거리", 37.4980), stop(2, "평창동 주민센터", 37.6086)),
            "1711" to listOf(stop(1, "강남역사거리", 37.4980), stop(3, "평창동 주민센터", 37.6090)),
            "종로13" to listOf(stop(1, "강남역사거리", 37.4980), stop(4, "평창동 주민센터", 37.7000)),
        )

        assertEquals(listOf("강남역", "강남구청역", "강남역사거리"), places.search("강남").map { it.name })
        assertEquals("버스 정류장 · 163, 1711, 종로13", places.search("강남역사거리").single().description)
        assertEquals(
            listOf("버스 정류장 · 163, 1711", "버스 정류장 · 종로13"),
            places.search("평창동주민").map { it.description },
        )
    }

    @Test
    fun shortensLongRouteListAndIgnoresRetiredStops() {
        saveBusRoutes("1" to listOf(stop(9, "없어진정류장", 37.5), stop(8, "종점", 37.6)))
        val routes = (1..5).map { "10$it" to listOf(stop(5, "후암동", 37.549), stop(6, "종점", 37.6)) }
        saveBusRoutes(*routes.toTypedArray())

        assertEquals("버스 정류장 · 101, 102, 103 외 2개", places.search("후암동").single().description)
        assertEquals(emptyList(), places.search("없어진정류장"))
    }

    private fun saveBusRoutes(vararg stopsByRoute: Pair<String, List<BusRouteStop>>) = busTimetables.activate(
        BusTimetable(
            baseDate = LocalDate.of(2026, 12, 24),
            routes = stopsByRoute.map { (name) -> ListedBusRoute(name, name, BusRouteType.BRANCH, 10, "") },
            stopsByDay = mapOf(DayType.WEEKDAY to stopsByRoute.toMap()),
        ),
        Instant.EPOCH,
    )

    private fun stop(id: Long, name: String, lat: Double) =
        BusRouteStop(id.toInt(), BusStopLocation(id, "0$id", name, lat, 126.97), 82_800)

    @ParameterizedTest
    @ValueSource(
        strings = [
            "{}",
            """{"query":""}""",
            """{"query":"$FIFTY_ONE_LETTERS"}""",
            """{"query":"강남\u0000"}""",
            """{"query":"\u200B\u3164"}""",
            """{"query":"강\u202E남"}""",
        ],
    )
    fun rejectsInvalidQuery(body: String) {
        search(body).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_REQUEST") }
        }
    }

    @Test
    fun doesNotAcceptQueryInUrl() {
        mockMvc.get("/api/places/search?q=강남").andExpect { status { isMethodNotAllowed() } }
    }

    @Test
    fun logsNothingWhenSearchSucceedsOrFindsNothing(output: CapturedOutput) {
        places.search("강남")
        places.search("난곡로 12-3")

        assertFalse("강남" in output.all)
        assertFalse("난곡로" in output.all)
    }

    @Test
    fun logsQueryWithoutDigitsWhenSearchFails(output: CapturedOutput) {
        jdbc.sql("alter table station rename to station_moved").update()

        assertFailsWith<BadSqlGrammarException> { places.search("난곡로 12-3") }

        assertTrue("\"난곡로 ##-#\"" in output.all)
        assertFalse("12-3" in output.all)
    }

    private fun search(body: String) = mockMvc.post("/api/places/search") {
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private companion object {
        const val FIFTY_ONE_LETTERS = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    }
}
