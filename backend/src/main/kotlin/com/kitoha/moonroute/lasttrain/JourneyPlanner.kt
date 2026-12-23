package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus
import com.kitoha.moonroute.timetable.metersBetween
import kotlin.math.roundToInt

data class Journey(override val leaveBySec: Int, val boarding: Boarding) : Itinerary {
    override val homeSec: Int get() = boarding.homeSec
    override val rideCount: Int get() = boarding.rideCount
}

data class JourneyPlan(
    val status: ParticipantStatus,
    val recommended: Journey? = null,
    val lastResort: Journey? = null,
    val remainingMeters: Int? = null,
)

data class PlannerRules(
    val walkableMeters: Double = 1_500.0,
    val nearbyMeters: Double = 5_000.0,
    val walkingMetersPerSecond: Double = 1.2,
    val detourFactor: Double = 1.3,
    val leaveBufferSec: Int = 5 * 60,
    val transferBufferSec: Int = 2 * 60,
    val extraDurationSec: Int = 30 * 60,
    val earliestDepartSec: Int = 20 * 3_600,
    val busWalkableMeters: Double = 500.0,
    val busBoardBufferSec: Int = 10 * 60,
) {
    fun walkSec(meters: Double): Int = (meters * detourFactor / walkingMetersPerSecond).roundToInt()
}

data class NearbyStation(val index: Int, val meters: Double) {
    val roundedMeters: Int get() = (meters / 100).roundToInt() * 100
}

class JourneyPlanner(private val network: RailNetwork, private val rules: PlannerRules = PlannerRules()) {
    private val search = BackwardSearch(network, rules.transferBufferSec, rules.earliestDepartSec)

    fun stationAt(index: Int): RailStation = network.stations[index]

    fun walksAround(point: GeoPoint): List<Walk> = stationsWithin(rules.walkableMeters, point).map { it.toWalk() }

    fun stationsNearHome(home: GeoPoint): List<NearbyStation> = stationsWithin(rules.nearbyMeters, home)

    fun plan(place: GeoPoint, home: GeoPoint): JourneyPlan {
        if (place.metersTo(home) <= rules.walkableMeters) return JourneyPlan(ParticipantStatus.WALKABLE)

        val departures = walksAround(place)
        val nearHome = stationsNearHome(home)
        if (departures.isEmpty() || nearHome.isEmpty()) return JourneyPlan(ParticipantStatus.UNSUPPORTED)

        val walkable = nearHome.filter { it.meters <= rules.walkableMeters }
        val wholeWay = journeys(departures, walkable.map { it.toWalk() })
        if (wholeWay.isNotEmpty()) return choose(ParticipantStatus.DONE, wholeWay, null)

        return nearHome.firstNotNullOfOrNull { partialPlan(departures, it) } ?: JourneyPlan(ParticipantStatus.NO_ROUTE)
    }

    private fun partialPlan(departures: List<Walk>, target: NearbyStation): JourneyPlan? {
        val journeys = journeys(departures, listOf(Walk(target.index, 0)))
        if (journeys.isEmpty()) return null
        return choose(ParticipantStatus.PARTIAL, journeys, target.roundedMeters)
    }

    private fun journeys(departures: List<Walk>, homeWalks: List<Walk>): List<Journey> {
        if (homeWalks.isEmpty()) return emptyList()
        val boardings = search.boardingsTo(homeWalks)
        return departures.flatMap { (station, walkSec) ->
            boardings[station].map { Journey(it.departSec - walkSec - rules.leaveBufferSec, it) }
        }
    }

    private fun choose(status: ParticipantStatus, journeys: List<Journey>, remainingMeters: Int?): JourneyPlan {
        val (recommended, lastResort) = journeys.chooseWithin(rules.extraDurationSec)
        return JourneyPlan(
            status = status,
            recommended = recommended,
            lastResort = lastResort,
            remainingMeters = remainingMeters,
        )
    }

    private fun stationsWithin(meters: Double, point: GeoPoint): List<NearbyStation> = network.stations
        .mapIndexed { index, station -> NearbyStation(index, station.point.metersTo(point)) }
        .filter { network.stations[it.index].supported && it.meters <= meters }
        .sortedBy { it.meters }

    private fun NearbyStation.toWalk() = Walk(index, rules.walkSec(meters))

    private fun GeoPoint.metersTo(other: GeoPoint) = metersBetween(lat, lng, other.lat, other.lng)
}
