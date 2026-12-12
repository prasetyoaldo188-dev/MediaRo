package id.my.mediaro.data.repository

import id.my.mediaro.data.local.preferences.ThemePreferencesDataSource
import id.my.mediaro.domain.model.DownloadQuality
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import id.my.mediaro.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val themePreferences: ThemePreferencesDataSource,
) : SettingsRepository {
    override fun observeThemeMode(): Flow<ThemeMode> = themePreferences.themeMode

    override fun observeThemePalette(): Flow<ThemePalette> = themePreferences.themePalette

    override fun observeSmartQuality(): Flow<Boolean> = themePreferences.smartQuality

    override fun observeClipboardDetectionEnabled(): Flow<Boolean> =
        themePreferences.clipboardDetectionEnabled

    override fun observeSaveToGallery(): Flow<Boolean> = themePreferences.saveToGallery

    override fun observeDownloadQuality(): Flow<DownloadQuality> =
        themePreferences.downloadQuality

    override fun observeSaveTreeUri(): Flow<String?> = themePreferences.saveTreeUri

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        themePreferences.setThemeMode(themeMode)
    }

    override suspend fun setThemePalette(palette: ThemePalette) {
        themePreferences.setThemePalette(palette)
    }

    override suspend fun setSmartQuality(enabled: Boolean) {
        themePreferences.setSmartQuality(enabled)
    }

    override suspend fun setClipboardDetectionEnabled(enabled: Boolean) {
        themePreferences.setClipboardDetectionEnabled(enabled)
    }

    override suspend fun setSaveToGallery(enabled: Boolean) {
        themePreferences.setSaveToGallery(enabled)
    }

    override suspend fun setDownloadQuality(quality: DownloadQuality) {
        themePreferences.setDownloadQuality(quality)
    }

    override suspend fun setSaveTreeUri(uri: String?) {
        themePreferences.setSaveTreeUri(uri)
    }

    override suspend fun isTikTokThirdPartyNoticeAcknowledged(): Boolean =
        themePreferences.readTikTokThirdPartyNoticeAcknowledged()

    override suspend fun setTikTokThirdPartyNoticeAcknowledged(acknowledged: Boolean) {
        themePreferences.setTikTokThirdPartyNoticeAcknowledged(acknowledged)
    }
}
