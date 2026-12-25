package com.kitoha.moonroute.timetable

const val SECONDS_PER_DAY = 86_400
const val EVENING_START_SEC = 20 * 3_600
private const val SERVICE_DAY_START_SEC = 3 * 3_600

private val clockPattern = Regex("(\\d{1,2})\\s*:\\s*(\\d{2})(?:\\s*:\\s*(\\d{2}))?")

fun parseClock(text: String): Int? {
    val match = clockPattern.find(text) ?: return null
    val (hour, minute, second) = match.destructured
    return hour.toInt() * 3_600 + minute.toInt() * 60 + (second.toIntOrNull() ?: 0)
}

fun List<ParsedStop>.onServiceDay(): List<ParsedStop> = map {
    it.copy(arrivalSec = it.arrivalSec?.let(::afterMidnight), departureSec = it.departureSec?.let(::afterMidnight))
}

private fun afterMidnight(sec: Int): Int = if (sec < SERVICE_DAY_START_SEC) sec + SECONDS_PER_DAY else sec

fun List<ParsedStop>.runsForward(): Boolean {
    val times = flatMap { listOfNotNull(it.arrivalSec, it.departureSec) }
    return times.zipWithNext().all { (earlier, later) -> earlier <= later }
}
