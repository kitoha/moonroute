package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class JourneyPlannerTest {
    private class City {
        private val stations = mutableListOf<RailStation>()
        private val transfers = mutableListOf<StationTransfer>()
        private val trains = mutableListOf<List<TrainStop>>()
        private val rules = PlannerRules(leaveBufferSec = 0)

        fun station(line: String, name: String, km: Double, supported: Boolean = true) {
            stations += RailStation(stations.size + 1L, line, name, pointAt(km), supported)
        }

        fun transfer(name: String, minutes: Int) {
            val sameNamed = stations.filter { it.name == name }
            sameNamed.forEach { from ->
                sameNamed.filter { it != from }.forEach { transfers += StationTransfer(from.id, it.id, minutes * 60) }
            }
        }

        fun train(line: String, vararg stops: Pair<String, String>) {
            trains +=
                stops.map { (name, time) ->
                    val station = stations.first { it.line == line && it.name == name }
                    TrainStop(station.id, null, seconds(time))
                }
        }

        fun plan(fromKm: Double, toKm: Double) = planner().plan(pointAt(fromKm), pointAt(toKm))

        fun route(journey: Journey?): List<String> {
            val planner = planner()
            return assertNotNull(journey).boarding.chain().map {
                "${planner.stationAt(it.first.from).name}→${planner.stationAt(it.last.to).name}"
            }
        }

        private fun planner() = JourneyPlanner(RailNetwork(stations, transfers, trains), rules)

        private fun pointAt(km: Double) = GeoPoint(37.0 + km / 111.195, 127.0)
    }

    private fun lineOf(vararg names: String) = City().apply {
        names.forEachIndexed { index, name -> station("1", name, index * 10.0) }
    }

    @Test
    fun ignoresTrainThatStopsShortOfHome() {
        val city = lineOf("모임", "중간", "집")
        city.train("1", "모임" to "23:00", "중간" to "23:10", "집" to "23:20")
        city.train("1", "모임" to "23:50", "중간" to "24:00")

        val plan = city.plan(0.0, 20.0)

        assertEquals(ParticipantStatus.DONE, plan.status)
        assertEquals(seconds("23:00"), plan.recommended?.leaveBySec)
        assertNull(plan.lastResort)
    }

    @Test
    fun ridesCircleLineThroughTheSameStationTwice() {
        val city = lineOf("모임", "성수", "집")
        city.train("1", "성수" to "23:00", "모임" to "23:10", "성수" to "23:20", "집" to "23:30")

        val plan = city.plan(0.0, 20.0)

        assertEquals(seconds("23:10"), plan.recommended?.leaveBySec)
        assertEquals(listOf("모임→집"), city.route(plan.recommended))
    }

    @Test
    fun expressTrainDoesNotServeSkippedStation() {
        val city = lineOf("모임", "중간", "집")
        city.train("1", "모임" to "23:00", "중간" to "23:10", "집" to "23:20")
        city.train("1", "모임" to "23:30", "집" to "23:40")

        assertEquals(seconds("23:00"), city.plan(0.0, 10.0).recommended?.leaveBySec)
        assertEquals(seconds("23:30"), city.plan(0.0, 20.0).recommended?.leaveBySec)
    }

    @Test
    fun changesTwiceAcrossMidnight() {
        val city = threeLineCity()
        city.train("1", "모임" to "23:40", "환승1" to "23:50")
        city.train("2", "환승1" to "23:56", "환승2" to "24:10")
        city.train("3", "환승2" to "24:16", "집" to "24:30")

        val plan = city.plan(0.0, 30.0)

        assertEquals(seconds("23:40"), plan.recommended?.leaveBySec)
        assertEquals(seconds("24:30"), plan.recommended?.homeSec)
        assertEquals(listOf("모임→환승1", "환승1→환승2", "환승2→집"), city.route(plan.recommended))
    }

    @Test
    fun missesConnectionWithoutWalkAndBufferTime() {
        val city = threeLineCity()
        city.train("1", "모임" to "23:40", "환승1" to "23:50")
        city.train("2", "환승1" to "23:55", "환승2" to "24:10")
        city.train("3", "환승2" to "24:16", "집" to "24:30")

        assertEquals(ParticipantStatus.NO_ROUTE, city.plan(0.0, 30.0).status)
    }

    @Test
    fun keepsMuchSlowerLaterTrainAsLastResort() {
        val city = lineOf("모임", "집")
        city.train("1", "모임" to "22:50", "집" to "24:10")
        city.train("1", "모임" to "23:10", "집" to "24:20")
        city.train("1", "모임" to "23:20", "집" to "26:00")

        val plan = city.plan(0.0, 10.0)

        assertEquals(seconds("23:10"), plan.recommended?.leaveBySec)
        assertEquals(seconds("23:20"), plan.lastResort?.leaveBySec)
    }

    @Test
    fun acceptsExactlyThirtyMinutesMoreThanTheFastest() {
        val city = lineOf("모임", "집")
        city.train("1", "모임" to "22:00", "집" to "23:00")
        city.train("1", "모임" to "23:00", "집" to "24:30")

        assertEquals(seconds("23:00"), city.plan(0.0, 10.0).recommended?.leaveBySec)
    }

    @Test
    fun prefersFewerTrainsWhenArrivalIsTheSame() {
        val city = City()
        listOf("모임" to 0.0, "환승" to 10.0, "다음" to 12.0).forEach { (name, km) -> city.station("1", name, km) }
        listOf("환승" to 10.0, "집" to 20.0).forEach { (name, km) -> city.station("2", name, km) }
        city.transfer("환승", 2)
        city.train("1", "모임" to "23:00", "환승" to "23:10", "다음" to "23:12")
        city.train("1", "다음" to "23:15", "환승" to "23:17")
        city.train("2", "환승" to "23:30", "집" to "23:40")

        assertEquals(listOf("모임→환승", "환승→집"), city.route(city.plan(0.0, 20.0).recommended))
    }

    @Test
    fun handlesConsecutiveStopsWithTheSameTime() {
        val city = lineOf("모임", "중간", "집")
        city.train("1", "모임" to "23:00", "중간" to "23:00", "집" to "23:00")

        assertEquals(listOf("모임→집"), city.route(city.plan(0.0, 20.0).recommended))
    }

    @Test
    fun guidesToNearestReachableStationWhenHomeIsFarFromStations() {
        val city = lineOf("모임", "가까운역")
        city.train("1", "모임" to "23:00", "가까운역" to "23:10")

        val plan = city.plan(0.0, 13.0)

        assertEquals(ParticipantStatus.PARTIAL, plan.status)
        assertEquals(3_000, plan.remainingMeters)
        assertEquals(seconds("23:10"), plan.recommended?.homeSec)
    }

    @Test
    fun tellsUnsupportedApartFromNoRoute() {
        val city = lineOf("모임", "집")
        city.station("경의중앙선", "일산", 30.0, supported = false)
        city.train("1", "집" to "23:00", "모임" to "23:10")

        assertEquals(ParticipantStatus.NO_ROUTE, city.plan(0.0, 10.0).status)
        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(0.0, 30.0).status)
        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(30.0, 0.0).status)
    }

    @Test
    fun walksHomeWithinWalkableDistanceEvenWithoutStations() {
        val city = City()
        city.station("1", "모임", 0.0)
        city.station("1", "집", 1.6)
        city.train("1", "모임" to "23:00", "집" to "23:03")

        val nearby = city.plan(0.0, 1.4)

        assertEquals(ParticipantStatus.WALKABLE, nearby.status)
        assertNull(nearby.recommended)
        assertEquals(ParticipantStatus.DONE, city.plan(0.0, 1.6).status)
        assertEquals(ParticipantStatus.WALKABLE, city.plan(100.0, 101.4).status)
    }

    @Test
    fun countsWalkingAtBothEnds() {
        val city = lineOf("모임", "집")
        city.train("1", "모임" to "23:00", "집" to "23:10")

        val plan = city.plan(-1.2, 11.2)

        val walkSec = 1_300
        assertEquals(seconds("23:00") - walkSec, plan.recommended?.leaveBySec)
        assertEquals(seconds("23:10") + walkSec, plan.recommended?.homeSec)
    }

    private fun threeLineCity() = City().apply {
        station("1", "모임", 0.0)
        station("1", "환승1", 10.0)
        station("2", "환승1", 10.0)
        station("2", "환승2", 20.0)
        station("3", "환승2", 20.0)
        station("3", "집", 30.0)
        transfer("환승1", 4)
        transfer("환승2", 4)
    }

    private companion object {
        fun seconds(clock: String): Int = clock.split(':').let { (hour, minute) ->
            hour.toInt() * 3_600 +
                minute.toInt() * 60
        }
    }
}
