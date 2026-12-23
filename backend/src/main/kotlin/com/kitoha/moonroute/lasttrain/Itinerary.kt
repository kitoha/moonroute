package com.kitoha.moonroute.lasttrain

interface Itinerary {
    val leaveBySec: Int
    val homeSec: Int
    val rideCount: Int

    val durationSec: Int get() = homeSec - leaveBySec
}

data class ItineraryChoice<T : Itinerary>(val recommended: T, val lastResort: T?)

private val latestThenFastest =
    compareBy<Itinerary> { it.leaveBySec }.thenByDescending { it.homeSec }.thenByDescending { it.rideCount }

fun <T : Itinerary> List<T>.chooseWithin(extraDurationSec: Int): ItineraryChoice<T> {
    val acceptableSec = minOf { it.durationSec } + extraDurationSec
    val recommended = filter { it.durationSec <= acceptableSec }.maxWith(latestThenFastest)
    val latest = maxWith(latestThenFastest)
    return ItineraryChoice(recommended, latest.takeIf { it.leaveBySec > recommended.leaveBySec })
}
