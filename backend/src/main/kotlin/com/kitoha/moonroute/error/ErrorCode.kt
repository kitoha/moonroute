package com.kitoha.moonroute.error

import org.springframework.http.HttpStatus

enum class ErrorCode(val status: HttpStatus) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    MEETING_NOT_FOUND(HttpStatus.NOT_FOUND),
    PARTICIPANT_NOT_FOUND(HttpStatus.NOT_FOUND),
    MEETING_FULL(HttpStatus.CONFLICT),
    MEETING_EXPIRED(HttpStatus.GONE),
}
