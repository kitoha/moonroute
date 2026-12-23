package com.kitoha.moonroute.busdata

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/internal/bus-data")
class BusDataController(private val collector: BusDataCollector, private val loader: BusDataLoader) {
    @PostMapping("/collect")
    fun collect(
        @RequestParam(defaultValue = "100") @Min(1) @Max(900) limit: Int,
        @RequestParam(defaultValue = "false") fresh: Boolean,
    ): CollectReport = collector.collect(limit, fresh)

    @PostMapping("/load")
    fun load(@RequestParam(defaultValue = "false") allowMissing: Boolean): ResponseEntity<LoadReport> {
        val report = loader.load(allowMissing)
        return ResponseEntity.status(if (report.loaded) HttpStatus.OK else HttpStatus.CONFLICT).body(report)
    }
}
