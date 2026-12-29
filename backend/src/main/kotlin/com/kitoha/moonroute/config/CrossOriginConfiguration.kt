package com.kitoha.moonroute.config

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.http.HttpHeaders
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.web.filter.CorsFilter
import java.time.Duration

private val PREFLIGHT_CACHE_TIME = Duration.ofHours(1)

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CrossOriginProperties::class)
class CrossOriginConfiguration {
    @Bean
    fun crossOriginFilter(properties: CrossOriginProperties): FilterRegistrationBean<CorsFilter> {
        val policy = CorsConfiguration().apply {
            allowedOrigins = properties.allowedOrigins
            allowedMethods = listOf("GET", "POST", "PATCH", "DELETE")
            allowedHeaders = listOf(HttpHeaders.CONTENT_TYPE, "X-Edit-Token", "X-Owner-Token")
            exposedHeaders = listOf(HttpHeaders.RETRY_AFTER)
            allowCredentials = false
            setMaxAge(PREFLIGHT_CACHE_TIME)
        }
        val policies = UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/api/**", policy) }
        return FilterRegistrationBean(CorsFilter(policies)).apply { order = Ordered.HIGHEST_PRECEDENCE }
    }
}
