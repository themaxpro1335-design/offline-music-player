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
    val isLoggedIn: Boolean = false,
    val remoteArtistId: String? = null,
    val cloudToken: String? = null
)

class SessionStore(private val context: Context) {

    val session: Flow<SessionData> = context.sessionDataStore.data.map { preferences ->
        SessionData(
            artistId = preferences[ARTIST_ID],
            nickname = preferences[NICKNAME],
            isLoggedIn = preferences[IS_LOGGED_IN] ?: false,
            remoteArtistId = preferences[REMOTE_ARTIST_ID],
            cloudToken = preferences[CLOUD_TOKEN]
        )
    }

    suspend fun saveSession(artistId: Long, nickname: String, remoteArtistId: String? = null, cloudToken: String? = null) {
        context.sessionDataStore.edit { preferences ->
            preferences[ARTIST_ID] = artistId
            preferences[NICKNAME] = nickname
            preferences[IS_LOGGED_IN] = true
            if (remoteArtistId != null) preferences[REMOTE_ARTIST_ID] = remoteArtistId else preferences.remove(REMOTE_ARTIST_ID)
            if (cloudToken != null) preferences[CLOUD_TOKEN] = cloudToken else preferences.remove(CLOUD_TOKEN)
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { preferences ->
            preferences.remove(ARTIST_ID)
            preferences.remove(NICKNAME)
            preferences[IS_LOGGED_IN] = false
            preferences.remove(REMOTE_ARTIST_ID)
            preferences.remove(CLOUD_TOKEN)
        }
    }

    private companion object {
        val ARTIST_ID = longPreferencesKey("artist_id")
        val NICKNAME = stringPreferencesKey("nickname")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val REMOTE_ARTIST_ID = stringPreferencesKey("remote_artist_id")
        val CLOUD_TOKEN = stringPreferencesKey("cloud_token")
    }
}
