package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.ParticipantStatus

data class DoorToDoorJourney(
    override val leaveBySec: Int,
    override val homeSec: Int,
    val busFromPlace: BusRide?,
    val trains: Boarding?,
) : Itinerary {
    val busToHome: BusRide? = trains?.chain()?.last()?.busHome
    val usesBus: Boolean get() = busFromPlace != null || busToHome != null

    override val rideCount: Int = (if (busFromPlace == null) 0 else 1) + (trains?.rideCount ?: 0)
}

data class LastTrainPlan(
    val status: ParticipantStatus,
    val recommended: DoorToDoorJourney? = null,
    val lastResort: DoorToDoorJourney? = null,
    val laterByBus: DoorToDoorJourney? = null,
    val remainingMeters: Int? = null,
)

class LastTrainPlanner(
    railNetwork: RailNetwork,
    busRoutes: List<BusRoute>,
    private val rules: PlannerRules = PlannerRules(),
) {
    private val rail = JourneyPlanner(railNetwork, rules)
    private val bus =
        if (busRoutes.isEmpty()) {
            null
        } else {
            BusJourneyPlanner(railNetwork, BusNetwork(busRoutes, railNetwork.stations, rules.busWalkableMeters), rules)
        }

    fun stationAt(index: Int): RailStation = rail.stationAt(index)

    fun plan(place: GeoPoint, home: GeoPoint): LastTrainPlan {
        val byRail = rail.plan(place, home).toLastTrainPlan()
        if (bus == null || byRail.status == ParticipantStatus.WALKABLE) return byRail

        val journeys = bus.journeysHome(place, home, rail.walksAround(place), rail.walksAround(home))
        return when {
            byRail.status == ParticipantStatus.DONE -> byRail.copy(laterByBus = laterByBus(journeys, byRail))
            journeys.isNotEmpty() -> choose(ParticipantStatus.DONE, journeys)
            byRail.status == ParticipantStatus.PARTIAL -> byRail
            else -> partialPlan(bus, place, home) ?: byRail.copy(status = statusWithoutRoute(bus, place, home))
        }
    }

    private fun laterByBus(journeys: List<DoorToDoorJourney>, byRail: LastTrainPlan): DoorToDoorJourney? {
        val railLeaveByMinute = Math.floorDiv(checkNotNull(byRail.recommended).leaveBySec, 60)
        if (journeys.isEmpty()) return null
        return journeys
            .chooseWithin(rules.extraDurationSec)
            .recommended
            .takeIf { it.usesBus && Math.floorDiv(it.leaveBySec, 60) > railLeaveByMinute }
    }

    private fun partialPlan(bus: BusJourneyPlanner, place: GeoPoint, home: GeoPoint): LastTrainPlan? =
        rail.stationsNearHome(home).firstNotNullOfOrNull { target ->
            bus
                .journeysToStation(place, target.index)
                .takeIf { it.isNotEmpty() }
                ?.let { choose(ParticipantStatus.PARTIAL, it, target.roundedMeters) }
        }

    private fun statusWithoutRoute(bus: BusJourneyPlanner, place: GeoPoint, home: GeoPoint): ParticipantStatus {
        val canLeave = rail.walksAround(place).isNotEmpty() || bus.departsNear(place)
        val hasStationNearHome = rail.stationsNearHome(home).isNotEmpty()
        return if (canLeave && hasStationNearHome) ParticipantStatus.NO_ROUTE else ParticipantStatus.UNSUPPORTED
    }

    private fun choose(
        status: ParticipantStatus,
        journeys: List<DoorToDoorJourney>,
        remainingMeters: Int? = null,
    ): LastTrainPlan {
        val (recommended, lastResort) = journeys.chooseWithin(rules.extraDurationSec)
        return LastTrainPlan(status, recommended, lastResort, remainingMeters = remainingMeters)
    }

    private fun JourneyPlan.toLastTrainPlan() = LastTrainPlan(
        status = status,
        recommended = recommended?.toDoorToDoor(),
        lastResort = lastResort?.toDoorToDoor(),
        remainingMeters = remainingMeters,
    )

    private fun Journey.toDoorToDoor() = DoorToDoorJourney(leaveBySec, homeSec, null, boarding)
}
