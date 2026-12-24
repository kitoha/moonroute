package com.kitoha.moonroute.ratelimit

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("moonroute.rate-limit")
class RateLimitProperties(val enabled: Boolean, val trustedProxyCount: Int)
