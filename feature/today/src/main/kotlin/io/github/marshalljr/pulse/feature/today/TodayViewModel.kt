package io.github.marshalljr.pulse.feature.today

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.SyncMessages
import io.github.marshalljr.pulse.core.data.SyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class TodayUiState(
    val overview: DayOverview? = null,
    val isRefreshing: Boolean = false,
    val message: String? = null,
    val now: LocalTime = LocalTime.NOON,
) {
    val showEveningReport: Boolean get() = !now.isBefore(EVENING_SWITCH)
    val greeting: String get() = if (now.isBefore(LocalTime.of(5, 0)) || !now.isBefore(LocalTime.of(18, 0))) "Bonsoir" else "Bonjour"

    private companion object {
        val EVENING_SWITCH: LocalTime = LocalTime.of(20, 0)
    }
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    healthRepository: HealthRepository,
    private val syncRepository: SyncRepository,
    private val clock: Clock,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<TodayUiState> = combine(healthRepository.observeOverview(), refreshing, message) { overview, isRefreshing, msg ->
        TodayUiState(overview = overview, isRefreshing = isRefreshing, message = msg, now = LocalTime.now(clock))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            message.value = SyncMessages.of(syncRepository.sync(force = true))
            refreshing.value = false
        }
    }

    fun dismissMessage() {
        message.value = null
    }
}

/** Détails d'une nuit donnée (route `night/{date}`). */
@HiltViewModel
class NightDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    healthRepository: HealthRepository,
) : ViewModel() {
    val date: LocalDate = savedStateHandle.get<String>(DATE_ARG)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

    val overview: StateFlow<DayOverview?> = healthRepository.observeDay(date)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        const val DATE_ARG: String = "date"
    }
}
