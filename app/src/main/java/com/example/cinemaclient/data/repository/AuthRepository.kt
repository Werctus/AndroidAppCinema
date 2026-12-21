package com.example.cinemaclient.data.repository

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.local.TokenManager
import com.example.cinemaclient.data.model.AuthResponse
import com.example.cinemaclient.data.model.LoginRequest
import com.example.cinemaclient.data.model.RegisterRequest
import com.example.cinemaclient.data.model.UserResponse
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: CinemaApi,
    private val tokenManager: TokenManager
) {
    suspend fun login(email: String, password: String): Result<AuthResponse> {
        return try {
            val response = api.login(LoginRequest(email, password))
            tokenManager.saveAuthData(
                token = response.token,
                userId = response.userId,
                role = response.role,
                email = response.email ?: email,
                firstName = response.firstName,
                lastName = response.lastName,
                refreshToken = response.refreshToken
            )
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun register(
        email: String,
        password: String,
        firstName: String?,
        lastName: String?
    ): Result<UserResponse> {
        return try {
            val response = api.register(RegisterRequest(email, password, firstName, lastName))
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    val authToken: Flow<String?> = tokenManager.authToken

    suspend fun getToken(): String? = tokenManager.getToken()

    suspend fun getUserProfile() = tokenManager.getUserProfile()

    suspend fun refreshUserProfile(): com.example.cinemaclient.data.local.UserProfileLocal {
        return try {
            val me = api.getMe()
            tokenManager.updateUserProfile(
                role = me.role,
                email = me.email,
                firstName = me.firstName,
                lastName = me.lastName
            )
            tokenManager.getUserProfile()
        } catch (_: Exception) {
            tokenManager.getUserProfile()
        }
    }

    suspend fun logoutOtherDevices(): Result<AuthResponse> {
        return try {
            val response = api.logoutOtherDevices()
            tokenManager.saveAuthData(
                token = response.token,
                userId = response.userId,
                role = response.role,
                email = response.email,
                firstName = response.firstName,
                lastName = response.lastName,
                refreshToken = response.refreshToken
            )
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logout() {
        tokenManager.clear()
    }
}
