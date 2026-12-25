package com.kitoha.moonroute.lasttrain

data class RideHome(val ride: BusRide, val homeSec: Int)

data class Boarding(
    val first: Ride,
    val last: Ride,
    val next: Boarding?,
    val homeSec: Int,
    val busHome: BusRide? = null,
) {
    val departSec: Int get() = first.departSec
    val rideCount: Int = 1 + (next?.rideCount ?: 0) + (if (busHome == null) 0 else 1)

    infix fun isNoWorseThan(other: Boarding): Boolean = arrivalThenFewestRides.compare(this, other) <= 0

    fun chain(): List<Boarding> = generateSequence(this) { it.next }.toList()

    companion object {
        val arrivalThenFewestRides = compareBy<Boarding> { it.homeSec }.thenBy { it.rideCount }
    }
}

class BackwardSearch(
    private val network: RailNetwork,
    private val transferBufferSec: Int,
    private val earliestDepartSec: Int,
) {
    fun boardingsTo(
        homeWalks: List<Walk>,
        busHomeFrom: (station: Int, arriveSec: Int) -> RideHome? = { _, _ -> null },
    ): List<List<Boarding>> {
        val walkHomeSec = arrayOfNulls<Int>(network.stations.size)
        homeWalks.forEach { walkHomeSec[it.station] = it.walkSec }
        val onBoard = arrayOfNulls<Boarding>(network.trainCount)
        val boardings = List(network.stations.size) { mutableListOf<Boarding>() }
        val connections = List(network.stations.size) { ConnectionProfile() }

        for (ride in network.ridesFromLatest) {
            if (ride.departSec < earliestDepartSec) break
            val busHome = busHomeFrom(ride.to, ride.arriveSec)
            val best =
                bestAfter(ride, walkHomeSec[ride.to], busHome, onBoard[ride.train], connections[ride.to]) ?: continue
            onBoard[ride.train] = best
            if (isDominated(boardings[ride.from], best)) continue
            boardings[ride.from] += best
            connections[ride.from].add(best.departSec - transferBufferSec, best)
            network.approachesTo(ride.from).forEach { (station, walkSec) ->
                connections[station].add(best.departSec - transferBufferSec - walkSec, best)
            }
        }
        return boardings
    }

    private fun bestAfter(
        ride: Ride,
        walkHomeSec: Int?,
        busHome: RideHome?,
        stayingOn: Boarding?,
        connections: ConnectionProfile,
    ): Boarding? {
        val walkingHome = walkHomeSec?.let { Boarding(ride, ride, null, ride.arriveSec + it) }
        val byBus = busHome?.let { Boarding(ride, ride, null, it.homeSec, it.ride) }
        val staying = stayingOn?.copy(first = ride)
        val changing = connections.earliestHomeAfter(ride.arriveSec)?.let { Boarding(ride, ride, it, it.homeSec) }
        return listOfNotNull(walkingHome, staying, changing, byBus).minWithOrNull(Boarding.arrivalThenFewestRides)
    }

    private fun isDominated(boardings: List<Boarding>, candidate: Boarding): Boolean =
        boardings.lastOrNull()?.isNoWorseThan(candidate) ?: false

    private class ConnectionProfile {
        private class Entry(val readyBySec: Int, val boarding: Boarding)

        private val entriesFromLatest = ArrayList<Entry>()

        fun add(readyBySec: Int, boarding: Boarding) {
            val position = entriesFromLatest.indexOfFirst { it.readyBySec < readyBySec }.orEnd()
            if (position > 0 && entriesFromLatest[position - 1].boarding isNoWorseThan boarding) return
            entriesFromLatest.add(position, Entry(readyBySec, boarding))
            val firstKept = position + 1
            while (firstKept < entriesFromLatest.size &&
                boarding isNoWorseThan entriesFromLatest[firstKept].boarding
            ) {
                entriesFromLatest.removeAt(firstKept)
            }
        }

        fun earliestHomeAfter(arriveSec: Int): Boarding? =
            entriesFromLatest.lastOrNull { it.readyBySec >= arriveSec }?.boarding

        private fun Int.orEnd() = if (this < 0) entriesFromLatest.size else this
    }
}
