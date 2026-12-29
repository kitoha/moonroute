package com.kitoha.moonroute.config

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerExceptionResolver
import java.io.BufferedReader
import java.io.ByteArrayInputStream

private const val MAX_BODY_BYTES = 16 * 1024
private const val UNKNOWN_LENGTH = -1L
private const val AFTER_CROSS_ORIGIN_FILTER = Ordered.HIGHEST_PRECEDENCE + 10

@Component
@ConditionalOnWebApplication
@Order(AFTER_CROSS_ORIGIN_FILTER)
class RequestSizeFilter(
    @Qualifier("handlerExceptionResolver") private val exceptionResolver: HandlerExceptionResolver,
) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val declaredLength = request.contentLengthLong
        if (declaredLength > MAX_BODY_BYTES) return rejectTooLarge(request, response)
        if (declaredLength != UNKNOWN_LENGTH) return chain.doFilter(request, response)

        val body = request.inputStream.readNBytes(MAX_BODY_BYTES + 1)
        if (body.size > MAX_BODY_BYTES) return rejectTooLarge(request, response)
        chain.doFilter(RequestWithReadBody(request, body), response)
    }

    private fun rejectTooLarge(request: HttpServletRequest, response: HttpServletResponse) {
        exceptionResolver.resolveException(request, response, null, ApiException(ErrorCode.REQUEST_TOO_LARGE))
    }
}

private class RequestWithReadBody(request: HttpServletRequest, body: ByteArray) : HttpServletRequestWrapper(request) {
    private val stream = ReadBodyStream(body)

    override fun getInputStream(): ServletInputStream = stream

    override fun getReader(): BufferedReader = stream.bufferedReader(charset(characterEncoding ?: "UTF-8"))
}

private class ReadBodyStream(body: ByteArray) : ServletInputStream() {
    private val bytes = ByteArrayInputStream(body)

    override fun read(): Int = bytes.read()

    override fun read(target: ByteArray, offset: Int, length: Int): Int = bytes.read(target, offset, length)

    override fun isFinished(): Boolean = bytes.available() == 0

    override fun isReady(): Boolean = true

    override fun setReadListener(listener: ReadListener) = throw UnsupportedOperationException()
}
