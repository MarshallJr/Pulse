package io.github.marshalljr.pulse.feature.journal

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.SentimentDissatisfied
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.data.JournalRepository
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class JournalViewModel @Inject constructor(
    private val repository: JournalRepository,
) : ViewModel() {
    val entries: StateFlow<List<JournalEntry>> = repository.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val lastAdded = MutableStateFlow<Long?>(null)
    val lastAddedId: StateFlow<Long?> = lastAdded.asStateFlow()

    /** Un tap = une entrée horodatée à maintenant. */
    fun quickAdd(type: JournalType) {
        viewModelScope.launch { lastAdded.value = repository.add(type) }
    }

    fun addNote(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { lastAdded.value = repository.add(JournalType.OTHER, note = text) }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.delete(id)
            if (lastAdded.value == id) lastAdded.value = null
        }
    }
}

private val QUICK: List<Pair<JournalType, ImageVector>> = listOf(
    JournalType.ALCOHOL to Icons.Outlined.LocalBar,
    JournalType.LATE_COFFEE to Icons.Outlined.Coffee,
    JournalType.SPORT to Icons.Outlined.DirectionsRun,
    JournalType.FEELING_UNWELL to Icons.Outlined.SentimentDissatisfied,
    JournalType.MEDICATION to Icons.Outlined.Medication,
    JournalType.OTHER to Icons.Outlined.Add,
)

private val WHEN: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.FRANCE)

@Composable
fun JournalRoute(viewModel: JournalViewModel = hiltViewModel()) {
    val entries: List<JournalEntry> by viewModel.entries.collectAsStateWithLifecycle()
    val lastAdded: Long? by viewModel.lastAddedId.collectAsStateWithLifecycle()
    JournalScreen(entries, lastAdded, viewModel::quickAdd, viewModel::addNote, viewModel::delete)
}

@Composable
fun JournalScreen(
    entries: List<JournalEntry>,
    lastAddedId: Long?,
    onQuickAdd: (JournalType) -> Unit,
    onAddNote: (String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var note: String by rememberSaveable { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Column {
            Eyebrow("Contexte personnel")
            Text("Comment s'est passée ta journée ?", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Un tap suffit. Pulse s'en sert pour expliquer un écart, et retire de ta base la nuit qui suit « patraque ».",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.textMuted,
            )
        } }
        item { SectionHeader("Ajouter maintenant") }
        QUICK.chunked(3).forEach { row ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (type, icon) ->
                        QuickButton(type.label, icon, Modifier.weight(1f)) { onQuickAdd(type) }
                    }
                }
            }
        }
        item { Column {
            SectionHeader("Une note libre")
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                placeholder = { Text("Nuit agitée, repas tardif, sensation inhabituelle…") },
            )
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Button(onClick = { onAddNote(note); note = "" }, enabled = note.isNotBlank()) { Text("Enregistrer") }
            }
        } }
        item { SectionHeader("Dernières entrées") }
        if (entries.isEmpty()) {
            item { Text("Rien pour l'instant.", style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textMuted) }
        }
        items(entries, key = { it.id }) { entry -> EntryRow(entry, isNew = entry.id == lastAddedId, onDelete = { onDelete(entry.id) }) }
        item {
            Text(
                "Tes notes restent sur ton téléphone et servent uniquement à mettre tes données en contexte.",
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.textMuted,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun QuickButton(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.heightIn(min = 84.dp).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = PulseTheme.colors.surfaceRaised,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun EntryRow(entry: JournalEntry, isNew: Boolean, onDelete: () -> Unit) {
    PulseCard(border = if (isNew) PulseTheme.colors.good else PulseTheme.colors.line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.type.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.at.atZone(ZoneId.systemDefault()).format(WHEN) + (entry.note?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.textMuted,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Supprimer") }
        }
    }
}
