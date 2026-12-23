package com.kitoha.moonroute.error

class ApiException(val code: ErrorCode) : RuntimeException(code.name)
