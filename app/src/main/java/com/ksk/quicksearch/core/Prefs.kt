package com.ksk.quicksearch.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.kskStore: DataStore<Preferences> by preferencesDataStore(name = "ksk_prefs")

data class AppSettings(
    val notionToken: String = "",
    val driveAccessToken: String = "",
    val driveRefreshToken: String = "",
    val driveClientId: String = "",
    val driveClientSecret: String = "",
    /** v1.1.4: 드라이브에서 찾을 북마크 파일 이름(비어 있으면 bookmarks.html). */
    val bookmarkFileName: String = ""
) {
    val hasDriveCredentials: Boolean
        get() = driveAccessToken.isNotBlank() ||
            (driveRefreshToken.isNotBlank() && driveClientId.isNotBlank())
}

object Prefs {
    private val NOTION_TOKEN = stringPreferencesKey("notion_token")
    private val DRIVE_ACCESS = stringPreferencesKey("drive_access_token")
    private val DRIVE_REFRESH = stringPreferencesKey("drive_refresh_token")
    private val DRIVE_CLIENT_ID = stringPreferencesKey("drive_client_id")
    private val DRIVE_CLIENT_SECRET = stringPreferencesKey("drive_client_secret")
    private val BOOKMARK_FILE_NAME = stringPreferencesKey("bookmark_file_name")

    suspend fun settings(context: Context): AppSettings {
        val prefs = context.kskStore.data.first()
        return AppSettings(
            notionToken = prefs[NOTION_TOKEN].orEmpty(),
            driveAccessToken = prefs[DRIVE_ACCESS].orEmpty(),
            driveRefreshToken = prefs[DRIVE_REFRESH].orEmpty(),
            driveClientId = prefs[DRIVE_CLIENT_ID].orEmpty(),
            driveClientSecret = prefs[DRIVE_CLIENT_SECRET].orEmpty(),
            bookmarkFileName = prefs[BOOKMARK_FILE_NAME].orEmpty()
        )
    }

    suspend fun save(context: Context, settings: AppSettings) {
        context.kskStore.edit { prefs ->
            prefs[NOTION_TOKEN] = settings.notionToken
            prefs[DRIVE_ACCESS] = settings.driveAccessToken
            prefs[DRIVE_REFRESH] = settings.driveRefreshToken
            prefs[DRIVE_CLIENT_ID] = settings.driveClientId
            prefs[DRIVE_CLIENT_SECRET] = settings.driveClientSecret
            prefs[BOOKMARK_FILE_NAME] = settings.bookmarkFileName
        }
    }

    suspend fun setDriveAccessToken(context: Context, token: String) {
        context.kskStore.edit { prefs -> prefs[DRIVE_ACCESS] = token }
    }
}
