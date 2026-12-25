package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.timetable.metersBetween
import kotlin.math.abs

const val FIRST_BUS_HOUR = 20
const val LAST_BUS_HOUR = 27

data class BusStopPlace(val id: Long, val name: String, val point: GeoPoint)

data class BusCall(val seq: Int, val stop: BusStopPlace, val lastDepartSec: Int?)

class BusSection(val fromStopId: Long, val toStopId: Long, private val travelSecByHour: Map<Int, Int>) {
    fun connects(from: Long?, to: Long?): Boolean =
        (from == null || from == fromStopId) && (to == null || to == toStopId)

    fun travelSecAround(hour: Int): Int =
        travelSecByHour.getValue(travelSecByHour.keys.minWith(compareBy({ abs(it - hour) }, { it })))
}

class BusRoute private constructor(
    val name: String,
    val headwaySec: Int?,
    val calls: List<BusCall>,
    private val sections: List<BusSection?>,
) {
    private val firstSeq = calls.first().seq
    private val travelFromStart = Array(LAST_BUS_HOUR - FIRST_BUS_HOUR + 1) { index ->
        sections.runningFold(0) { sec, section ->
            sec + (section?.travelSecAround(FIRST_BUS_HOUR + index) ?: 0)
        }.toIntArray()
    }

    private val unknownSectionsBefore =
        sections.runningFold(0) { count, section -> if (section == null) count + 1 else count }.toIntArray()

    private val runsInOrder =
        calls.mapNotNull { it.lastDepartSec }.zipWithNext().all { (earlier, later) -> earlier <= later }

    private val reachableLastSecBySeq: Map<Int, Int> = if (runsInOrder) emptyMap() else lastSecReachableFromStart()

    fun travelSec(from: BusCall, to: BusCall, departSec: Int): Int {
        val travel = travelFromStart[(departSec / 3_600).coerceIn(FIRST_BUS_HOUR, LAST_BUS_HOUR) - FIRST_BUS_HOUR]
        return travel[to.seq - firstSeq] - travel[from.seq - firstSeq]
    }

    fun lastBoardSec(from: BusCall, to: BusCall): Int? {
        if (from.seq >= to.seq || crossesUnknownSection(from, to)) return null
        val boardSec = if (runsInOrder) lastBoardSecInOrder(from, to) else lastBoardSecPassingEveryStop(from, to)
        return boardSec?.takeIf { it >= FIRST_BUS_HOUR * 3_600 }
    }

    fun lastArriveSec(from: BusCall, to: BusCall, lastBoardSec: Int): Int? =
        if (runsInOrder) to.lastDepartSec else lastBoardSec + travelSec(from, to, lastBoardSec)

    private fun lastBoardSecInOrder(from: BusCall, to: BusCall): Int? {
        val leavesOrigin = from.lastDepartSec ?: return null
        val leavesTarget = to.lastDepartSec ?: return null
        return minOf(leavesOrigin, leavesTarget - travelSec(from, to, leavesOrigin))
    }

    private fun lastBoardSecPassingEveryStop(from: BusCall, to: BusCall): Int? {
        val leavesOrigin = reachableLastSecBySeq[from.seq] ?: return null
        if (to.seq !in reachableLastSecBySeq) return null
        return calls
            .filter { it.seq in from.seq..to.seq }
            .mapNotNull { call -> reachableLastSecBySeq[call.seq]?.minus(travelSec(from, call, leavesOrigin)) }
            .min()
    }

    private fun lastSecReachableFromStart(): Map<Int, Int> {
        val start = calls.first()
        val leavesStart = start.lastDepartSec ?: return emptyMap()
        return calls.filterNot { crossesUnknownSection(start, it) }.mapNotNull { call ->
            call.lastDepartSec?.let { call.seq to minOf(it, leavesStart + travelSec(start, call, leavesStart)) }
        }.toMap()
    }

    private fun crossesUnknownSection(from: BusCall, to: BusCall) =
        unknownSectionsBefore[from.seq - firstSeq] != unknownSectionsBefore[to.seq - firstSeq]

    companion object {
        fun orNull(
            name: String,
            headwaySec: Int?,
            calls: List<BusCall>,
            sectionsBySeq: Map<Int, BusSection>,
        ): BusRoute? {
            if (calls.size < 2) return null
            val stopIdBySeq = calls.associate { it.seq to it.stop.id }
            val sections = (calls.first().seq until calls.last().seq).map { seq ->
                sectionsBySeq[seq]?.also {
                    if (!it.connects(stopIdBySeq[seq], stopIdBySeq[seq + 1])) return null
                }
            }
            if (sections.all { it == null }) return null
            return BusRoute(name, headwaySec, calls, sections)
        }
    }
}

data class CallOnRoute(val route: BusRoute, val call: BusCall)

data class BusWalk(val at: CallOnRoute, val meters: Double)

private const val METERS_PER_LATITUDE_DEGREE = 110_000.0

class BusNetwork(routes: List<BusRoute>, stations: List<RailStation>, private val walkableMeters: Double) {
    private val callsByStop: Map<BusStopPlace, List<CallOnRoute>> =
        routes.flatMap { route -> route.calls.map { CallOnRoute(route, it) } }.groupBy { it.call.stop }
    private val stationsByStop: Map<BusStopPlace, List<StationNearby>> =
        callsByStop.keys.associateWith { stop -> stationsNear(stop, stations) }.filterValues { it.isNotEmpty() }

    data class StationNearby(val station: Int, val meters: Double)

    fun callsNear(point: GeoPoint): List<BusWalk> = callsByStop.flatMap { (stop, calls) ->
        val meters = metersBetween(stop.point.lat, stop.point.lng, point.lat, point.lng)
        if (meters <= walkableMeters) calls.map { BusWalk(it, meters) } else emptyList()
    }

    fun stationsNear(call: BusCall): List<StationNearby> = stationsByStop[call.stop].orEmpty()

    private fun stationsNear(stop: BusStopPlace, stations: List<RailStation>): List<StationNearby> =
        stations.mapIndexedNotNull { index, station ->
            val northSouthMeters = abs(stop.point.lat - station.point.lat) * METERS_PER_LATITUDE_DEGREE
            if (!station.supported || northSouthMeters > walkableMeters) return@mapIndexedNotNull null
            val meters = metersBetween(stop.point.lat, stop.point.lng, station.point.lat, station.point.lng)
            if (meters <= walkableMeters) StationNearby(index, meters) else null
        }
}
