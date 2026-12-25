package com.kitoha.moonroute.timetable

import kotlin.math.max
import kotlin.math.roundToInt

object TransferPlanner {
    private const val DEFAULT_WALK_SEC = 240
    private const val MAX_TRANSFER_METERS = 700.0
    private const val WALKING_METERS_PER_SECOND = 1.2
    private const val DETOUR_FACTOR = 1.3

    data class PlannedTransfer(
        val from: StationLocation,
        val to: StationLocation,
        val walkSec: Int,
        val measured: Boolean,
    )

    fun plan(stations: List<StationLocation>, measuredWalks: List<TransferWalk>): List<PlannedTransfer> {
        val measured = measuredWalks.associate { it.key() to it.walkSec }
        return stations
            .filter { ServiceScope.isServed(it.line, it.name) }
            .groupBy { StationNames.transferName(it.name) }
            .values
            .flatMap { sameNamed ->
                sameNamed.flatMap { from ->
                    sameNamed
                        .filter { it.line != from.line && from.metersTo(it) <= MAX_TRANSFER_METERS }
                        .map { to -> toTransfer(from, to, measured) }
                }
            }
    }

    private fun toTransfer(
        from: StationLocation,
        to: StationLocation,
        measured: Map<Triple<MetroLine, MetroLine, String>, Int>,
    ): PlannedTransfer {
        val name = StationNames.transferName(from.name)
        val walkSec = measured[Triple(from.line, to.line, name)] ?: measured[Triple(to.line, from.line, name)]
        return PlannedTransfer(from, to, walkSec ?: estimateWalkSec(from, to), walkSec != null)
    }

    private fun estimateWalkSec(from: StationLocation, to: StationLocation): Int =
        max(DEFAULT_WALK_SEC, (from.metersTo(to) * DETOUR_FACTOR / WALKING_METERS_PER_SECOND).roundToInt())

    private fun TransferWalk.key() = Triple(fromLine, toLine, StationNames.transferName(stationName))
}
