package net.pekmen.one.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import kotlinx.coroutines.flow.first
import net.pekmen.one.AppContainer
import net.pekmen.one.PekmenApplication
import net.pekmen.one.R
import net.pekmen.one.core.model.CalendarFocusRequest
import net.pekmen.one.core.model.FocusSessionStatus

internal const val WIDGET_OWNER_EXTRA = "net.pekmen.one.widget.OWNER"
internal const val WIDGET_EVENT_EXTRA = "net.pekmen.one.widget.EVENT"
internal const val WIDGET_BEGIN_EXTRA = "net.pekmen.one.widget.BEGIN"

internal enum class WidgetCommand { START, PAUSE, RESUME, NEXT, EVENT, FINISH }
internal data class WidgetControl(val label: Int, val command: WidgetCommand)

internal fun widgetControl(status: FocusSessionStatus?): WidgetControl = when (status) {
    FocusSessionStatus.RUNNING -> WidgetControl(R.string.widget_pause, WidgetCommand.PAUSE)
    FocusSessionStatus.PAUSED -> WidgetControl(R.string.widget_resume, WidgetCommand.RESUME)
    FocusSessionStatus.AWAITING_NEXT_PHASE -> WidgetControl(R.string.widget_next_phase, WidgetCommand.NEXT)
    else -> WidgetControl(R.string.widget_start, WidgetCommand.START)
}

private val OWNER = ActionParameters.Key<String>("owner")
private val SESSION = ActionParameters.Key<String>("session")
private val COMMAND = ActionParameters.Key<String>("command")
private val EVENT = ActionParameters.Key<Long>("event")
private val BEGIN = ActionParameters.Key<Long>("begin")

internal fun widgetAction(state: FocusWidgetState, command: WidgetCommand): Action =
    actionRunCallback<FocusWidgetAction>(
        actionParametersOf(
            OWNER to state.ownerId,
            SESSION to state.session?.session?.id.orEmpty(),
            COMMAND to command.name,
            EVENT to (state.nextEvent?.eventId ?: -1L),
            BEGIN to (state.nextEvent?.beginWallMs ?: -1L)
        )
    )

class FocusWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as PekmenApplication
        app.accounts.restore()
        app.accounts.withReadyAccount { account ->
            if (account.id.value != parameters[OWNER]) return@withReadyAccount
            val local = account.container
            val active = local.sessionRepository.activeSession.first()
            val command = WidgetCommand.entries.firstOrNull { it.name == parameters[COMMAND] }
                ?: return@withReadyAccount
            if (!widgetActionMatches(parameters[SESSION], active?.session?.id, active?.session?.status, command)) {
                return@withReadyAccount
            }
            when (command) {
                WidgetCommand.START -> local.startWidgetFocus()
                WidgetCommand.PAUSE, WidgetCommand.RESUME, WidgetCommand.NEXT -> {
                    val session = requireNotNull(active).session
                    local.sessionRepository.controlExpectedSession(session.id, session.status)
                }
                WidgetCommand.EVENT -> local.startWidgetEvent(parameters[EVENT], parameters[BEGIN])
                WidgetCommand.FINISH -> local.sessionRepository.finishExpectedSession(requireNotNull(active).session.id)
            }
        }
        app.requestFocusWidgetsUpdate()
    }
}

internal fun widgetActionMatches(
    expected: String?,
    current: String?,
    status: FocusSessionStatus?,
    command: WidgetCommand
): Boolean {
    if (expected != current.orEmpty()) return false
    return when (command) {
        WidgetCommand.START, WidgetCommand.EVENT -> current == null
        WidgetCommand.PAUSE -> status == FocusSessionStatus.RUNNING
        WidgetCommand.RESUME -> status == FocusSessionStatus.PAUSED
        WidgetCommand.NEXT -> status == FocusSessionStatus.AWAITING_NEXT_PHASE
        WidgetCommand.FINISH -> current != null && status in setOf(
            FocusSessionStatus.RUNNING, FocusSessionStatus.PAUSED, FocusSessionStatus.AWAITING_NEXT_PHASE
        )
    }
}

private suspend fun AppContainer.startWidgetFocus() {
    val profile = preferredActiveFocusProfile() ?: return
    sessionRepository.startSession(profile.id, profile.defaultMode)
}

private suspend fun AppContainer.startWidgetEvent(id: Long?, begin: Long?) {
    val now = diagnosticsRepository.currentWallTimeMs()
    val event = widgetCalendarEvents(now).firstOrNull { it.eventId == id && it.beginWallMs == begin } ?: return
    CalendarFocusRequest.fromEvent(event)?.let { startCalendarFocus(it) }
}
