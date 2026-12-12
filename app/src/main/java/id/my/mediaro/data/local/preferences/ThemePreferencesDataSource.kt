package id.my.mediaro.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import id.my.mediaro.domain.model.DownloadQuality
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
internal val THEME_PALETTE_KEY = stringPreferencesKey("theme_palette")
internal val SMART_QUALITY_KEY = booleanPreferencesKey("smart_quality")
internal val CLIPBOARD_DETECTION_ENABLED_KEY = booleanPreferencesKey("clipboard_detection_enabled")
internal val SAVE_TO_GALLERY_KEY = booleanPreferencesKey("save_to_gallery")
internal val DOWNLOAD_QUALITY_KEY = stringPreferencesKey("download_quality")
internal val SAVE_TREE_URI_KEY = stringPreferencesKey("save_tree_uri")
internal val LAST_UPDATE_CHECK_EPOCH_MILLIS_KEY = longPreferencesKey("last_update_check_epoch_millis")
internal val TIKTOK_THIRD_PARTY_NOTICE_ACKNOWLEDGED_KEY =
    booleanPreferencesKey("tiktok_third_party_notice_acknowledged")

class ThemePreferencesDataSource(
    private val dataStore: DataStore<Preferences>,
) {
    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    val themeMode: Flow<ThemeMode> = preferences.map { values ->
        ThemeMode.fromStorageValue(values[THEME_MODE_KEY])
    }

    val themePalette: Flow<ThemePalette> = preferences.map { values ->
        ThemePalette.fromStorageValue(values[THEME_PALETTE_KEY])
    }

    val smartQuality: Flow<Boolean> = preferences.map { values ->
        values[SMART_QUALITY_KEY] ?: true
    }

    val clipboardDetectionEnabled: Flow<Boolean> = preferences.map { values ->
        values[CLIPBOARD_DETECTION_ENABLED_KEY] ?: true
    }

    val saveToGallery: Flow<Boolean> = preferences.map { values ->
        values[SAVE_TO_GALLERY_KEY] ?: true
    }

    val downloadQuality: Flow<DownloadQuality> = preferences.map { values ->
        DownloadQuality.fromStorageValue(values[DOWNLOAD_QUALITY_KEY])
    }

    val saveTreeUri: Flow<String?> = preferences.map { values ->
        values[SAVE_TREE_URI_KEY]?.takeIf { it.isNotBlank() }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = themeMode.storageValue
        }
    }

    suspend fun setThemePalette(palette: ThemePalette) {
        dataStore.edit { preferences ->
            preferences[THEME_PALETTE_KEY] = palette.storageValue
        }
    }

    suspend fun setSmartQuality(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SMART_QUALITY_KEY] = enabled
        }
    }

    suspend fun setClipboardDetectionEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[CLIPBOARD_DETECTION_ENABLED_KEY] = enabled
        }
    }

    suspend fun setSaveToGallery(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SAVE_TO_GALLERY_KEY] = enabled
        }
    }

    suspend fun setDownloadQuality(quality: DownloadQuality) {
        dataStore.edit { preferences ->
            preferences[DOWNLOAD_QUALITY_KEY] = quality.storageValue
        }
    }

    suspend fun setSaveTreeUri(uri: String?) {
        dataStore.edit { preferences ->
            val value = uri?.takeIf { it.isNotBlank() }
            if (value == null) {
                preferences.remove(SAVE_TREE_URI_KEY)
            } else {
                preferences[SAVE_TREE_URI_KEY] = value
            }
        }
    }

    suspend fun readLastUpdateCheckEpochMillis(): Long? =
        preferences.first()[LAST_UPDATE_CHECK_EPOCH_MILLIS_KEY]

    suspend fun readTikTokThirdPartyNoticeAcknowledged(): Boolean =
        preferences.first()[TIKTOK_THIRD_PARTY_NOTICE_ACKNOWLEDGED_KEY] ?: false

    suspend fun setTikTokThirdPartyNoticeAcknowledged(acknowledged: Boolean) {
        dataStore.edit { preferences ->
            preferences[TIKTOK_THIRD_PARTY_NOTICE_ACKNOWLEDGED_KEY] = acknowledged
        }
    }

    suspend fun setLastUpdateCheckEpochMillis(epochMillis: Long) {
        dataStore.edit { preferences ->
            preferences[LAST_UPDATE_CHECK_EPOCH_MILLIS_KEY] = epochMillis
        }
    }

    companion object {
        const val FILE_NAME = "mediaro_settings"

        fun createDataStore(
            context: Context,
            scope: CoroutineScope,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { context.preferencesDataStoreFile(FILE_NAME) },
        )
    }
}
