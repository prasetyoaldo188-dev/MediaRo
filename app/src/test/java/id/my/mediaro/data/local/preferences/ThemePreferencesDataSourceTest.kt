package id.my.mediaro.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.my.mediaro.data.repository.SettingsRepositoryImpl
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemePreferencesDataSourceTest {

    private lateinit var scope: CoroutineScope
    private lateinit var preferenceFile: File
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var dataSource: ThemePreferencesDataSource

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        preferenceFile = File(
            context.cacheDir,
            "theme-test-${UUID.randomUUID()}.preferences_pb",
        )
        dataStore = newDataStore(scope)
        dataSource = ThemePreferencesDataSource(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
        preferenceFile.delete()
    }

    @Test
    fun defaultThemeIsSystem() = runTest {
        assertEquals(ThemeMode.SYSTEM, dataSource.themeMode.first())
    }

    @Test
    fun everyThemeModeCanBeSaved() = runTest {
        ThemeMode.entries.forEach { mode ->
            dataSource.setThemeMode(mode)
            assertEquals(mode, dataSource.themeMode.first())
        }
    }

    @Test
    fun defaultPaletteIsDynamicAndSmartQualityIsOn() = runTest {
        assertEquals(ThemePalette.DYNAMIC, dataSource.themePalette.first())
        assertEquals(true, dataSource.smartQuality.first())
    }

    @Test
    fun everyPaletteCanBeSaved() = runTest {
        ThemePalette.entries.forEach { palette ->
            dataSource.setThemePalette(palette)
            assertEquals(palette, dataSource.themePalette.first())
        }
    }

    @Test
    fun smartQualityCanBeDisabled() = runTest {
        dataSource.setSmartQuality(false)

        assertEquals(false, dataSource.smartQuality.first())
    }

    @Test
    fun clipboardDetectionDefaultsOnAndCanBeDisabled() = runTest {
        assertEquals(true, dataSource.clipboardDetectionEnabled.first())

        dataSource.setClipboardDetectionEnabled(false)
        assertEquals(false, dataSource.clipboardDetectionEnabled.first())

        dataSource.setClipboardDetectionEnabled(true)
        assertEquals(true, dataSource.clipboardDetectionEnabled.first())
    }

    @Test
    fun repositoryExposesClipboardDetection() = runTest {
        val repository = SettingsRepositoryImpl(dataSource)

        assertEquals(true, repository.observeClipboardDetectionEnabled().first())

        repository.setClipboardDetectionEnabled(false)
        assertEquals(false, repository.observeClipboardDetectionEnabled().first())
    }

    @Test
    fun tikTokNoticeKeyDefaultsFalseAndPersistsTrue() = runTest {
        assertEquals(
            "tiktok_third_party_notice_acknowledged",
            TIKTOK_THIRD_PARTY_NOTICE_ACKNOWLEDGED_KEY.name,
        )
        assertEquals(false, dataSource.readTikTokThirdPartyNoticeAcknowledged())

        dataSource.setTikTokThirdPartyNoticeAcknowledged(true)

        assertEquals(true, dataSource.readTikTokThirdPartyNoticeAcknowledged())
        assertEquals(
            true,
            SettingsRepositoryImpl(dataSource).isTikTokThirdPartyNoticeAcknowledged(),
        )
    }

    @Test
    fun invalidStoredValueFallsBackToSystem() = runTest {
        dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = "unsupported"
        }

        assertEquals(ThemeMode.SYSTEM, dataSource.themeMode.first())
    }

    @Test
    fun savedThemeSurvivesDataStoreRecreation() = runTest {
        dataSource.setThemeMode(ThemeMode.DARK)
        scope.cancel()
        scope.coroutineContext.job.join()

        val recreatedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val recreated = ThemePreferencesDataSource(
                newDataStore(recreatedScope),
            )
            assertEquals(ThemeMode.DARK, recreated.themeMode.first())
        } finally {
            recreatedScope.cancel()
        }
    }

    @Test
    fun readFailureFallsBackToSystem() = runTest {
        val repository = SettingsRepositoryImpl(
            ThemePreferencesDataSource(ThrowingDataStore(IOException("read failed"))),
        )

        assertEquals(ThemeMode.SYSTEM, repository.observeThemeMode().first())
    }

    @Test
    fun cancellationIsNotSwallowed() = runTest {
        val cancellation = CancellationException("cancelled")
        val repository = SettingsRepositoryImpl(
            ThemePreferencesDataSource(ThrowingDataStore(cancellation)),
        )

        val actual = runCatching {
            repository.observeThemeMode().first()
        }.exceptionOrNull()

        assertSame(cancellation, actual)
    }

    @Test
    fun writeFailureIsPropagated() = runTest {
        val failure = IOException("write failed")
        val repository = SettingsRepositoryImpl(
            ThemePreferencesDataSource(ThrowingDataStore(failure)),
        )

        val actual = runCatching {
            repository.setThemeMode(ThemeMode.LIGHT)
        }.exceptionOrNull()

        assertTrue(actual is IOException)
        assertSame(failure, actual)
    }

    private fun newDataStore(coroutineScope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = coroutineScope,
            produceFile = { preferenceFile },
        )

    private class ThrowingDataStore(
        private val failure: Throwable,
    ) : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw failure }

        override suspend fun updateData(
            transform: suspend (Preferences) -> Preferences,
        ): Preferences = throw failure
    }
}
