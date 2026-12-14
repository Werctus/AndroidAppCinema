package com.example.cinemaclient.di

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.local.TokenManager
import com.example.cinemaclient.data.model.RefreshTokenRequest
import dagger.Lazy
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokenManager: TokenManager,
    private val apiLazy: Lazy<CinemaApi>
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.startsWith("/api/auth/login") ||
            path.startsWith("/api/auth/register") ||
            path.startsWith("/api/auth/refresh")
        ) {
            return null
        }

        // Не зацикливаемся при повторном 401
        if (responseCount(response) >= 2) {
            runBlocking { tokenManager.clear() }
            return null
        }

        val refreshToken = runBlocking { tokenManager.getRefreshToken() } ?: return null

        return try {
            val refreshed = runBlocking {
                apiLazy.get().refresh(RefreshTokenRequest(refreshToken))
            }
            runBlocking {
                tokenManager.saveAuthData(
                    token = refreshed.token,
                    userId = refreshed.userId,
                    role = refreshed.role,
                    email = refreshed.email,
                    firstName = refreshed.firstName,
                    lastName = refreshed.lastName,
                    refreshToken = refreshed.refreshToken
                )
            }
            response.request.newBuilder()
                .header("Authorization", "Bearer ${refreshed.token}")
                .build()
        } catch (e: Exception) {
            runBlocking { tokenManager.clear() }
            null
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
