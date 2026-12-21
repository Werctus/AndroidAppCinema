package com.example.cinemaclient.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cinemaclient.util.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = Constants.PREFS_NAME)

data class UserProfileLocal(
    val email: String?,
    val firstName: String?,
    val lastName: String?,
    val role: String?
)

@Singleton
class TokenManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager
) {
    private val tokenKey = stringPreferencesKey(Constants.KEY_AUTH_TOKEN)
    private val refreshTokenKey = stringPreferencesKey("refresh_token")
    private val roleKey = stringPreferencesKey(Constants.KEY_USER_ROLE)
    private val userIdKey = longPreferencesKey("user_id")
    private val emailKey = stringPreferencesKey("user_email")
    private val firstNameKey = stringPreferencesKey("user_first_name")
    private val lastNameKey = stringPreferencesKey("user_last_name")

    val authToken: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[tokenKey]?.let { cryptoManager.decrypt(it) }
    }

    suspend fun saveAuthData(
        token: String,
        userId: Long?,
        role: String?,
        email: String? = null,
        firstName: String? = null,
        lastName: String? = null,
        refreshToken: String? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[tokenKey] = cryptoManager.encrypt(token)
            refreshToken?.let { prefs[refreshTokenKey] = cryptoManager.encrypt(it) }
            userId?.let { prefs[userIdKey] = it }
            role?.let { prefs[roleKey] = it }
            email?.let { prefs[emailKey] = it }
            firstName?.let { prefs[firstNameKey] = it }
            lastName?.let { prefs[lastNameKey] = it }
        }
    }

    suspend fun getToken(): String? {
        val raw = context.dataStore.data.first()[tokenKey] ?: return null
        return cryptoManager.decrypt(raw)
    }

    suspend fun getRefreshToken(): String? {
        val raw = context.dataStore.data.first()[refreshTokenKey] ?: return null
        return cryptoManager.decrypt(raw)
    }

    suspend fun getRole(): String? {
        return context.dataStore.data.first()[roleKey]
    }

    suspend fun updateUserProfile(
        role: String?,
        email: String?,
        firstName: String?,
        lastName: String?
    ) {
        context.dataStore.edit { prefs ->
            role?.let { prefs[roleKey] = it }
            email?.let { prefs[emailKey] = it }
            firstName?.let { prefs[firstNameKey] = it }
            lastName?.let { prefs[lastNameKey] = it }
        }
    }

    suspend fun getUserProfile(): UserProfileLocal {
        val prefs = context.dataStore.data.first()
        return UserProfileLocal(
            email = prefs[emailKey],
            firstName = prefs[firstNameKey],
            lastName = prefs[lastNameKey],
            role = prefs[roleKey]
        )
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}
