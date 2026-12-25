package com.kitoha.moonroute.timetable

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class StationNamesTest {
    @Test
    fun removesParenthesesSpacesAndStationSuffix() {
        assertEquals("사우", StationNames.normalize("사우(김포시청)역"))
        assertEquals("서울", StationNames.normalize(" 서울역 "))
        assertEquals("역삼", StationNames.normalize("역삼"))
    }

    @Test
    fun distinguishesSuwonStationFromSuwonCityHall() {
        assertEquals("수원", StationNames.normalize("신수원"))
        assertEquals("수원시청", StationNames.normalize("수원시"))
    }

    @Test
    fun usesIsuOnLine7Only() {
        assertEquals("이수", StationNames.onLine(MetroLine.LINE_7, "총신대입구"))
        assertEquals("총신대입구", StationNames.onLine(MetroLine.LINE_4, "총신대입구"))
        assertEquals(StationNames.transferName("이수"), StationNames.transferName("총신대입구"))
    }
}
