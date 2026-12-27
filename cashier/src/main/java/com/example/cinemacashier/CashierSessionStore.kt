package com.example.cinemacashier

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cinema.shared.security.TokenCipher
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.cashierSessionStore by preferencesDataStore(name = "cashier_session")

internal interface CashierSessionStore {
    suspend fun load(): Credentials?
    suspend fun save(credentials: Credentials)
    suspend fun clear()
}

internal class EncryptedCashierSessionStore(context: Context) : CashierSessionStore {
    private val dataStore = context.applicationContext.cashierSessionStore
    private val sessionKey = stringPreferencesKey("credentials")
    private val cipher by lazy { TokenCipher("CinemaCashierTokenKey") }
    private val gson = Gson()

    override suspend fun load(): Credentials? {
        val encrypted = dataStore.data.first()[sessionKey] ?: return null
        return withContext(Dispatchers.IO) {
            val json = cipher.decrypt(encrypted) ?: return@withContext null
            val saved = try {
                gson.fromJson(json, SavedSession::class.java)
            } catch (_: JsonParseException) {
                null
            }
            saved?.takeIf { it.serverUrl == BuildConfig.SERVER_URL }?.credentials
        }
    }

    override suspend fun save(credentials: Credentials) {
        val encrypted = withContext(Dispatchers.IO) {
            cipher.encrypt(gson.toJson(SavedSession(BuildConfig.SERVER_URL, credentials)))
        }
        dataStore.edit { it[sessionKey] = encrypted }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(sessionKey) }
    }

    private data class SavedSession(val serverUrl: String, val credentials: Credentials)
}
