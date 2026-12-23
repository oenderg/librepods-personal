package me.kavishdevar.librepods.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.database.app.AppSettingsDao
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.database.app.AppStateDao
import me.kavishdevar.librepods.database.app.AppStateEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** Stands in for the database. Reading takes until [loaded] is completed. */
internal class FakeAppData(
    var settings: AppSettingsEntity? = null,
    var state: AppStateEntity? = null,
    val loaded: CompletableDeferred<Unit> = CompletableDeferred(Unit),
) {
    val savedSettings = mutableListOf<AppSettingsEntity>()

    val settingsDao: AppSettingsDao = object : AppSettingsDao {
        override suspend fun get(): AppSettingsEntity? {
            loaded.await()
            return settings
        }
        override suspend fun upsert(settings: AppSettingsEntity) {
            this@FakeAppData.settings = settings
            savedSettings += settings
        }
    }
    val stateDao: AppStateDao = object : AppStateDao {
        override suspend fun get(): AppStateEntity? {
            loaded.await()
            return state
        }
        override suspend fun upsert(state: AppStateEntity) {
            this@FakeAppData.state = state
        }
    }
}

class AppDataRepositoryTest {
    private val custom = AppSettingsEntity(nightMode = NightTheme.Dark, debugMode = true, bleReportDelay = 1_000)

    private fun TestScope.repository(data: FakeAppData) =
        AppDataRepository(data.settingsDao, data.stateDao, StandardTestDispatcher(testScheduler))

    @Test
    fun aChangeBeforeLoadingKeepsWhatWasSaved() = runTest {
        val data = FakeAppData(custom, AppStateEntity(hasCompletedOnboarding = true), CompletableDeferred())
        val repository = repository(data)
        repository.updateSettings { it.copy(nightMode = NightTheme.Light) }
        repository.updateState { it.copy(hasConnectedToAACP = true) }
        runCurrent()
        assertEquals(emptyList<AppSettingsEntity>(), data.savedSettings)

        data.loaded.complete(Unit)
        runCurrent()
        assertEquals(custom.copy(nightMode = NightTheme.Light), data.settings)
        assertEquals(custom.copy(nightMode = NightTheme.Light), repository.settings.value)
        assertEquals(AppStateEntity(hasCompletedOnboarding = true, hasConnectedToAACP = true), data.state)
    }

    @Test
    fun nothingIsSavedWithoutAChange() = runTest {
        val data = FakeAppData(custom)
        val repository = repository(data)
        runCurrent()
        assertEquals(custom, repository.settings.value)
        assertEquals(emptyList<AppSettingsEntity>(), data.savedSettings)
    }

    @Test
    fun theLastOfManyQuickChangesIsSaved() = runTest {
        val data = FakeAppData(custom)
        val repository = repository(data)
        runCurrent()
        for (delay in 1L..50L) repository.updateSettings { it.copy(bleReportDelay = delay) }
        assertEquals(50L, repository.settings.value.bleReportDelay)
        runCurrent()
        assertEquals((1L..50L).toList(), data.savedSettings.map { it.bleReportDelay })
    }
}
