package com.actionpulse.app.core.network

import com.actionpulse.app.core.security.EncryptedTokenStore
import com.actionpulse.app.data.remote.GitHubApiService
import com.actionpulse.app.data.remote.GitHubOAuthService
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class NetworkModule(
    private val tokenStore: EncryptedTokenStore,
    val rateLimitTracker: RateLimitTracker = RateLimitTracker()
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }

    val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val token = tokenStore.getToken()
            val reqBuilder = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                .header("User-Agent", USER_AGENT)
            if (!token.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }
            chain.proceed(reqBuilder.build())
        }
        .addInterceptor(RateLimitInterceptor(rateLimitTracker))
        .build()

    // Does NOT auto-follow redirects so we never leak GitHub Bearer tokens to S3/Azure pre-signed URLs.
    val redirectSafeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(RateLimitInterceptor(rateLimitTracker))
        .build()

    private val oauthClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .build()
            chain.proceed(req)
        }
        .build()

    val apiService: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl(GITHUB_API_BASE_URL)
            .client(apiClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubApiService::class.java)
    }

    val oauthService: GitHubOAuthService by lazy {
        Retrofit.Builder()
            .baseUrl(GITHUB_OAUTH_BASE_URL)
            .client(oauthClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubOAuthService::class.java)
    }

    /**
     * Executes a GET request with optional GitHub Bearer token and follows HTTP 301/302/303/307/308
     * redirects without forwarding the Authorization header to external storage hosts.
     */
    fun executeWithSafeRedirect(
        url: String,
        accept: String = "*/*",
        includeAuth: Boolean = true
    ): Response {
        var currentUrl = url
        var sendAuth = includeAuth
        var redirects = 0

        while (true) {
            val builder = Request.Builder()
                .url(currentUrl)
                .header("Accept", accept)
                .header("User-Agent", USER_AGENT)
            if (sendAuth) {
                builder.header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                tokenStore.getToken()?.takeIf { it.isNotBlank() }?.let {
                    builder.header("Authorization", "Bearer $it")
                }
            }
            val response = redirectSafeClient.newCall(builder.build()).execute()
            val code = response.code
            if (code in REDIRECT_CODES && redirects < MAX_REDIRECTS) {
                val location = response.header("Location")
                if (!location.isNullOrBlank()) {
                    val resolved = response.request.url.resolve(location)
                    if (resolved != null) {
                        val sameHost = resolved.host.equals(response.request.url.host, ignoreCase = true)
                        response.close()
                        currentUrl = resolved.toString()
                        sendAuth = sendAuth && sameHost
                        redirects++
                        continue
                    }
                }
            }
            return response
        }
    }

    companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com/"
        const val GITHUB_OAUTH_BASE_URL = "https://github.com/"
        const val GITHUB_API_VERSION = "2022-11-28"
        const val USER_AGENT = "ActionPulse-Android/1.0"
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
