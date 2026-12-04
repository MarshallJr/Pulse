package io.github.marshalljr.pulse.feature.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.SentimentDissatisfied
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.data.DayListItem
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.JournalRepository
import io.github.marshalljr.pulse.core.designsystem.EmptyState
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PrimaryButton
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseColors
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Metric
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class JournalViewModel @Inject constructor(
    healthRepository: HealthRepository,
    private val repository: JournalRepository,
) : ViewModel() {
    val days: StateFlow<List<DayListItem>?> = healthRepository.observeDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val entries: StateFlow<List<JournalEntry>> = repository.observeRecent(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Un tap = une entrée horodatée à maintenant. */
    fun quickAdd(type: JournalType) {
        viewModelScope.launch { repository.add(type) }
    }

    fun addNote(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { repository.add(JournalType.OTHER, note = text) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}

internal fun icon(type: JournalType): ImageVector = when (type) {
    JournalType.ALCOHOL -> Icons.Outlined.LocalBar
    JournalType.LATE_COFFEE -> Icons.Outlined.Coffee
    JournalType.SPORT -> Icons.AutoMirrored.Outlined.DirectionsRun
    JournalType.FEELING_UNWELL -> Icons.Outlined.SentimentDissatisfied
    JournalType.MEDICATION -> Icons.Outlined.Medication
    JournalType.OTHER -> Icons.Outlined.EditNote
}

private val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRANCE)
private val WHEN: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.FRANCE)

@Composable
fun JournalRoute(onOpenDay: (LocalDate) -> Unit, viewModel: JournalViewModel = hiltViewModel()) {
    val days: List<DayListItem>? by viewModel.days.collectAsStateWithLifecycle()
    val entries: List<JournalEntry> by viewModel.entries.collectAsStateWithLifecycle()
    JournalScreen(days, entries, onOpenDay, viewModel::quickAdd, viewModel::addNote, viewModel::delete)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(
    days: List<DayListItem>?,
    entries: List<JournalEntry>,
    onOpenDay: (LocalDate) -> Unit,
    onQuickAdd: (JournalType) -> Unit,
    onAddNote: (String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var sheetOpen: Boolean by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column {
                    Eyebrow("Tes journées")
                    Text("Journal", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Retrouve chaque journée et ce que tu as noté. Touche une journée pour voir sa nuit en détail.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseTheme.colors.textMuted,
                    )
                }
            }
            when {
                days == null -> Unit
                days.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.AutoMirrored.Outlined.EventNote,
                        title = "Pas encore de journée",
                        message = "Tes journées apparaîtront ici dès la première synchro avec Garmin.",
                    )
                }
                else -> {
                    var month: String? = null
                    days.forEach { day ->
                        val dayMonth: String = day.date.format(MONTH).replaceFirstChar { it.titlecase(Locale.FRANCE) }
                        if (dayMonth != month) {
                            month = dayMonth
                            item(key = "m-$dayMonth") { SectionHeader(dayMonth) }
                        }
                        item(key = day.date.toString()) { DayRow(day) { onOpenDay(day.date) } }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { sheetOpen = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = PulseTheme.colors.violet,
            contentColor = Color.White,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Ajouter au journal")
        }
    }
    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PulseTheme.colors.surface,
        ) {
            QuickEntrySheet(entries, onQuickAdd, onAddNote, onDelete)
        }
    }
}

@Composable
private fun DayRow(day: DayListItem, onClick: () -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard(onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceRaised)
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRANCE).trimEnd('.').uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        day.score?.let { "$it/100" } ?: "Pas de score",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (day.score != null) colors.text else colors.textMuted,
                    )
                    day.scoreLabel?.let {
                        Text(" · $it", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }
                    if (day.flaggedCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.watch))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat(Metric.SLEEP_DURATION, day.sleepMinutes?.let { Formatters.duration(it) })
                    MiniStat(Metric.RESTING_HR, day.restingHr?.let { "${Formatters.number(it, 0)} bpm" })
                    MiniStat(Metric.STEPS, day.steps?.let { Formatters.number(it, 0) })
                }
            }
            if (day.journal.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    day.journal.map { it.type }.distinct().take(3).forEach { type ->
                        Icon(icon(type), contentDescription = type.label, tint = colors.violet, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(metric: Metric, value: String?) {
    if (value == null) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(MetricUi.icon(metric), contentDescription = null, tint = MetricUi.tint(metric), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
    }
}

@Composable
private fun QuickEntrySheet(
    entries: List<JournalEntry>,
    onQuickAdd: (JournalType) -> Unit,
    onAddNote: (String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var note: String by rememberSaveable { mutableStateOf("") }
    val colors: PulseColors = PulseTheme.colors
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column {
                Text("Ajouter maintenant", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Un tap suffit. Pulse s'en sert pour expliquer un écart, et retire de ta base la nuit qui suit « patraque ».",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
        }
        JournalType.entries.filter { it != JournalType.OTHER }.chunked(3).forEach { row ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { type ->
                        QuickButton(type, Modifier.weight(1f)) { onQuickAdd(type) }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item {
            Column {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                    placeholder = { Text("Note libre : nuit agitée, repas tardif…") },
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Enregistrer la note", onClick = { onAddNote(note); note = "" }, enabled = note.isNotBlank(), modifier = Modifier.fillMaxWidth())
            }
        }
        if (entries.isNotEmpty()) {
            item { SectionHeader("Dernières entrées") }
            items(entries, key = { it.id }) { entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(entry.type), contentDescription = null, tint = colors.violet, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.type.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            entry.at.atZone(ZoneId.systemDefault()).format(WHEN) + (entry.note?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                    IconButton(onClick = { onDelete(entry.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Supprimer", tint = colors.textMuted) }
                }
            }
        }
    }
}

@Composable
private fun QuickButton(type: JournalType, modifier: Modifier, onClick: () -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceRaised)
            .clickable(onClick = onClick)
            .heightIn(min = 84.dp)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon(type), contentDescription = null, tint = colors.violet, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(type.label, style = MaterialTheme.typography.labelMedium)
    }
}
