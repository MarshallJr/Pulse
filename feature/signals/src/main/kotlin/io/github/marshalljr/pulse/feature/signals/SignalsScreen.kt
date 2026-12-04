package io.github.marshalljr.pulse.feature.signals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.SignalRepository
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.SignalReason
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SignalsViewModel @Inject constructor(repository: SignalRepository) : ViewModel() {
    val signals: StateFlow<List<Signal>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)
private val FILTERS: List<String> = listOf("Tout", "En cours", "Clos")

@Composable
fun SignalsRoute(onBack: () -> Unit, viewModel: SignalsViewModel = hiltViewModel()) {
    val signals: List<Signal> by viewModel.signals.collectAsStateWithLifecycle()
    SignalsScreen(signals, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalsScreen(signals: List<Signal>, onBack: () -> Unit) {
    var filter: Int by rememberSaveable { mutableIntStateOf(0) }
    val shown: List<Signal> = when (filter) {
        1 -> signals.filter { it.isOpen }
        2 -> signals.filter { !it.isOpen }
        else -> signals
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour") }
                Eyebrow("Tes signaux")
            }
            Text("Historique", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Plusieurs indicateurs hors de tes habitudes pendant plusieurs nuits. Aucun diagnostic : ces signaux invitent à observer.",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.textMuted,
            )
        } }
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                FILTERS.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = filter == index,
                        onClick = { filter = index },
                        shape = SegmentedButtonDefaults.itemShape(index, FILTERS.size),
                    ) { Text(label) }
                }
            }
        }
        if (shown.isEmpty()) {
            item {
                PulseCard {
                    Text("Aucun signal pour l'instant.", style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textMuted)
                }
            }
        }
        items(shown, key = { it.id }) { signal -> SignalCard(signal) }
    }
}

@Composable
private fun SignalCard(signal: Signal) {
    val colors = PulseTheme.colors
    PulseCard(border = if (signal.isOpen) colors.watch.copy(alpha = 0.5f) else colors.line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ReportComposer.signalTitle(signal), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (signal.isOpen) StatusChip("En cours", StatusTone.WATCH) else StatusChip("Clos", StatusTone.NEUTRAL)
        }
        val period: String = if (signal.closedOn != null) {
            "Du ${signal.openedOn.format(DATE)} au ${signal.closedOn!!.format(DATE)}"
        } else {
            "Depuis le ${signal.openedOn.format(DATE)}"
        }
        Text(period, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        Spacer(Modifier.height(8.dp))
        val latest: Collection<SignalReason> = signal.reasons.groupBy { it.metric }.mapValues { (_, list) -> list.maxBy { it.date } }.values
        latest.forEach { reason ->
            StatRow(
                reason.metric.label,
                "${Formatters.valueWithUnit(reason.metric, reason.value)} (${Formatters.delta(reason.metric, reason.value - reason.baselineMedian)})",
                valueColor = if (signal.isOpen) colors.watch else colors.text,
            )
        }
        val nights: Int = signal.reasons.map { it.date }.distinct().size
        Text(
            "Déclenchement : ${signal.metrics.size} indicateur(s) · $nights nuit(s)" +
                ReportComposer.explanationContext(signal.explainedBy).let { if (it.isEmpty()) "" else " · $it" },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
    }
}
