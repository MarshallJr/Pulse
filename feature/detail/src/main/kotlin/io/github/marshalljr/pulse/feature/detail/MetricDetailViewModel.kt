package io.github.marshalljr.pulse.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.MetricDetail
import io.github.marshalljr.pulse.core.model.Metric
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MetricDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    healthRepository: HealthRepository,
) : ViewModel() {

    val metric: Metric = Metric.fromKey(savedStateHandle.get<String>(METRIC_ARG).orEmpty()) ?: Metric.RESTING_HR

    private val period = MutableStateFlow(30)
    val selectedPeriod: StateFlow<Int> = period.asStateFlow()

    val detail: StateFlow<MetricDetail?> = period
        .flatMapLatest { days -> healthRepository.observeMetric(metric, days) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectPeriod(days: Int) {
        period.value = days
    }

    companion object {
        const val METRIC_ARG: String = "metric"
    }
}
