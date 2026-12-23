package com.kitoha.moonroute.lasttrain

data class Boarding(val first: Ride, val last: Ride, val next: Boarding?, val homeSec: Int) {
    val departSec: Int get() = first.departSec
    private val trainCount: Int = 1 + (next?.trainCount ?: 0)

    infix fun isNoWorseThan(other: Boarding): Boolean = arrivalThenFewestTrains.compare(this, other) <= 0

    fun chain(): List<Boarding> = generateSequence(this) { it.next }.toList()

    companion object {
        val arrivalThenFewestTrains = compareBy<Boarding> { it.homeSec }.thenBy { it.trainCount }
    }
}

class BackwardSearch(
    private val network: RailNetwork,
    private val transferBufferSec: Int,
    private val earliestDepartSec: Int,
) {
    fun boardingsTo(homeWalks: List<Walk>): List<List<Boarding>> {
        val walkHomeSec = arrayOfNulls<Int>(network.stations.size)
        homeWalks.forEach { walkHomeSec[it.station] = it.walkSec }
        val onBoard = arrayOfNulls<Boarding>(network.trainCount)
        val boardings = List(network.stations.size) { mutableListOf<Boarding>() }
        val connections = List(network.stations.size) { ConnectionProfile() }

        for (ride in network.ridesFromLatest) {
            if (ride.departSec < earliestDepartSec) break
            val best = bestAfter(ride, walkHomeSec[ride.to], onBoard[ride.train], connections[ride.to]) ?: continue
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
        stayingOn: Boarding?,
        connections: ConnectionProfile,
    ): Boarding? {
        val walkingHome = walkHomeSec?.let { Boarding(ride, ride, null, ride.arriveSec + it) }
        val staying = stayingOn?.copy(first = ride)
        val changing = connections.earliestHomeAfter(ride.arriveSec)?.let { Boarding(ride, ride, it, it.homeSec) }
        return listOfNotNull(walkingHome, staying, changing).minWithOrNull(Boarding.arrivalThenFewestTrains)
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
