package com.actionpulse.app.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Response

data class RateLimitInfo(
    val remaining: Int,
    val limit: Int,
    val resetEpochSeconds: Long
)

class RateLimitTracker {
    private val _state = MutableStateFlow<RateLimitInfo?>(null)
    val state: StateFlow<RateLimitInfo?> = _state.asStateFlow()

    fun update(remaining: Int, limit: Int, resetEpochSeconds: Long) {
        _state.value = RateLimitInfo(remaining, limit, resetEpochSeconds)
    }

    fun clear() {
        _state.value = null
    }
}

class RateLimitInterceptor(
    private val tracker: RateLimitTracker
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull()
        val limit = response.header("X-RateLimit-Limit")?.toIntOrNull()
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull() ?: 0L
        if (remaining != null && limit != null) {
            tracker.update(remaining, limit, reset)
        }
        return response
    }
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T, val headers: Map<String, String> = emptyMap()) : ApiResult<T>()
    data class Error(val message: String, val code: Int? = null) : ApiResult<Nothing>()
}

object GitHubErrorMapper {
    fun mapHttpError(code: Int, bodyMessage: String?): String {
        val detail = bodyMessage?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return when (code) {
            401 -> "Authentication failed. Check your GitHub token or sign in again."
            403 -> if (bodyMessage?.contains("rate limit", ignoreCase = true) == true) {
                "GitHub API rate limit reached. Wait for reset and retry."
            } else {
                "Permission denied (403). Ensure your token has repo and workflow access$detail."
            }
            404 -> "Not found (404). The repository, workflow, or resource may be private or deleted."
            422 -> "Request rejected by GitHub (422)$detail."
            in 500..599 -> "GitHub server error ($code). Please retry shortly."
            else -> "GitHub API error ($code)$detail."
        }
    }

    fun mapThrowable(t: Throwable): String {
        val msg = t.message?.takeIf { it.isNotBlank() }
        return when (t) {
            is java.net.UnknownHostException -> "No internet connection or unable to reach GitHub."
            is java.net.SocketTimeoutException -> "Connection to GitHub timed out. Check your network and retry."
            is java.io.IOException -> "Network error: ${msg ?: "unable to reach GitHub"}"
            else -> msg ?: "Unexpected error occurred."
        }
    }
}
