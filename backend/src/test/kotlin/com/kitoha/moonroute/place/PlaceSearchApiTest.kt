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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlaceSearchApiTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: TimetableStore,
    @Autowired private val places: PlaceSearch,
    @Autowired private val busTimetables: BusTimetableStore,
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
        ) + (1..12).map { StationLocation(MetroLine.LINE_1, "가상$it", 37.0 + it, 127.0) },
        emptyList(),
    )

    @Test
    fun returnsOnePlacePerStationWithItsLines() {
        mockMvc.get("/api/places/search") { param("q", "강남역") }.andExpect {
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
    @ValueSource(strings = ["/api/places/search", "/api/places/search?q=", "/api/places/search?q=$FIFTY_ONE_LETTERS"])
    fun rejectsInvalidQuery(url: String) {
        mockMvc.get(url).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_REQUEST") }
        }
    }

    private companion object {
        const val FIFTY_ONE_LETTERS = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    }
}
