package io.github.marshalljr.pulse.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.marshalljr.pulse.core.analytics.EveningReport
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.SignalRepository
import io.github.marshalljr.pulse.core.data.SyncOutcome
import io.github.marshalljr.pulse.core.data.SyncRepository
import io.github.marshalljr.pulse.core.data.UpdateRepository
import io.github.marshalljr.pulse.core.datastore.AppState
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.UserSettings
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Tâche unique exécutée toutes les 30 minutes : décide s'il faut synchroniser,
 * puis envoie le bilan du matin, le rapport du soir et la notification de signal au bon moment.
 */
@HiltWorker
class PulseWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncRepository: SyncRepository,
    private val healthRepository: HealthRepository,
    private val signalRepository: SignalRepository,
    private val settingsStore: SettingsStore,
    private val notifier: PulseNotifier,
    private val updateRepository: UpdateRepository,
    private val clock: Clock,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings: UserSettings = settingsStore.current()
        if (!settings.apiKeyConfigured) {
            updateRepository.checkDailyForNotification()?.let { notifier.update(it.version) }
            return Result.success()
        }

        val now: LocalDateTime = LocalDateTime.now(clock)
        // Le planificateur de SyncRepository décide seul quoi demander : souvent zéro requête.
        var openedSignal: Signal? = null
        when (val outcome: SyncOutcome = syncRepository.sync()) {
            is SyncOutcome.Success -> openedSignal = outcome.openedSignal
            is SyncOutcome.Paused -> openedSignal = outcome.openedSignal
            // Une limite Garmin n'est jamais relancée ; seule une coupure réseau mérite un nouvel essai.
            is SyncOutcome.Failure -> if (outcome.retryable && runAttemptCount < 1) return Result.retry()
            SyncOutcome.UpToDate, SyncOutcome.NeedsReconnect, SyncOutcome.NotConfigured -> Unit
        }

        val overview: DayOverview = healthRepository.currentOverview()
        val appState: AppState = settingsStore.currentAppState()
        openedSignal?.let { notifySignalIfAllowed(it, settings, appState) }
        maybeSendMorning(now, overview, settings, appState)
        maybeSendEvening(now, overview, settings, appState)
        // Une requête GitHub par jour au plus, indépendante du budget Garmin.
        updateRepository.checkDailyForNotification()?.let { notifier.update(it.version) }
        return Result.success()
    }

    private suspend fun notifySignalIfAllowed(signal: Signal, settings: UserSettings, appState: AppState) {
        if (!settings.signalNotificationsEnabled) return
        // Expliqué par le journal (alcool, sport tardif…) : visible dans l'appli, sans notification.
        if (signal.explainedBy.isNotEmpty()) return
        val last: Instant? = appState.lastSignalNotificationAt
        val now: Instant = clock.instant()
        if (last != null && Duration.between(last, now) < SIGNAL_NOTIFICATION_COOLDOWN) return
        notifier.signal(
            title = "Quelques signaux à surveiller",
            text = ReportComposer.signalExplanation(signal) + " Ce n'est pas un diagnostic : observe ton ressenti.",
        )
        settingsStore.markSignalNotified(now)
        signalRepository.markNotified(signal, now)
    }

    private suspend fun maybeSendMorning(now: LocalDateTime, overview: DayOverview, settings: UserSettings, appState: AppState) {
        val today: LocalDate = now.toLocalDate()
        if (!settings.morningReportEnabled || appState.lastMorningReportDate == today) return
        if (now.toLocalTime().isBefore(settings.morningReportTime)) return
        val ready: Boolean = overview.date == today && overview.hasNight
        if (!ready && now.toLocalTime().isBefore(MORNING_GIVE_UP)) return
        val score: RecoveryScore = overview.analysis.score
        val title: String = when (score) {
            is RecoveryScore.Available -> "${score.value}/100 · ${ReportComposer.scoreHeadline(score)}"
            else -> ReportComposer.scoreHeadline(score)
        }
        val text: String = if (ready) {
            ReportComposer.morningSummary(overview.analysis, overview.openSignal)
        } else {
            "Pas encore de données pour la nuit : synchronise ta montre avec Garmin Connect."
        }
        notifier.morning(title, text)
        settingsStore.markMorningReportSent(today)
    }

    private suspend fun maybeSendEvening(now: LocalDateTime, overview: DayOverview, settings: UserSettings, appState: AppState) {
        val today: LocalDate = now.toLocalDate()
        if (!settings.eveningReportEnabled || appState.lastEveningReportDate == today) return
        if (now.toLocalTime().isBefore(settings.eveningReportTime)) return
        if (!overview.analysis.hasNightData) {
            settingsStore.markEveningReportSent(today)
            return
        }
        val report: EveningReport = ReportComposer.eveningReport(
            overview.analysis, overview.steps, overview.intensityMinutes, overview.openSignal,
        )
        notifier.evening("Ta journée en bref", "${report.unusual} ${report.tip}")
        settingsStore.markEveningReportSent(today)
    }

    companion object {
        private const val UNIQUE_NAME = "pulse-periodic"
        private val MORNING_GIVE_UP: LocalTime = LocalTime.of(11, 0)
        private val SIGNAL_NOTIFICATION_COOLDOWN: Duration = Duration.ofHours(48)

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PulseWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
