package com.kitoha.moonroute.busdata

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/internal/bus-data")
class BusDataController(private val collector: BusDataCollector) {
    @PostMapping("/collect")
    fun collect(
        @RequestParam(defaultValue = "100") @Min(1) @Max(900) limit: Int,
        @RequestParam(defaultValue = "false") fresh: Boolean,
    ): CollectReport = collector.collect(limit, fresh)
}
