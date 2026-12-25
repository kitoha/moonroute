package com.kitoha.moonroute.busdata

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import tools.jackson.module.kotlin.jacksonMapperBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class BusRouteStopsTest {
    private val json = jacksonMapperBuilder().build()
    private val routes =
        ListedBusRoute.seoulRoutesIn(responseOf(busFixture("route-list"))).associateBy { it.name }

    @Test
    fun readsOnlySeoulRoutesFromList() {
        assertEquals(setOf("2016", "광진03", "146", "9401", "N13"), routes.keys)
        assertEquals(BusRouteType.VILLAGE, routes.getValue("광진03").type)
        assertEquals(8, routes.getValue("광진03").headwayMin)
        assertNull(routes.getValue("9401").headwayMin)
        assertEquals(listOf("N13"), routes.values.filterNot { it.hasStopTimes }.map { it.name })
    }

    @Test
    fun replacesUnreliableFirstTimeWithRouteLastDeparture() {
        assertEquals(sec(22, 27), recorded("2016").first().lastDepartureSec)
        assertEquals(sec(23, 0), recorded("광진03").first().lastDepartureSec)
    }

    @Test
    fun fillsBlankFirstTimeWithRouteLastDeparture() {
        assertEquals(sec(23, 10), recorded("146").first().lastDepartureSec)
        assertEquals(sec(23, 0), recorded("9401").first().lastDepartureSec)
    }

    @Test
    fun countsTimesAfterMidnightOnServiceDay() {
        assertEquals(sec(25, 43), recorded("2016").last().lastDepartureSec)
        assertEquals(sec(24, 0), recorded("광진03").last().lastDepartureSec)
    }

    @Test
    fun leavesOutPlacesWhereBusDoesNotStop() {
        assertEquals(listOf(1, 2, 3, 67, 69, 138), recorded("2016").map { it.seq })
        assertEquals(listOf(1, 2, 3, 23, 28, 65), recorded("9401").map { it.seq })
    }

    @ParameterizedTest
    @CsvSource("03:59, 100740", "24:00,", "23:60,", "':',", "' : ',", "'',")
    fun readsLastDepartureOfStop(text: String, expected: Int?) {
        val route = routes.getValue("2016")

        val stops = assertIs<BusRouteStops.Usable>(BusRouteStops.read(route, responseOf(body("22:00", text)))).stops

        assertEquals(expected, stops.last().lastDepartureSec)
    }

    @Test
    fun startsServiceDayAtFour() {
        val stops =
            assertIs<BusRouteStops.Usable>(
                BusRouteStops.read(routes.getValue("2016"), responseOf(body(":", "04:00"))),
            ).stops

        assertEquals(sec(4, 0), stops.last().lastDepartureSec)
    }

    @ParameterizedTest
    @CsvSource("20261224033000, 12600, 13200", "20261225033000, 99000, 99600")
    fun keepsDawnOnlyRouteOutOfNextNight(routeLast: String, expectedFirst: Int, expectedNext: Int) {
        val list =
            """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[{"busRouteId":"100000024","busRouteNm":"새벽A160",
            "routeType":"3","firstBusTm":"20261224033000","lastBusTm":"$routeLast"}]}}"""
        val route = ListedBusRoute.seoulRoutesIn(responseOf(list)).single()

        val stops = assertIs<BusRouteStops.Usable>(BusRouteStops.read(route, responseOf(body(":", "03:40")))).stops

        assertEquals(listOf<Int?>(expectedFirst, expectedNext), stops.map { it.lastDepartureSec })
    }

    @ParameterizedTest
    @CsvSource("20261223223000, 23:00, 81000", "20261224001000, 23:00,", "'', 23:00,", "2230, 23:00,")
    fun leavesFirstTimeEmptyWhenRouteTimeDoesNotFit(routeLast: String, next: String, expected: Int?) {
        val route = routes.getValue("2016").copy(lastDepartureFromOrigin = routeLast)

        val stops = assertIs<BusRouteStops.Usable>(
            BusRouteStops.read(route, responseOf(body(":", next, "23:30"))),
        ).stops

        assertEquals(expected, stops.first().lastDepartureSec)
    }

    @Test
    fun keepsRouteWhoseLastTimesAreOutOfOrder() {
        val stops =
            assertIs<BusRouteStops.Usable>(
                BusRouteStops.read(
                    routes.getValue("2016").copy(lastDepartureFromOrigin = "20261223231000"),
                    responseOf(body(":", "23:00", "22:50")),
                ),
            ).stops

        assertEquals(listOf<Int?>(sec(23, 10), sec(23, 0), sec(22, 50)), stops.map { it.lastDepartureSec })
    }

    @Test
    fun excludesRouteThatCannotBeTrusted() {
        assertExcluded("막차 시각이 12시간 이상 되돌아감", body("22:00", "03:59", "04:01"))
        assertExcluded("막차 시각이 없음", body(":", ":", ":"), routeLast = "")
        assertExcluded("탈 수 있는 정류장이 부족함", body("22:00"))
        assertExcluded("정류장 순서가 어긋남", body("22:00", "23:00").replace("\"seq\":\"2\"", "\"seq\":\"1\""))
        assertExcluded("읽을 수 없는 정류장이 있음", body("22:00", "23:00").replace("37.5", "0"))
        assertExcluded("정류장 정보가 없음", """{"msgHeader":{"headerCd":"4"},"msgBody":{"itemList":null}}""")
    }

    private fun recorded(name: String): List<BusRouteStop> {
        val route = routes.getValue(name)
        return assertIs<BusRouteStops.Usable>(
            BusRouteStops.read(route, responseOf(busFixture("route-stops-${route.id}"))),
        ).stops
    }

    private fun assertExcluded(reason: String, body: String, routeLast: String = "20261223220000") {
        val route = routes.getValue("2016").copy(lastDepartureFromOrigin = routeLast)
        assertEquals(BusRouteStops.Excluded(reason), BusRouteStops.read(route, responseOf(body)))
    }

    private fun body(vararg lastTimes: String): String {
        val items =
            lastTimes.withIndex().joinToString { (index, lastTime) ->
                """{"seq":"${index + 1}","station":"${100 + index}","arsId":"0100$index","stationNm":"정류장$index",
                "gpsX":"127.0","gpsY":"37.5","lastTm":"$lastTime"}"""
            }
        return """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[$items]}}"""
    }

    private fun responseOf(body: String) = checkNotNull(BusResponse.parse(json, body))

    private fun sec(hour: Int, minute: Int) = hour * 3_600 + minute * 60
}
