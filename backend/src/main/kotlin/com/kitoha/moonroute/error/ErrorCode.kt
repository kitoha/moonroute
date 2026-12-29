package com.kitoha.moonroute.error

import org.springframework.http.HttpStatus

enum class ErrorCode(val status: HttpStatus) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    MEETING_NOT_FOUND(HttpStatus.NOT_FOUND),
    PARTICIPANT_NOT_FOUND(HttpStatus.NOT_FOUND),
    MEETING_FULL(HttpStatus.CONFLICT),
    MEETING_HAS_PARTICIPANTS(HttpStatus.CONFLICT),
    MEETING_EXPIRED(HttpStatus.GONE),
    REQUEST_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    DAILY_MEETING_LIMIT(HttpStatus.TOO_MANY_REQUESTS),
    BUS_DATA_BUSY(HttpStatus.CONFLICT),
    CALCULATION_BUSY(HttpStatus.SERVICE_UNAVAILABLE),
}
