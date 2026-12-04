package io.github.marshalljr.pulse.core.model

import java.time.Instant

enum class JournalType(
    val label: String,
    /** Peut expliquer à lui seul une FC ou un stress nocturne plus élevés la nuit suivante. */
    val isConfounder: Boolean,
) {
    ALCOHOL("Alcool", isConfounder = true),
    LATE_COFFEE("Café tardif", isConfounder = true),
    SPORT("Sport", isConfounder = true),
    FEELING_UNWELL("Patraque", isConfounder = false),
    MEDICATION("Médicament", isConfounder = false),
    OTHER("Autre", isConfounder = false),
    ;

    companion object {
        fun fromKey(key: String): JournalType = entries.firstOrNull { it.name == key } ?: OTHER
    }
}

data class JournalEntry(
    val id: Long,
    val type: JournalType,
    val at: Instant,
    val note: String?,
)
