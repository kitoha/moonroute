package com.kitoha.moonroute.error

import java.time.Duration

class ApiException(val code: ErrorCode, val retryAfter: Duration? = null) : RuntimeException(code.name)
