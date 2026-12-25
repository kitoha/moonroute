package com.kitoha.moonroute.lasttrain

class BusJourneyPlanner(rail: RailNetwork, private val bus: BusNetwork, private val rules: PlannerRules) {
    private class HopHome(val hop: BusHop, val walkToStopSec: Int, val walkHomeSec: Int)

    private class HopToStation(val hop: BusHop, val walkToStopSec: Int, val station: Int, val walkToStationSec: Int)

    private val search = BackwardSearch(rail, rules.transferBufferSec, rules.earliestDepartSec)

    fun departsNear(place: GeoPoint): Boolean = bus.callsNear(place).isNotEmpty()

    fun journeysHome(
        place: GeoPoint,
        home: GeoPoint,
        fromPlace: List<Walk>,
        toHome: List<Walk>,
    ): List<DoorToDoorJourney> {
        val nearPlace = bus.callsNear(place)
        val nearHome = bus.callsNear(home)
        val hopsHome = hopsHomeByStation(nearHome)
        val boardings = search.boardingsTo(toHome) { station, arriveSec -> hopsHome[station]?.fastestFrom(arriveSec) }
        return busOnly(nearPlace, nearHome) +
            startingByTrain(fromPlace, boardings) +
            startingByBus(nearPlace, boardings)
    }

    fun journeysToStation(place: GeoPoint, station: Int): List<DoorToDoorJourney> =
        bus.callsNear(place).let { nearPlace ->
            startingByBus(nearPlace, search.boardingsTo(listOf(Walk(station, 0)))) + busToStation(nearPlace, station)
        }

    private fun busToStation(nearPlace: List<BusWalk>, station: Int): List<DoorToDoorJourney> =
        hopsToStations(nearPlace).filter { it.station == station }.map {
            val ride = it.hop.lastRide()
            DoorToDoorJourney(leaveBySec(ride, it.walkToStopSec), ride.arriveSec + it.walkToStationSec, ride, null)
        }

    private fun busOnly(nearPlace: List<BusWalk>, nearHome: List<BusWalk>): List<DoorToDoorJourney> {
        val homeCallsByRoute = nearHome.groupBy { it.at.route }
        return nearPlace.flatMap { start ->
            homeCallsByRoute[start.at.route].orEmpty().mapNotNull { end ->
                val ride = hop(start.at.route, start.at.call, end.at.call)?.lastRide() ?: return@mapNotNull null
                DoorToDoorJourney(
                    leaveBySec(ride, walkSec(start.meters)),
                    ride.arriveSec + walkSec(end.meters),
                    ride,
                    null,
                )
            }
        }
    }

    private fun startingByTrain(fromPlace: List<Walk>, boardings: List<List<Boarding>>): List<DoorToDoorJourney> =
        fromPlace.flatMap { (station, walkSec) ->
            boardings[station].map {
                DoorToDoorJourney(it.departSec - walkSec - rules.leaveBufferSec, it.homeSec, null, it)
            }
        }

    private fun startingByBus(nearPlace: List<BusWalk>, boardings: List<List<Boarding>>): List<DoorToDoorJourney> =
        hopsToStations(nearPlace).flatMap { access ->
            boardings[access.station].mapNotNull { boarding ->
                val atStationBySec = boarding.departSec - rules.transferBufferSec - access.walkToStationSec
                access.hop.rideArrivingBy(atStationBySec)?.let { ride ->
                    DoorToDoorJourney(leaveBySec(ride, access.walkToStopSec), boarding.homeSec, ride, boarding)
                }
            }
        }

    private fun hopsToStations(nearPlace: List<BusWalk>): List<HopToStation> = nearPlace.flatMap { start ->
        val route = start.at.route
        route.calls.filter { it.seq > start.at.call.seq }.flatMap { target ->
            val stations = bus.stationsNear(target)
            val hop = if (stations.isEmpty()) null else hop(route, start.at.call, target)
            if (hop == null) {
                emptyList()
            } else {
                stations.map { HopToStation(hop, walkSec(start.meters), it.station, walkSec(it.meters)) }
            }
        }
    }

    private fun hopsHomeByStation(nearHome: List<BusWalk>): Map<Int, List<HopHome>> {
        val hops = HashMap<Int, MutableList<HopHome>>()
        nearHome.forEach { end ->
            val route = end.at.route
            route.calls.filter { it.seq < end.at.call.seq }.forEach { start ->
                val stations = bus.stationsNear(start)
                val hop = if (stations.isEmpty()) null else hop(route, start, end.at.call)
                if (hop != null) {
                    stations.forEach {
                        hops.getOrPut(it.station) { mutableListOf() } +=
                            HopHome(hop, walkSec(it.meters), walkSec(end.meters))
                    }
                }
            }
        }
        return hops
    }

    private fun List<HopHome>.fastestFrom(arriveSec: Int): RideHome? = mapNotNull { option ->
        option.hop.rideFrom(arriveSec + option.walkToStopSec)?.let { RideHome(it, it.arriveSec + option.walkHomeSec) }
    }.minByOrNull { it.homeSec }

    private fun hop(route: BusRoute, from: BusCall, to: BusCall) =
        BusHop.between(route, from, to, rules.busBoardBufferSec)

    private fun leaveBySec(ride: BusRide, walkToStopSec: Int) = ride.atStopBySec - walkToStopSec - rules.leaveBufferSec

    private fun walkSec(meters: Double) = rules.walkSec(meters)
}
