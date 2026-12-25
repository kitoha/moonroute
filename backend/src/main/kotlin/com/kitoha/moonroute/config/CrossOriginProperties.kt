package com.kitoha.moonroute.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

@ConfigurationProperties("moonroute.cors")
class CrossOriginProperties(val allowedOrigins: List<String> = emptyList()) {
    init {
        val rejected = allowedOrigins.filterNot(::isBrowserOrigin)
        require(rejected.isEmpty()) {
            "CORS_ALLOWED_ORIGINS must list origins such as https://example.com, but contains $rejected"
        }
    }

    private fun isBrowserOrigin(text: String): Boolean {
        val uri = runCatching { URI(text) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        val port = if (uri.port == -1) "" else ":${uri.port}"
        val isSecure = uri.scheme == "https" && uri.port != HTTPS_PORT
        val isLocal = uri.scheme == "http" && uri.port != HTTP_PORT && host in LOCAL_HOSTS
        return (isSecure || isLocal) && text == "${uri.scheme}://${host.lowercase()}$port"
    }

    private companion object {
        const val HTTPS_PORT = 443
        const val HTTP_PORT = 80
        val LOCAL_HOSTS = setOf("localhost", "127.0.0.1")
    }
}
