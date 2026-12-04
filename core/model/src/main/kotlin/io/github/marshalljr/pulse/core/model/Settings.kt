package io.github.marshalljr.pulse.core.model

import java.time.LocalDate
import java.time.LocalTime

enum class Sensitivity(val label: String, val zShift: Double, val qualifyingNights: Int) {
    LENIENT("Souple", zShift = 0.5, qualifyingNights = 3),
    BALANCED("Équilibré", zShift = 0.0, qualifyingNights = 2),
    SENSITIVE("Sensible", zShift = -0.5, qualifyingNights = 2),
    ;

    companion object {
        fun fromKey(key: String?): Sensitivity = entries.firstOrNull { it.name == key } ?: BALANCED
    }
}

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class UserSettings(
    val sensitivity: Sensitivity = Sensitivity.BALANCED,
    val morningReportEnabled: Boolean = true,
    val morningReportTime: LocalTime = LocalTime.of(8, 0),
    val eveningReportEnabled: Boolean = true,
    val eveningReportTime: LocalTime = LocalTime.of(21, 30),
    val signalNotificationsEnabled: Boolean = true,
    val sleepNeedMinutes: Int = 450,
    val baselineWindowDays: Int = 28,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val apiKeyConfigured: Boolean = false,
    val apiKeyExpiresOn: LocalDate? = null,
)
