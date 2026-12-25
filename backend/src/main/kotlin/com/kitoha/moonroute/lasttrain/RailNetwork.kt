package com.kitoha.moonroute.lasttrain

data class RailStation(val id: Long, val line: String, val name: String, val point: GeoPoint, val supported: Boolean)

data class StationTransfer(val fromStationId: Long, val toStationId: Long, val walkSec: Int)

data class TrainStop(val stationId: Long, val arrivalSec: Int?, val departureSec: Int?)

data class Ride(val train: Int, val sequence: Int, val from: Int, val to: Int, val departSec: Int, val arriveSec: Int)

data class Walk(val station: Int, val walkSec: Int)

class RailNetwork(val stations: List<RailStation>, transfers: List<StationTransfer>, trains: List<List<TrainStop>>) {
    private val indexById = stations.withIndex().associate { (index, station) -> station.id to index }
    private val approachesByStation: List<List<Walk>> =
        transfers
            .groupBy({ indexById.getValue(it.toStationId) }) { Walk(indexById.getValue(it.fromStationId), it.walkSec) }
            .let { approaches -> stations.indices.map { approaches[it].orEmpty() } }

    val trainCount: Int = trains.size
    val ridesFromLatest: List<Ride> =
        trains
            .flatMapIndexed(::toRides)
            .sortedWith(compareByDescending<Ride> { it.departSec }.thenByDescending { it.sequence })

    fun approachesTo(station: Int): List<Walk> = approachesByStation[station]

    private fun toRides(train: Int, stops: List<TrainStop>): List<Ride> =
        stops.zipWithNext().mapIndexed { sequence, (from, to) ->
            Ride(
                train = train,
                sequence = sequence,
                from = indexById.getValue(from.stationId),
                to = indexById.getValue(to.stationId),
                departSec = requireNotNull(from.departureSec ?: from.arrivalSec),
                arriveSec = requireNotNull(to.arrivalSec ?: to.departureSec),
            )
        }
}
