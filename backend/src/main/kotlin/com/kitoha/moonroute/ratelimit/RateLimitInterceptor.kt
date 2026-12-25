package com.kitoha.moonroute.ratelimit

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.HandlerMapping
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Component
@EnableConfigurationProperties(RateLimitProperties::class)
class RateLimitInterceptor(
    private val counter: RequestCounter,
    private val sharedCounter: SharedRequestCounter,
    private val properties: RateLimitProperties,
) : HandlerInterceptor,
    WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        if (properties.enabled) registry.addInterceptor(this).addPathPatterns("/api/**")
    }

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val pathPattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)?.toString()
        val kind = RequestKind.of(request.method, pathPattern)
        val networks = ClientAddress.networksFromNarrowest(request, properties.trustedProxyCount)
        val isAllowed = networks.all { counter.isWithinLimit(it, kind) } &&
            (!kind.isSharedAcrossServers || networks.all { sharedCounter.isWithinLimit(it, kind) })
        if (!isAllowed) {
            response.setHeader(HttpHeaders.RETRY_AFTER, counter.secondsUntilReset().toString())
            throw ApiException(ErrorCode.TOO_MANY_REQUESTS)
        }
        return true
    }
}
