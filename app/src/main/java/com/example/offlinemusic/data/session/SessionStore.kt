package com.example.offlinemusic.data.session

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "trackbox_session")

data class SessionData(
    val artistId: Long? = null,
    val nickname: String? = null,
    val isLoggedIn: Boolean = false
)

class SessionStore(private val context: Context) {

    val session: Flow<SessionData> = context.sessionDataStore.data.map { preferences ->
        SessionData(
            artistId = preferences[ARTIST_ID],
            nickname = preferences[NICKNAME],
            isLoggedIn = preferences[IS_LOGGED_IN] ?: false
        )
    }

    suspend fun saveSession(artistId: Long, nickname: String) {
        context.sessionDataStore.edit { preferences ->
            preferences[ARTIST_ID] = artistId
            preferences[NICKNAME] = nickname
            preferences[IS_LOGGED_IN] = true
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { preferences ->
            preferences.remove(ARTIST_ID)
            preferences.remove(NICKNAME)
            preferences[IS_LOGGED_IN] = false
        }
    }

    private companion object {
        val ARTIST_ID = longPreferencesKey("artist_id")
        val NICKNAME = stringPreferencesKey("nickname")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
    }
}
