package me.kavishdevar.librepods.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.database.app.AppSettingsDao
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.database.app.AppStateDao
import me.kavishdevar.librepods.database.app.AppStateEntity

class AppDataRepository(
    private val settingsDao: AppSettingsDao,
    private val stateDao: AppStateDao,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val initialized = CompletableDeferred<Unit>()

    suspend fun awaitInitialized() {
        initialized.await()
    }

    // One at a time: two quick changes could otherwise be saved in the wrong order
    private val scope = CoroutineScope(SupervisorJob() + dispatcher.limitedParallelism(1))

    private val _settings = MutableStateFlow(AppSettingsEntity())
    val settings: StateFlow<AppSettingsEntity> = _settings.asStateFlow()

    private val _state = MutableStateFlow(AppStateEntity())
    val state: StateFlow<AppStateEntity> = _state.asStateFlow()

    init {
        scope.launch {
            _settings.value = settingsDao.get() ?: AppSettingsEntity()
            _state.value = stateDao.get() ?: AppStateEntity()
            initialized.complete(Unit)
        }
    }

    fun updateSettings(
        transform: (AppSettingsEntity) -> AppSettingsEntity
    ) {
        onceLoaded {
            val newSettings = transform(_settings.value)

            _settings.value = newSettings

            scope.launch {
                settingsDao.upsert(newSettings)
            }
        }
    }

    fun updateState(
        transform: (AppStateEntity) -> AppStateEntity
    ) {
        onceLoaded {
            val newState = transform(_state.value)

            _state.value = newState

            scope.launch {
                stateDao.upsert(newState)
            }
        }
    }

    /**
     * A change saves the whole set. Until the saved one is loaded that would be the defaults, so the change waits.
     */
    private fun onceLoaded(change: () -> Unit) {
        if (initialized.isCompleted) {
            change()
        } else {
            scope.launch {
                initialized.await()
                change()
            }
        }
    }

    fun resetAppSettings() {
        updateSettings { AppSettingsEntity() }
    }
}
