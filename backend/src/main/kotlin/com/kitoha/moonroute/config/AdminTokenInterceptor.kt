package com.kitoha.moonroute.config

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.security.MessageDigest

@Component
class AdminTokenInterceptor(@Value("\${moonroute.admin-token}") private val adminToken: String) :
    HandlerInterceptor,
    WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(this).addPathPatterns("/internal/**")
    }

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (!isAdmin(request.getHeader("X-Admin-Token"))) throw ApiException(ErrorCode.UNAUTHORIZED)
        return true
    }

    private fun isAdmin(token: String?): Boolean {
        if (adminToken.isBlank() || token == null) return false
        return MessageDigest.isEqual(sha256(token), sha256(adminToken))
    }

    private fun sha256(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
}
