package net.pekmen.one.widget

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.pekmen.one.AppContainer
import net.pekmen.one.PekmenApplication
import net.pekmen.one.core.data.SystemDiagnosticsRepository
import net.pekmen.one.core.model.ActiveSessionSnapshot
import net.pekmen.one.core.model.CalendarReadResult
import net.pekmen.one.core.model.EffectiveDayCalculator
import net.pekmen.one.core.model.ExternalCalendarItem
import net.pekmen.one.core.model.FocusSessionStatus
import net.pekmen.one.core.model.FocusTimeMath
import net.pekmen.one.core.model.ThemePreference
import kotlinx.coroutines.flow.first

internal data class WidgetClock(val seconds: Long, val baseElapsedMs: Long?, val countdown: Boolean)

internal data class FocusWidgetState(
    val ownerId: String,
    val theme: ThemePreference,
    val todayFocusSeconds: Long,
    val goalMinutes: Int,
    val session: ActiveSessionSnapshot?,
    val clock: WidgetClock?,
    val subject: String?,
    val nextEvent: ExternalCalendarItem?
)

internal suspend fun PekmenApplication.readFocusWidget(wide: Boolean): FocusWidgetState? {
    accounts.restore()
    return accounts.withReadyAccount { account ->
        val local = account.container
        val prefs = local.userPreferencesRepository.preferences.first()
        val diagnostics = local.diagnosticsRepository
        val now = diagnostics.currentWallTimeMs()
        val day = EffectiveDayCalculator.effectiveDateFor(now, diagnostics.currentZoneId(), prefs.dayRolloverHour)
        val active = local.sessionRepository.activeSession.first()
        val summary = local.historyRepository.observeDailySummary(day).first()
        val subject = if (wide) active?.session?.subjectId?.let { id ->
            local.learningRepository.observeSubjects().first().firstOrNull { it.id == id }?.title
        } else null
        FocusWidgetState(
            ownerId = account.id.value,
            theme = prefs.themePreference,
            todayFocusSeconds = summary.netFocusSeconds,
            goalMinutes = prefs.dailyGoalFor(day.dayOfWeek),
            session = active,
            clock = active?.let { widgetClock(it, diagnostics) },
            subject = subject,
            nextEvent = if (wide) local.widgetCalendarEvents(now).firstOrNull() else null
        )
    }
}

internal suspend fun AppContainer.widgetCalendarEvents(now: Long): List<ExternalCalendarItem> =
    withContext(Dispatchers.IO) {
        val selected = userPreferencesDataStore.widgetSuggestions.calendarIds.first()
        val marked = userPreferencesDataStore.widgetSuggestions.markedEvents.first()
        if (selected.isEmpty() && marked.isEmpty()) return@withContext emptyList()
        availableFocusCalendarEvents(now).filter { isFocusSuggestion(it, selected, marked) }
    }

internal fun isFocusSuggestion(event: ExternalCalendarItem, selected: Set<String>, marked: Set<String>): Boolean {
    if (event.occurrenceKey in marked) return true
    val title = event.title.lowercase()
    return event.calendarId?.toString() in selected && excludedSuggestionWords.none(title::contains)
}

internal suspend fun AppContainer.availableFocusCalendarEvents(now: Long): List<ExternalCalendarItem> =
    withContext(Dispatchers.IO) {
        val result = plannerRepository.readCalendarEvents(now, now + 7 * 86_400_000L)
        (result as? CalendarReadResult.Available)?.events.orEmpty()
            .filter { it.endWallMs > now }.sortedBy { it.beginWallMs }
    }

private val excludedSuggestionWords = setOf(
    "hastane", "randevu", "doktor", "ulaşım", "uçuş", "hospital", "appointment", "commute", "flight"
)

private fun widgetClock(active: ActiveSessionSnapshot, diagnostics: SystemDiagnosticsRepository): WidgetClock {
    val elapsed = diagnostics.currentElapsedRealtimeMs()
    val boot = diagnostics.currentBootCount()
    val display = FocusTimeMath.computeDisplayClock(active, elapsed, boot)
    val open = active.openSegment
    val canTick = active.session.status == FocusSessionStatus.RUNNING && open?.bootCount == boot
    val anchor = open?.takeIf { canTick && elapsed >= it.startedAtElapsedMs }?.let { segment ->
        val planned = segment.plannedDurationMs
        if (planned != null) (segment.startedAtElapsedMs + planned).takeIf { it > elapsed }
        else elapsed - display.primarySeconds * 1000L
    }
    return WidgetClock(display.primarySeconds, anchor, display.isCountdown)
}
