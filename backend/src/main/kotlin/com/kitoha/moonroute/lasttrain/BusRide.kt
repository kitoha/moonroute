package com.kitoha.moonroute.lasttrain

data class BusRide(
    val route: String,
    val from: String,
    val to: String,
    val atStopBySec: Int,
    val departSec: Int,
    val arriveSec: Int,
)

class BusHop(
    private val route: BusRoute,
    private val from: BusCall,
    private val to: BusCall,
    private val lastBoardSec: Int,
    private val lastArriveSec: Int,
    private val boardBufferSec: Int,
) {
    fun lastRide(): BusRide = rideAt(lastBoardSec, atStopBySec = lastBoardSec - boardBufferSec)

    fun rideFrom(atStopSec: Int): BusRide? {
        val readySec = atStopSec + boardBufferSec
        if (readySec > lastBoardSec || readySec < FIRST_BUS_HOUR * 3_600) return null
        val departSec = route.headwaySec?.let { minOf(readySec + it, lastBoardSec) } ?: lastBoardSec
        return rideAt(departSec, atStopSec)
    }

    fun rideArrivingBy(arriveBySec: Int): BusRide? {
        val last = lastRide()
        if (last.arriveSec <= arriveBySec) return last
        val headwaySec = route.headwaySec ?: return null
        val departSec =
            latestDepartures(arriveBySec).firstOrNull { it + route.travelSec(from, to, it) <= arriveBySec }
                ?: return null
        val atStopBySec = departSec - headwaySec * HEADWAYS_BEFORE_TRAIN - boardBufferSec
        if (departSec > lastBoardSec || atStopBySec + boardBufferSec < FIRST_BUS_HOUR * 3_600) return null
        return rideAt(departSec, atStopBySec)
    }

    private fun latestDepartures(arriveBySec: Int): Sequence<Int> =
        generateSequence(arriveBySec) { arriveBySec - route.travelSec(from, to, it) }
            .drop(1)
            .take(MAX_HOUR_CORRECTIONS)
            .map { minOf(it, lastBoardSec) }

    private fun rideAt(departSec: Int, atStopBySec: Int) = BusRide(
        route = route.name,
        from = from.stop.name,
        to = to.stop.name,
        atStopBySec = atStopBySec,
        departSec = departSec,
        arriveSec =
        if (departSec == lastBoardSec) lastArriveSec else departSec + route.travelSec(from, to, departSec),
    )

    companion object {
        private const val MAX_HOUR_CORRECTIONS = 4
        private const val HEADWAYS_BEFORE_TRAIN = 2

        fun between(route: BusRoute, from: BusCall, to: BusCall, boardBufferSec: Int): BusHop? {
            val lastBoardSec = route.lastBoardSec(from, to) ?: return null
            val lastArriveSec = route.lastArriveSec(from, to, lastBoardSec) ?: return null
            return BusHop(route, from, to, lastBoardSec, lastArriveSec, boardBufferSec)
        }
    }
}
