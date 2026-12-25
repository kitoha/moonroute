package com.kitoha.moonroute.timetable

class StopTimeCorrector private constructor(private val runningSecBySegment: Map<Set<String>, Int>) {
    fun correct(stops: List<ParsedStop>): List<ParsedStop>? {
        val lastTimed = stops.indexOfLast { it.hasTime }
        val timed = stops.take(lastTimed + 1).filter { it.hasTime }
        val ordered = if (timed.runsForward()) timed else withoutSingleWrongStop(timed)
        return ordered?.let { withEstimatedArrivals(it, stops.drop(lastTimed + 1)) }
    }

    private fun withEstimatedArrivals(timed: List<ParsedStop>, untimedTail: List<ParsedStop>): List<ParsedStop> =
        untimedTail.fold(timed) { stops, untimed ->
            val last = stops.lastOrNull() ?: return stops
            val runningSec = runningSecBySegment[setOf(last.stationName, untimed.stationName)] ?: return stops
            stops + untimed.copy(arrivalSec = last.lastSec + runningSec)
        }

    companion object {
        fun learnFrom(trains: List<List<ParsedStop>>): StopTimeCorrector {
            val runningSecs =
                trains
                    .flatMap { it.zipWithNext() }
                    .filter { (from, to) -> from.hasTime && to.hasTime && to.firstSec > from.lastSec }
                    .groupBy({ (from, to) -> setOf(from.stationName, to.stationName) }) { (from, to) ->
                        to.firstSec - from.lastSec
                    }
            return StopTimeCorrector(runningSecs.mapValues { (_, seconds) -> seconds.sorted()[seconds.size / 2] })
        }

        private fun withoutSingleWrongStop(stops: List<ParsedStop>): List<ParsedStop>? = stops.indices
            .map { wrong -> stops.filterIndexed { index, _ -> index != wrong } }
            .filter { it.runsForward() }
            .singleOrNull()
    }
}
