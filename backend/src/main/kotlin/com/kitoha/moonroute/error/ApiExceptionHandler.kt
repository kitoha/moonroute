package com.kitoha.moonroute.error

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.time.Duration

@RestControllerAdvice
class ApiExceptionHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler
    fun handleApiException(exception: ApiException): ResponseEntity<ProblemDetail> {
        val response = ResponseEntity.status(exception.code.status)
        exception.retryAfter?.let { response.header(HttpHeaders.RETRY_AFTER, secondsRoundedUp(it).toString()) }
        return response.body(problemOf(exception.code))
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problemWithoutRejectedValue =
            if (statusCode.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
                problemOf(ErrorCode.INVALID_REQUEST)
            } else {
                ProblemDetail.forStatus(statusCode)
            }
        return super.handleExceptionInternal(ex, problemWithoutRejectedValue, headers, statusCode, request)
    }

    private fun secondsRoundedUp(duration: Duration): Long = duration.plusSeconds(1).minusNanos(1).toSeconds()

    private fun problemOf(code: ErrorCode): ProblemDetail =
        ProblemDetail.forStatus(code.status).apply { setProperty("code", code.name) }
}
