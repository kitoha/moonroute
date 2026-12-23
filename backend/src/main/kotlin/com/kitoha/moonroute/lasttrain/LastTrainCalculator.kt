package com.kitoha.moonroute.lasttrain

interface LastTrainCalculator {
    fun calculate(query: LastTrainQuery): LastTrainResult
}
