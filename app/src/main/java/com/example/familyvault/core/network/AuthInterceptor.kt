package com.example.familyvault.core.network

import com.example.familyvault.BuildConfig
import com.example.familyvault.core.session.SessionStore
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Inject
import javax.inject.Singleton

private val apiHost = BuildConfig.API_BASE_URL.toHttpUrl().host

/** Adds the access token to every request sent to our own backend (API calls and images). */
@Singleton
class AuthInterceptor @Inject constructor(private val session: SessionStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = session.accessToken
        if (token == null || request.url.host != apiHost || request.header("Authorization") != null) {
            return chain.proceed(request)
        }
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }
}

/**
 * When the short-lived access token expires (HTTP 401), swap the refresh token for a new pair
 * and retry once. If the refresh token is also rejected, the user is logged out.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val session: SessionStore,
    private val refreshApi: RefreshApi,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        val sentHeader = response.request.header("Authorization") ?: return null
        if (responseCount(response) >= 2) return null

        synchronized(this) {
            val current = session.accessToken
            // Another request already refreshed while we were waiting: just retry with the new token.
            if (current != null && "Bearer $current" != sentHeader) {
                return response.request.newBuilder().header("Authorization", "Bearer $current").build()
            }
            val refresh = session.refreshToken ?: return null
            val result = try {
                refreshApi.refresh(RefreshRequest(refresh)).execute()
            } catch (e: Exception) {
                return null // offline: keep the session, the call simply fails
            }
            val tokens = result.body()
            if (!result.isSuccessful || tokens == null) {
                if (result.code() == 401) session.expireSession()
                return null
            }
            session.saveTokens(tokens.accessToken, tokens.refreshToken)
            return response.request.newBuilder().header("Authorization", "Bearer ${tokens.accessToken}").build()
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) { count++; prior = prior.priorResponse }
        return count
    }
}
