package id.my.mediaro.data.repository

import id.my.mediaro.data.local.preferences.ThemePreferencesDataSource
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

    override suspend fun isTikTokThirdPartyNoticeAcknowledged(): Boolean =
        themePreferences.readTikTokThirdPartyNoticeAcknowledged()

    override suspend fun setTikTokThirdPartyNoticeAcknowledged(acknowledged: Boolean) {
        themePreferences.setTikTokThirdPartyNoticeAcknowledged(acknowledged)
    }
}
