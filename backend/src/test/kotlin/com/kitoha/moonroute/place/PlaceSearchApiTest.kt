package com.kitoha.moonroute.place

import com.kitoha.moonroute.TestcontainersConfiguration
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
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlaceSearchApiTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: TimetableStore,
    @Autowired private val stations: StationSearch,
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
        assertEquals(listOf("5호선", "경의중앙선"), stations.search("양평").map { it.description })
    }

    @Test
    fun findsUnsupportedStationsBecausePeopleLiveThere() {
        assertEquals(listOf("강매역"), stations.search("강매").map { it.name })
    }

    @Test
    fun returnsAtMostTenPlacesAndNothingForUnknownNames() {
        assertEquals(10, stations.search("가상").size)
        assertEquals(emptyList(), stations.search("없는곳"))
        assertEquals(emptyList(), stations.search("   "))
        assertEquals(emptyList(), stations.search("%"))
    }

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
