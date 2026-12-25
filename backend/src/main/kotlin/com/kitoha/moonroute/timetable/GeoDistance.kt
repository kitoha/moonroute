package com.kitoha.moonroute.timetable

import kotlin.math.cos
import kotlin.math.hypot

private const val EARTH_RADIUS_METERS = 6_371_000.0

fun metersBetween(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Double {
    val eastward = Math.toRadians(toLng - fromLng) * cos(Math.toRadians((fromLat + toLat) / 2))
    val northward = Math.toRadians(toLat - fromLat)
    return EARTH_RADIUS_METERS * hypot(eastward, northward)
}

fun StationLocation.metersTo(other: StationLocation): Double = metersBetween(lat, lng, other.lat, other.lng)
