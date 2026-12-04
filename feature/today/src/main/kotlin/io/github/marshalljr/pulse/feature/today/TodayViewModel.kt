package io.github.marshalljr.pulse.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.SyncOutcome
import io.github.marshalljr.pulse.core.data.SyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalTime
import javax.inject.Inject

data class TodayUiState(
    val overview: DayOverview? = null,
    val isRefreshing: Boolean = false,
    val message: String? = null,
    val showEveningReport: Boolean = false,
)

@HiltViewModel
class TodayViewModel @Inject constructor(
    healthRepository: HealthRepository,
    private val syncRepository: SyncRepository,
    private val clock: Clock,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<TodayUiState> = combine(healthRepository.observeOverview(), refreshing, message) { overview, isRefreshing, msg ->
        TodayUiState(
            overview = overview,
            isRefreshing = isRefreshing,
            message = msg,
            showEveningReport = !LocalTime.now(clock).isBefore(EVENING_SWITCH),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    val isRefreshing: StateFlow<Boolean> = refreshing.asStateFlow()

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            message.value = when (val outcome = syncRepository.sync()) {
                is SyncOutcome.Success -> null
                SyncOutcome.NotConfigured -> "Ajoute ta clé Garmin dans les réglages."
                SyncOutcome.NeedsReconnect -> "Garmin refuse la clé : reconnecte-la dans les réglages."
                is SyncOutcome.Failure -> outcome.message
            }
            refreshing.value = false
        }
    }

    fun dismissMessage() {
        message.value = null
    }

    private companion object {
        val EVENING_SWITCH: LocalTime = LocalTime.of(20, 0)
    }
}
