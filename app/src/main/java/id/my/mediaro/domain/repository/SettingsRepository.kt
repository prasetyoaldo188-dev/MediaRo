package id.my.mediaro.domain.repository

import id.my.mediaro.domain.model.DownloadQuality
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeThemeMode(): Flow<ThemeMode>

    fun observeThemePalette(): Flow<ThemePalette>

    fun observeSmartQuality(): Flow<Boolean>

    fun observeClipboardDetectionEnabled(): Flow<Boolean>

    fun observeSaveToGallery(): Flow<Boolean>

    fun observeDownloadQuality(): Flow<DownloadQuality>

    fun observeSaveTreeUri(): Flow<String?>

    suspend fun setThemeMode(themeMode: ThemeMode)

    suspend fun setThemePalette(palette: ThemePalette)

    suspend fun setSmartQuality(enabled: Boolean)

    suspend fun setClipboardDetectionEnabled(enabled: Boolean)

    suspend fun setSaveToGallery(enabled: Boolean)

    suspend fun setDownloadQuality(quality: DownloadQuality)

    suspend fun setSaveTreeUri(uri: String?)

    suspend fun isTikTokThirdPartyNoticeAcknowledged(): Boolean

    suspend fun setTikTokThirdPartyNoticeAcknowledged(acknowledged: Boolean)
}
