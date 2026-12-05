package io.github.marshalljr.pulse.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.data.UpdateState
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.PrimaryButton
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.SecondaryButton
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.model.Sensitivity
import io.github.marshalljr.pulse.core.model.SyncStatus
import io.github.marshalljr.pulse.core.model.ThemeMode
import io.github.marshalljr.pulse.core.model.UserSettings
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
private val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.FRANCE)
private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRANCE)
private val VALIDITY: List<Pair<Int, String>> = listOf(30 to "30 j", 90 to "90 j", 180 to "180 j", 365 to "1 an")

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
    val settings: UserSettings by viewModel.settings.collectAsStateWithLifecycle()
    val sync: SyncStatus? by viewModel.syncStatus.collectAsStateWithLifecycle()
    val syncing: Boolean by viewModel.isSyncing.collectAsStateWithLifecycle()
    val message: String? by viewModel.message.collectAsStateWithLifecycle()
    val update: UpdateState by viewModel.updateState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (update is UpdateState.Unknown) viewModel.checkUpdates() }
    SettingsScreen(settings, sync, syncing, message, update, viewModel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    settings: UserSettings,
    sync: SyncStatus?,
    syncing: Boolean,
    message: String?,
    update: UpdateState,
    actions: SettingsViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Eyebrow("Personnalisation")
        Text("Réglages", style = MaterialTheme.typography.headlineMedium)

        SectionHeader("Mises à jour")
        UpdateCard(update, actions)

        SectionHeader("Connexion Garmin")
        GarminCard(settings, sync, syncing, message, actions)

        SectionHeader("Notifications")
        NotificationsCard(settings, actions)

        SectionHeader("Sensibilité des signaux")
        PulseCard {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                Sensitivity.entries.forEachIndexed { index, value ->
                    SegmentedButton(
                        selected = settings.sensitivity == value,
                        onClick = { actions.setSensitivity(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, Sensitivity.entries.size),
                    ) { Text(value.label) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (settings.sensitivity) {
                    Sensitivity.LENIENT -> "Seuils relevés et 3 nuits consécutives avant un signal."
                    Sensitivity.BALANCED -> "2 indicateurs hors plage pendant 2 nuits, ou 1 indicateur inhabituel pendant 3 nuits."
                    Sensitivity.SENSITIVE -> "Comme Équilibré, avec des seuils abaissés : plus de signaux, plus de faux positifs."
                },
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.textMuted,
            )
        }

        SectionHeader("Besoin de sommeil")
        PulseCard {
            var need: Float by remember(settings.sleepNeedMinutes) { mutableStateOf(settings.sleepNeedMinutes.toFloat()) }
            Text(Formatters.duration(need.toDouble()), style = MaterialTheme.typography.titleLarge)
            Slider(
                value = need,
                onValueChange = { need = it },
                onValueChangeFinished = { actions.setSleepNeed(need.toInt()) },
                valueRange = 360f..540f,
                steps = 11,
            )
            Text(
                "Sert à la dette de sommeil et plafonne la note de durée du score. Il ne dépend pas de ta moyenne, pour qu'un manque chronique reste visible.",
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.textMuted,
            )
        }

        SectionHeader("Apparence")
        PulseCard {
            val modes: List<Pair<ThemeMode, String>> = listOf(ThemeMode.DARK to "Sombre", ThemeMode.LIGHT to "Clair", ThemeMode.SYSTEM to "Système")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { actions.setTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    ) { Text(label) }
                }
            }
        }

        SectionHeader("Ligne de base")
        PulseCard {
            StatRow("Fenêtre de référence", "${settings.baselineWindowDays} jours")
            StatRow("Statistique", "Médiane et MAD")
            StatRow("Score possible dès", "7 nuits")
            StatRow("Signaux possibles dès", "14 nuits")
            StatRow("Mise à jour", "À chaque synchro")
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Pulse · Données personnelles · Pas un dispositif médical",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GarminCard(settings: UserSettings, sync: SyncStatus?, syncing: Boolean, message: String?, actions: SettingsViewModel) {
    PulseCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Garmin Connect", style = MaterialTheme.typography.titleMedium)
                Text("Personal API · Vivoactive 5", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            }
            when {
                !settings.apiKeyConfigured -> StatusChip("Non connecté", StatusTone.NEUTRAL)
                sync?.needsReconnect == true -> StatusChip("À reconnecter", StatusTone.ALERT)
                else -> StatusChip("Connecté", StatusTone.GOOD)
            }
        }
        if (settings.apiKeyConfigured) {
            StatRow(
                "Dernière synchro réussie",
                sync?.lastSuccessAt?.atZone(ZoneId.systemDefault())?.format(DATE_TIME) ?: "jamais",
            )
            StatRow("Dernière nuit reçue", sync?.nightDataUntil?.format(DATE) ?: "–")
            StatRow("Expiration de la clé", settings.apiKeyExpiresOn?.format(DATE) ?: "inconnue")
            if (sync != null) {
                StatRow("Requêtes Garmin aujourd'hui", "${sync.requestsToday} / ${sync.requestsCap}")
                val pause = sync.pausedUntil
                if (pause != null) {
                    Text(
                        "Garmin a limité les requêtes : reprise automatique vers ${pause.atZone(ZoneId.systemDefault()).format(TIME)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.watch,
                    )
                } else {
                    sync.lastError?.let { error ->
                        Text(error, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.watch)
                    }
                }
                Text(
                    "Pulse demande d'abord le sommeil et le résumé du jour, puis le reste s'il reste du budget. Une journée déjà complète n'est jamais redemandée.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.textMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (syncing) "Synchro…" else "Synchroniser", onClick = actions::syncNow, enabled = !syncing)
                SecondaryButton("Retirer la clé", onClick = actions::clearApiKey)
            }
        } else {
            ApiKeyForm(onSave = actions::saveApiKey)
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApiKeyForm(onSave: (String, Int) -> Unit) {
    var key: String by rememberSaveable { mutableStateOf("") }
    var validity: Int by rememberSaveable { mutableIntStateOf(365) }
    Spacer(Modifier.height(8.dp))
    Text(
        "Sur Garmin Connect (web) : Réglages > Personal API Key > Créer une clé. Elle n'est affichée qu'une fois : colle-la ici. Pulse la chiffre sur ton téléphone.",
        style = MaterialTheme.typography.bodySmall,
        color = PulseTheme.colors.textMuted,
    )
    OutlinedTextField(
        value = key,
        onValueChange = { key = it },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text("Clé Personal API") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    Text("Durée choisie sur Garmin", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        VALIDITY.forEachIndexed { index, (days, label) ->
            SegmentedButton(
                selected = validity == days,
                onClick = { validity = days },
                shape = SegmentedButtonDefaults.itemShape(index, VALIDITY.size),
            ) { Text(label) }
        }
    }
    Spacer(Modifier.height(12.dp))
    PrimaryButton("Enregistrer et synchroniser", onClick = { onSave(key, validity); key = "" }, enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun NotificationsCard(settings: UserSettings, actions: SettingsViewModel) {
    val context = LocalContext.current
    var granted: Boolean by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    PulseCard {
        if (!granted) {
            Text("Les notifications sont désactivées pour Pulse.", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text("Autoriser les notifications") }
        }
        ToggleRow(
            title = "Bilan du matin",
            subtitle = "À ${settings.morningReportTime.format(TIME)}, ou dès que la nuit est synchronisée",
            checked = settings.morningReportEnabled,
            onCheckedChange = { actions.setMorning(it, settings.morningReportTime) },
            time = settings.morningReportTime,
            onTimeChange = { actions.setMorning(settings.morningReportEnabled, it) },
        )
        ToggleRow(
            title = "Rapport du soir",
            subtitle = "À ${settings.eveningReportTime.format(TIME)}",
            checked = settings.eveningReportEnabled,
            onCheckedChange = { actions.setEvening(it, settings.eveningReportTime) },
            time = settings.eveningReportTime,
            onTimeChange = { actions.setEvening(settings.eveningReportEnabled, it) },
        )
        ToggleRow(
            title = "Signaux inhabituels",
            subtitle = "Une seule notification à l'ouverture, au plus toutes les 48 h",
            checked = settings.signalNotificationsEnabled,
            onCheckedChange = actions::setSignals,
            time = null,
            onTimeChange = {},
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    time: LocalTime?,
    onTimeChange: (LocalTime) -> Unit,
) {
    var editing: Boolean by remember { mutableStateOf(false) }
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            if (time != null) {
                TextButton(onClick = { editing = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Changer l'heure")
                }
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    if (editing && time != null) {
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editing = false },
            confirmButton = {
                TextButton(onClick = {
                    onTimeChange(LocalTime.of(state.hour, state.minute))
                    editing = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Annuler") } },
            title = { Text(title) },
            text = { TimeInput(state = state) },
        )
    }
}

/** Mise à jour depuis la release GitHub : vérifier, télécharger, puis confier l'APK à l'installeur Android. */
@Composable
private fun UpdateCard(state: UpdateState, actions: SettingsViewModel) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
    PulseCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Pulse ${actions.installedVersion}", style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state) {
                        UpdateState.Unknown, UpdateState.Checking -> "Recherche d'une nouvelle version…"
                        UpdateState.UpToDate -> "Tu as la dernière version."
                        is UpdateState.Available -> "La version ${state.update.version} est disponible."
                        is UpdateState.Downloading -> "Téléchargement de la ${state.update.version}…"
                        is UpdateState.ReadyToInstall -> "Version ${state.update.version} prête à installer."
                        is UpdateState.Failed -> state.message
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
            when (state) {
                UpdateState.UpToDate -> StatusChip("À jour", StatusTone.GOOD)
                is UpdateState.Available, is UpdateState.ReadyToInstall -> StatusChip("Nouvelle version", StatusTone.WATCH)
                else -> Unit
            }
        }
        when (state) {
            is UpdateState.Available -> {
                state.update.notes?.let { notes ->
                    Text(
                        notes.lines().filter { it.isNotBlank() }.take(4).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    "Télécharger la ${state.update.version} (${state.update.apkSizeBytes / 1_000_000} Mo)",
                    onClick = { actions.downloadUpdate(state.update) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is UpdateState.Downloading -> {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.ReadyToInstall -> {
                Spacer(Modifier.height(12.dp))
                if (actions.canInstall()) {
                    PrimaryButton(
                        "Installer la mise à jour",
                        onClick = { context.startActivity(actions.installIntent(state.apk)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "Android demande une fois d'autoriser Pulse à installer des mises à jour. Active l'option, reviens ici, puis installe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        "Autoriser Pulse à installer",
                        onClick = { context.startActivity(actions.allowInstallIntent()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        "J'ai autorisé : installer",
                        onClick = { if (actions.canInstall()) context.startActivity(actions.installIntent(state.apk)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    "Tes données, ta clé Garmin et tes réglages sont conservés.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            UpdateState.UpToDate, is UpdateState.Failed -> {
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Vérifier maintenant", onClick = actions::checkUpdates)
            }
            else -> Unit
        }
    }
}
