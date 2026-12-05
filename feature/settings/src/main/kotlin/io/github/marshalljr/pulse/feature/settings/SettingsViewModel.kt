package io.github.marshalljr.pulse.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import android.content.Intent
import io.github.marshalljr.pulse.core.data.AppUpdate
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.UpdateRepository
import io.github.marshalljr.pulse.core.data.UpdateState
import java.io.File
import io.github.marshalljr.pulse.core.data.SyncMessages
import io.github.marshalljr.pulse.core.data.SyncOutcome
import io.github.marshalljr.pulse.core.data.SyncRepository
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.model.Sensitivity
import io.github.marshalljr.pulse.core.model.SyncStatus
import io.github.marshalljr.pulse.core.model.ThemeMode
import io.github.marshalljr.pulse.core.model.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val syncRepository: SyncRepository,
    healthRepository: HealthRepository,
    private val updateRepository: UpdateRepository,
    private val clock: Clock,
) : ViewModel() {

    val updateState: StateFlow<UpdateState> = updateRepository.state
    val installedVersion: String = updateRepository.installedVersion

    fun checkUpdates() {
        viewModelScope.launch { updateRepository.check() }
    }

    fun downloadUpdate(update: AppUpdate) {
        viewModelScope.launch { updateRepository.download(update) }
    }

    fun canInstall(): Boolean = updateRepository.canInstall()
    fun allowInstallIntent(): Intent = updateRepository.allowInstallIntent()
    fun installIntent(apk: File): Intent = updateRepository.installIntent(apk)

    val settings: StateFlow<UserSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val syncStatus: StateFlow<SyncStatus?> = healthRepository.observeOverview()
        .map { it.sync }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val busy = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = busy.asStateFlow()

    private val feedback = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = feedback.asStateFlow()

    fun saveApiKey(key: String, validityDays: Int) {
        if (key.isBlank()) return
        viewModelScope.launch {
            settingsStore.saveApiKey(key, LocalDate.now(clock).plusDays(validityDays.toLong()))
            syncNow()
        }
    }

    fun clearApiKey() {
        viewModelScope.launch { settingsStore.clearApiKey() }
    }

    fun syncNow() {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            val outcome: SyncOutcome = syncRepository.sync(force = true)
            feedback.value = when (outcome) {
                is SyncOutcome.Success -> SyncMessages.of(outcome) ?: "Synchro réussie : ${outcome.tasksDone} requête(s) utile(s)."
                SyncOutcome.NeedsReconnect -> "Garmin refuse cette clé. Vérifie-la ou crée-en une nouvelle."
                else -> SyncMessages.of(outcome)
            }
            busy.value = false
        }
    }

    fun setSensitivity(value: Sensitivity) = launch { settingsStore.setSensitivity(value) }
    fun setMorning(enabled: Boolean, time: LocalTime) = launch { settingsStore.setMorningReport(enabled, time) }
    fun setEvening(enabled: Boolean, time: LocalTime) = launch { settingsStore.setEveningReport(enabled, time) }
    fun setSignals(enabled: Boolean) = launch { settingsStore.setSignalNotifications(enabled) }
    fun setSleepNeed(minutes: Int) = launch { settingsStore.setSleepNeed(minutes) }
    fun setTheme(mode: ThemeMode) = launch { settingsStore.setThemeMode(mode) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
