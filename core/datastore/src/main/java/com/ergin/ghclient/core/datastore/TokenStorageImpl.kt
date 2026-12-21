package com.ergin.ghclient.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ergin.ghclient.core.domain.model.AccessToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

class TokenStorageImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : TokenStorage {

    private val accessTokenKey = stringPreferencesKey(KEY_ACCESS_TOKEN)

    override val tokenFlow: Flow<AccessToken?> = dataStore.data.map { preferences ->
        val storedValue = preferences[accessTokenKey] ?: return@map null
        val tokenValue = if (TokenCipher.isEncrypted(storedValue)) {
            TokenCipher.decrypt(storedValue) ?: return@map null
        } else {
            val encryptedValue = TokenCipher.encrypt(storedValue)
            dataStore.edit { currentPreferences ->
                if (currentPreferences[accessTokenKey] == storedValue) {
                    currentPreferences[accessTokenKey] = encryptedValue
                }
            }
            storedValue
        }
        AccessToken(tokenValue)
    }

    override suspend fun saveToken(token: AccessToken) {
        val encryptedValue = TokenCipher.encrypt(token.value)
        dataStore.edit { preferences ->
            preferences[accessTokenKey] = encryptedValue
        }
    }

    override suspend fun clearToken() {
        dataStore.edit { preferences ->
            preferences.remove(accessTokenKey)
        }
    }

    override fun getTokenSync(): AccessToken? = runBlocking {
        tokenFlow.firstOrNull()
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
    }
}
