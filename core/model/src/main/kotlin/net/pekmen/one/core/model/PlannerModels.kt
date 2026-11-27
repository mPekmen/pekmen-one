package net.pekmen.one.core.model

enum class TaskRecurrenceRule {
    NONE,
    DAILY,
    WEEKLY
}

enum class TaskStatus {
    OPEN,
    COMPLETED,
    CANCELLED
}

data class PlannerTask(
    val id: String,
    val ownerUserId: String? = null,
    val title: String,
    val notes: String? = null,
    val subjectId: String? = null,
    val dueAtWallMs: Long? = null,
    val reminderAtWallMs: Long? = null,
    val recurrenceRule: TaskRecurrenceRule = TaskRecurrenceRule.NONE,
    val status: TaskStatus = TaskStatus.OPEN,
    val completedAtWallMs: Long? = null,
    val priority: Int = 1,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val lastUpdatedWallMs: Long = 0
)

data class ExternalCalendarItem(
    val eventId: Long,
    val title: String,
    val beginWallMs: Long,
    val endWallMs: Long,
    val allDay: Boolean,
    val calendarDisplayName: String? = null,
    val colorArgb: Int? = null,
    val calendarId: Long? = null
) {
    val occurrenceKey: String get() = "${calendarId ?: -1}:$eventId:$beginWallMs"
}

data class CalendarOccurrence(val eventId: Long, val beginWallMs: Long, val title: String)

data class CalendarFocusRequest(val occurrence: CalendarOccurrence, val plannedSeconds: Long) {
    companion object {
        const val MAX_SECONDS = 57_600L

        fun fromEvent(event: ExternalCalendarItem, chosenMinutes: Int? = null): CalendarFocusRequest? {
            val seconds = if (event.allDay) chosenMinutes?.times(60L) ?: return null
            else (event.endWallMs - event.beginWallMs) / 1_000L
            if (seconds < 1) return null
            return CalendarFocusRequest(
                CalendarOccurrence(event.eventId, event.beginWallMs, event.title.trim().take(200)),
                seconds.coerceAtMost(MAX_SECONDS)
            )
        }
    }
}

sealed interface CalendarReadResult {
    data class Available(val events: List<ExternalCalendarItem>) : CalendarReadResult
    data object PermissionDenied : CalendarReadResult
}

data class AgendaOverview(
    val openTasks: List<PlannerTask>,
    val completedTasks: List<PlannerTask>,
    val calendarResult: CalendarReadResult
)
