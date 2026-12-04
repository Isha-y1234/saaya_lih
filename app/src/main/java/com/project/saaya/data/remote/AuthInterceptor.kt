package com.project.saaya.data.remote

import com.project.saaya.data.auth.SessionManager
import com.project.saaya.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val sessions: SessionManager,
    private val localBackendEnabled: Boolean = BuildConfig.DEBUG && BuildConfig.LOCAL_EMULATOR_BACKEND
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = sessions.current
        // Authorize only the selected backend origin, never both environments at once.
        val trustedOrigin = if (BuildConfig.DEBUG && localBackendEnabled) {
            request.url.scheme == "http" && request.url.host == "10.0.2.2" && request.url.port == 8000
        } else {
            request.url.scheme == "https" && request.url.host == "narikavach-backend.onrender.com" && request.url.port == 443
        }
        // Never attach a session token to a foreign host or the Google token exchange.
        val authenticatedRequest = if (session != null &&
            trustedOrigin &&
            request.url.encodedPath != "/users/google" &&
            request.header("Authorization") == null) {
            request.newBuilder().header("Authorization", "Bearer ${session.token}").build()
        } else request
        val response = chain.proceed(authenticatedRequest)
        if (response.code == 401 && session != null &&
            authenticatedRequest.header("Authorization") == "Bearer ${session.token}") {
            sessions.invalidate(session.token)
        }
        return response
    }
}
