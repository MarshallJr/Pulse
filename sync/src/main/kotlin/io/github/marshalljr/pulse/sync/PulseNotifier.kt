package io.github.marshalljr.pulse.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Notifications sobres : une par rapport, une seule à l'ouverture d'un signal. */
@Singleton
class PulseNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_MORNING, "Bilan du matin", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_EVENING, "Rapport du soir", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_SIGNALS, "Signaux inhabituels", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Plusieurs indicateurs hors de tes habitudes sur plusieurs nuits"
                },
                NotificationChannel(CHANNEL_UPDATES, "Mises à jour de Pulse", NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    fun morning(title: String, text: String) = notify(ID_MORNING, CHANNEL_MORNING, title, text)

    fun evening(title: String, text: String) = notify(ID_EVENING, CHANNEL_EVENING, title, text)

    fun signal(title: String, text: String) = notify(ID_SIGNAL, CHANNEL_SIGNALS, title, text)

    fun update(version: String) = notify(
        ID_UPDATE,
        CHANNEL_UPDATES,
        "Pulse $version est disponible",
        "Ouvre Réglages > Mises à jour pour l'installer. Tes données sont conservées.",
    )

    private fun notify(id: Int, channel: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val launch: Intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?: return
        val pending: PendingIntent = PendingIntent.getActivity(
            context, id, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private companion object {
        const val CHANNEL_MORNING = "morning"
        const val CHANNEL_EVENING = "evening"
        const val CHANNEL_SIGNALS = "signals"
        const val CHANNEL_UPDATES = "updates"
        const val ID_MORNING = 1
        const val ID_EVENING = 2
        const val ID_SIGNAL = 3
        const val ID_UPDATE = 4
    }
}
