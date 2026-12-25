package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertTimeoutPreemptively
import java.time.Duration
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LastTrainPlannerTest {
    private data class Stop(val km: Double, val last: String?)

    private class City(private val rules: PlannerRules = PlannerRules(leaveBufferSec = 0)) {
        private val stations = mutableListOf<RailStation>()
        private val trains = mutableListOf<List<TrainStop>>()
        private val routes = mutableListOf<BusRoute>()

        fun station(name: String, km: Double) {
            stations += RailStation(stations.size + 1L, "1", name, pointAt(km), true)
        }

        fun train(vararg stops: Pair<String, String>) {
            trains += stops.map { (name, time) -> TrainStop(stations.first { it.name == name }.id, null, sec(time)) }
        }

        fun bus(name: String, headwayMin: Int?, minutesPerSection: Int, vararg stops: Stop) {
            routes += assertNotNull(busRoute(name, headwayMin, minutesPerSection, stops.toList()))
        }

        fun plan(fromKm: Double, toKm: Double) =
            LastTrainPlanner(network(), routes, rules).plan(pointAt(fromKm), pointAt(toKm))

        fun planByRailOnly(fromKm: Double, toKm: Double) =
            JourneyPlanner(network(), rules).plan(pointAt(fromKm), pointAt(toKm))

        private fun network() = RailNetwork(stations, emptyList(), trains)
    }

    @Test
    fun ridesOnlyBusWhenNoStationIsNear() {
        val city = City()
        city.bus("마을01", 10, 20, Stop(0.0, "23:00"), Stop(10.0, "23:20"))

        val plan = city.plan(0.0, 10.0)

        assertEquals(ParticipantStatus.DONE, plan.status)
        assertEquals(sec("22:50"), plan.recommended?.leaveBySec)
        assertEquals(sec("23:20"), plan.recommended?.homeSec)
        assertEquals("마을01", plan.recommended?.busFromPlace?.route)
        assertEquals(sec("23:00"), plan.recommended?.busFromPlace?.departSec)
    }

    @Test
    fun takesEarlierTrainWhenVillageBusStopsBeforeSubway() {
        val city = City()
        city.station("모임", 0.0)
        city.station("환승", 10.0)
        city.train("모임" to "22:00", "환승" to "22:20")
        city.train("모임" to "23:00", "환승" to "23:20")
        city.bus("마을01", 10, 10, Stop(10.0, "22:45"), Stop(13.0, "22:55"))

        val plan = city.plan(0.0, 13.0)

        assertEquals(ParticipantStatus.DONE, plan.status)
        assertNull(plan.remainingMeters)
        assertEquals(sec("22:00"), plan.recommended?.leaveBySec)
        assertEquals(sec("22:40"), plan.recommended?.busToHome?.departSec)
        assertEquals(sec("22:50"), plan.recommended?.homeSec)
    }

    @Test
    fun missesLastBusByOneMinuteOfBuffer() {
        val city = City()
        city.station("모임", 0.0)
        city.station("환승", 10.0)
        city.train("모임" to "22:00", "환승" to "22:36")
        city.bus("마을01", 10, 10, Stop(10.0, "22:45"), Stop(13.0, "22:55"))

        assertEquals(ParticipantStatus.PARTIAL, city.plan(0.0, 13.0).status)
    }

    @Test
    fun connectsLastBusToTrain() {
        val city = busThenTrainCity(trainAt = "23:30")

        val plan = city.plan(0.0, 20.0)

        assertEquals(ParticipantStatus.DONE, plan.status)
        assertEquals(sec("23:00"), plan.recommended?.leaveBySec)
        assertEquals(sec("23:20"), plan.recommended?.busFromPlace?.arriveSec)
        assertEquals(sec("23:30"), plan.recommended?.trains?.departSec)
        assertEquals(sec("23:40"), plan.recommended?.homeSec)
    }

    @Test
    fun waitsTwoHeadwaysForBusBeforeTrain() {
        val plan = busThenTrainCity(trainAt = "23:00").plan(0.0, 20.0)

        assertEquals(sec("22:48"), plan.recommended?.busFromPlace?.departSec)
        assertEquals(sec("22:08"), plan.recommended?.leaveBySec)
    }

    @Test
    fun usesOnlyTheLastBusWhenHeadwayIsUnknown() {
        assertEquals(sec("23:00"), busThenTrainCity("23:30", headwayMin = null).plan(0.0, 20.0).recommended?.leaveBySec)
        assertEquals(ParticipantStatus.NO_ROUTE, busThenTrainCity("23:00", headwayMin = null).plan(0.0, 20.0).status)
    }

    @Test
    fun ridesBusOnBothEndsOfTrain() {
        val city = busThenTrainCity(trainAt = "23:30")
        city.bus("마을02", 10, 10, Stop(20.0, "24:20"), Stop(23.0, "24:30"))

        val plan = city.plan(0.0, 23.0)

        assertEquals(ParticipantStatus.DONE, plan.status)
        assertEquals("146", plan.recommended?.busFromPlace?.route)
        assertEquals("마을02", plan.recommended?.busToHome?.route)
        assertEquals(sec("24:00"), plan.recommended?.busToHome?.departSec)
        assertEquals(sec("24:10"), plan.recommended?.homeSec)
    }

    @Test
    fun leavesInTimeForBusThatEndsMidway() {
        val city = City()
        city.bus("146", 10, 20, Stop(0.0, "23:30"), Stop(10.0, "23:10"))
        assertEquals(sec("22:40"), city.plan(0.0, 10.0).recommended?.leaveBySec)

        val unknownEnd = City()
        unknownEnd.bus("146", 10, 20, Stop(0.0, "23:30"), Stop(10.0, null), Stop(12.0, "24:10"))
        assertEquals(ParticipantStatus.UNSUPPORTED, unknownEnd.plan(0.0, 10.0).status)
    }

    @Test
    fun limitsRideByEveryStopItPassesWhenLastTimesAreOutOfOrder() {
        val city = City()
        val stops = arrayOf(Stop(0.0, "23:00"), Stop(5.0, "23:10"), Stop(10.0, "22:50"), Stop(15.0, "23:30"))
        city.bus("146", 10, 10, *stops)

        val beforeDrop = city.plan(0.0, 5.0).recommended
        val acrossDrop = city.plan(0.0, 15.0).recommended

        assertEquals(sec("23:00"), beforeDrop?.busFromPlace?.departSec)
        assertEquals(sec("22:30"), acrossDrop?.busFromPlace?.departSec)
        assertEquals(sec("23:00"), acrossDrop?.homeSec)
    }

    @Test
    fun ignoresLastTimeThatTheLastBusFromStartCannotExplain() {
        val city = City()
        city.bus("146", 10, 10, Stop(0.0, "22:00"), Stop(5.0, "25:00"), Stop(10.0, "25:10"), Stop(15.0, "22:30"))

        assertEquals(sec("22:10"), city.plan(5.0, 10.0).recommended?.busFromPlace?.departSec)
        assertEquals(sec("22:20"), city.plan(5.0, 10.0).recommended?.homeSec)
    }

    @Test
    fun skipsOutOfOrderRouteWhenItsStartTimeIsUnknown() {
        val city = City()
        city.bus("146", 10, 10, Stop(0.0, null), Stop(5.0, "23:10"), Stop(10.0, "22:50"))

        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(5.0, 10.0).status)
    }

    @Test
    fun crossesMidnight() {
        val city = City()
        city.bus("146", 10, 20, Stop(0.0, "23:50"), Stop(5.0, "24:10"), Stop(10.0, "24:30"))

        val plan = city.plan(0.0, 10.0)

        assertEquals(sec("23:40"), plan.recommended?.leaveBySec)
        assertEquals(sec("24:30"), plan.recommended?.homeSec)
    }

    @Test
    fun keepsSubwayRecommendationAndTellsLaterBusSeparately() {
        val city = City()
        city.station("모임", 0.0)
        city.station("집", 10.0)
        city.train("모임" to "23:00", "집" to "23:20")
        city.bus("146", 10, 30, Stop(0.0, "24:00"), Stop(10.0, "24:30"))

        val plan = city.plan(0.0, 10.0)

        assertEquals(city.planByRailOnly(0.0, 10.0).recommended?.boarding, plan.recommended?.trains)
        assertEquals(sec("23:00"), plan.recommended?.leaveBySec)
        assertEquals(false, plan.recommended?.usesBus)
        assertEquals(sec("23:50"), plan.laterByBus?.leaveBySec)
        assertNull(plan.lastResort)
    }

    @Test
    fun doesNotOfferBusThatIsNoLaterOrMuchSlower() {
        val earlier = City()
        earlier.station("모임", 0.0)
        earlier.station("집", 10.0)
        earlier.train("모임" to "23:00", "집" to "23:20")
        earlier.bus("146", 10, 30, Stop(0.0, "23:10"), Stop(10.0, "23:40"))
        earlier.bus("느린버스", 10, 60, Stop(0.0, "24:00"), Stop(10.0, "25:00"))

        assertNull(earlier.plan(0.0, 10.0).laterByBus)
    }

    @Test
    fun findsNoRouteWhenOnlyNightBusIsLeft() {
        val city = City()
        city.station("모임", 0.0)
        city.station("집", 10.0)
        city.bus("N13", 25, 20, Stop(0.0, null), Stop(10.0, null))

        val plan = city.plan(0.0, 10.0)

        assertEquals(ParticipantStatus.NO_ROUTE, plan.status)
        assertNull(plan.recommended)
        assertNull(plan.laterByBus)
    }

    @Test
    fun doesNotChangeBetweenBuses() {
        val city = City()
        city.station("집근처", 13.0)
        city.bus("146", 10, 10, Stop(0.0, "22:00"), Stop(5.0, "22:10"))
        city.bus("마을01", 10, 10, Stop(5.0, "23:00"), Stop(10.0, "23:10"))

        assertEquals(ParticipantStatus.NO_ROUTE, city.plan(0.0, 10.0).status)
    }

    @Test
    fun walksAtMostFiveHundredMetersToBus() {
        val city = City()
        city.bus("146", 10, 20, Stop(0.0, "23:00"), Stop(10.0, "23:20"))

        assertEquals(sec("22:50") - 433, city.plan(-0.4, 10.0).recommended?.leaveBySec)
        assertEquals(sec("23:20") + 433, city.plan(0.0, 10.4).recommended?.homeSec)
        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(-0.6, 10.0).status)
        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(0.0, 10.6).status)
    }

    @Test
    fun guidesToNearestStationByBusWhenHomeHasNoBus() {
        val city = busThenTrainCity(trainAt = "23:30")

        val plan = city.plan(0.0, 23.0)

        assertEquals(ParticipantStatus.PARTIAL, plan.status)
        assertEquals(3_000, plan.remainingMeters)
        assertEquals(sec("23:00"), plan.recommended?.leaveBySec)
        assertEquals(sec("23:40"), plan.recommended?.homeSec)
    }

    @Test
    fun answersUnsupportedWithoutSearchingWhenNothingLeavesNearPlace() {
        val stations = (0 until 500).map { RailStation(it + 1L, "1", "역$it", pointAt(100 + it * 0.008), true) }
        val trains = (0 until 200).map { train ->
            stations.map { TrainStop(it.id, null, sec("20:00") + train * 60 + it.id.toInt()) }
        }
        val farBus = assertNotNull(busRoute("마을01", 10, 5, listOf(Stop(50.0, "23:00"), Stop(52.0, "23:05"))))
        val planner = LastTrainPlanner(RailNetwork(stations, emptyList(), trains), listOf(farBus))

        val plan = assertTimeoutPreemptively(Duration.ofSeconds(1)) { planner.plan(pointAt(0.0), pointAt(102.0)) }

        assertEquals(LastTrainPlan(ParticipantStatus.UNSUPPORTED), plan)
    }

    @Test
    fun walksHomeEvenWhenNothingLeavesNearPlace() {
        val city = City()
        city.bus("마을01", 10, 5, Stop(50.0, "23:00"), Stop(52.0, "23:05"))

        assertEquals(LastTrainPlan(ParticipantStatus.WALKABLE), city.plan(0.0, 1.4))
    }

    @Test
    fun staysWalkableEvenWhenBusRuns() {
        val city = City()
        city.bus("마을01", 10, 5, Stop(0.0, "23:00"), Stop(1.4, "23:05"))

        assertEquals(LastTrainPlan(ParticipantStatus.WALKABLE), city.plan(0.0, 1.4))
    }

    @Test
    fun ignoresLastBusBeforeEvening() {
        val city = City()
        city.bus("146", 10, 20, Stop(0.0, "19:50"), Stop(10.0, "20:10"))

        assertEquals(ParticipantStatus.UNSUPPORTED, city.plan(0.0, 10.0).status)
    }

    @Test
    fun neverRidesAcrossSectionWithoutTravelTime() {
        val calls = listOf(
            call(1, 0.0, "23:00"),
            call(2, 5.0, "23:10"),
            call(3, 10.0, "23:20"),
            call(4, 15.0, "23:30"),
        )
        val sections = listOf(1, 3).associateWith { BusSection(it.toLong(), it + 1L, mapOf(23 to 600)) }
        val route = assertNotNull(BusRoute.orNull("146", 600, calls, sections))

        assertEquals(sec("23:00"), route.lastBoardSec(calls[0], calls[1]))
        assertNull(route.lastBoardSec(calls[1], calls[2]))
        assertNull(route.lastBoardSec(calls[0], calls[3]))
        assertEquals(sec("23:20"), route.lastBoardSec(calls[2], calls[3]))
    }

    @Test
    fun dropsRouteWhoseSectionsAreMissingOrBelongToOtherStops() {
        val calls = listOf(call(1, 0.0, "23:00"), call(2, 5.0, "23:10"), call(3, 10.0, "23:20"))
        val first = BusSection(1, 2, mapOf(23 to 600))

        assertNull(BusRoute.orNull("146", 600, calls, emptyMap()))
        assertNull(BusRoute.orNull("146", 600, calls, mapOf(1 to first, 2 to BusSection(2, 9, mapOf(23 to 600)))))
    }

    @Test
    fun fillsEmptyHourFromTheNearestHour() {
        val calls = listOf(call(1, 0.0, "23:00"), call(3, 10.0, "23:20"))
        val sections = mapOf(1 to BusSection(1, 2, mapOf(20 to 900, 22 to 600)), 2 to BusSection(2, 3, mapOf(24 to 60)))
        val route = assertNotNull(BusRoute.orNull("146", 600, calls, sections))

        assertEquals(960, route.travelSec(calls[0], calls[1], sec("20:30")))
        assertEquals(960, route.travelSec(calls[0], calls[1], sec("21:30")))
        assertEquals(660, route.travelSec(calls[0], calls[1], sec("25:30")))
    }

    @Test
    fun neverChangesSubwayRecommendationAndOnlyMakesFeasibleTrips() {
        val random = Random(20261224)
        var railTrips = 0
        var busTrips = 0
        repeat(2_000) {
            val city = randomCity(random)
            val fromKm = random.nextInt(0, 30) * 1.0
            val toKm = random.nextInt(0, 30) * 1.0
            val byRail = city.planByRailOnly(fromKm, toKm)

            val plan = city.plan(fromKm, toKm)

            if (byRail.status == ParticipantStatus.DONE || byRail.status == ParticipantStatus.WALKABLE) {
                assertEquals(byRail.status, plan.status)
                assertEquals(byRail.recommended?.boarding, plan.recommended?.trains)
                assertEquals(byRail.recommended?.leaveBySec, plan.recommended?.leaveBySec)
                assertEquals(byRail.lastResort?.boarding, plan.lastResort?.trains)
                assertEquals(byRail.lastResort?.leaveBySec, plan.lastResort?.leaveBySec)
                railTrips++
            }
            listOfNotNull(plan.recommended, plan.lastResort, plan.laterByBus).filter { it.usesBus }.forEach {
                assertFeasible(it)
                busTrips++
            }
        }
        assertTrue(railTrips > 50 && busTrips > 50, "rail $railTrips, bus $busTrips")
    }

    private fun assertFeasible(trip: DoorToDoorJourney) {
        val trains = trip.trains?.chain().orEmpty()
        trip.busFromPlace?.let { bus ->
            assertTrue(trip.leaveBySec <= bus.departSec - 600)
            trains.firstOrNull()?.let { assertTrue(bus.arriveSec + 120 <= it.departSec) }
        }
        trains.zipWithNext().forEach { (earlier, later) ->
            assertTrue(earlier.last.arriveSec + 120 <= later.departSec)
        }
        trip.busToHome?.let { assertTrue(trains.last().last.arriveSec + 600 <= it.departSec) }
        assertTrue(trip.homeSec >= (trip.busToHome?.arriveSec ?: trains.lastOrNull()?.last?.arriveSec ?: 0))
    }

    private fun randomCity(random: Random) = City().apply {
        val stationKms = (0 until 30).shuffled(random).take(5).sorted()
        stationKms.forEach { station("역$it", it * 1.0) }
        repeat(8) {
            val start = random.nextInt(20 * 60, 24 * 60)
            val served = stationKms.shuffled(random).take(random.nextInt(2, 5)).sorted()
            val ordered = if (random.nextBoolean()) served else served.reversed()
            train(*ordered.mapIndexed { index, km -> "역$km" to clock(start + index * 9) }.toTypedArray())
        }
        repeat(4) { number ->
            val start = random.nextInt(20 * 60, 25 * 60)
            val kms = (0 until 30).shuffled(random).take(random.nextInt(2, 6))
            val stops = kms.mapIndexed { index, km -> Stop(km * 1.0, clock(start + index * random.nextInt(5, 9))) }
            bus("버스$number", listOf(null, 8, 15)[random.nextInt(3)], random.nextInt(4, 9), *stops.toTypedArray())
        }
    }

    private fun busThenTrainCity(trainAt: String, headwayMin: Int? = 15) = City().apply {
        station("환승", 10.0)
        station("집", 20.0)
        train("환승" to trainAt, "집" to clock(sec(trainAt) / 60 + 10))
        bus("146", headwayMin, 10, Stop(0.0, "23:10"), Stop(10.0, "23:20"))
    }

    private fun call(seq: Int, km: Double, last: String) =
        BusCall(seq, BusStopPlace(seq.toLong(), "정류장$seq", pointAt(km)), sec(last))

    private companion object {
        fun busRoute(name: String, headwayMin: Int?, minutesPerSection: Int, stops: List<Stop>): BusRoute? {
            val calls = stops.mapIndexed { index, stop ->
                val place = BusStopPlace((stop.km * 1_000).toLong(), "${stop.km}km", pointAt(stop.km))
                BusCall(index + 1, place, stop.last?.let(::sec))
            }
            val sections = calls.zipWithNext().associate { (from, to) ->
                from.seq to BusSection(from.stop.id, to.stop.id, mapOf(23 to minutesPerSection * 60))
            }
            return BusRoute.orNull(name, headwayMin?.let { it * 60 }, calls, sections)
        }

        fun pointAt(km: Double) = GeoPoint(37.0 + km / 111.195, 127.0)

        fun sec(clock: String): Int = clock.split(':').let { (hour, minute) ->
            hour.toInt() * 3_600 +
                minute.toInt() * 60
        }

        fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
    }
}
