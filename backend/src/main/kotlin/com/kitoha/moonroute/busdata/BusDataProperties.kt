package com.kitoha.moonroute.busdata

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties("moonroute.bus-data")
class BusDataProperties(
    val baseUrl: String,
    val serviceKey: String,
    val connectTimeout: Duration,
    val readTimeout: Duration,
    val retryDelay: Duration,
)
