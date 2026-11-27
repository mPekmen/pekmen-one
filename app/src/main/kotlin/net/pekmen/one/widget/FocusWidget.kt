package net.pekmen.one.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.ButtonDefaults
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity as actionStartWidgetActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.mapLatest
import net.pekmen.one.MainActivity
import net.pekmen.one.PekmenApplication
import net.pekmen.one.R
import net.pekmen.one.account.AccountAccess
import net.pekmen.one.core.designsystem.format.PekmenFormatters
import net.pekmen.one.core.model.ThemePreference
import net.pekmen.one.core.model.FocusSessionStatus

class CompactFocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = CompactFocusWidget()
}

class WideFocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = WideFocusWidget()
}

class CompactFocusWidget : FocusWidget(wide = false)
class WideFocusWidget : FocusWidget(wide = true)

abstract class FocusWidget(private val wide: Boolean) : GlanceAppWidget() {
    override val stateDefinition = null
    override val sizeMode = if (wide) {
        SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(230.dp, 110.dp), DpSize(230.dp, 150.dp)))
    } else {
        SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(110.dp, 150.dp)))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as PekmenApplication
        val initial = app.readFocusWidget(wide)
        provideContent {
            val snapshots = remember(app, wide) { app.widgetRevision.mapLatest { app.readFocusWidget(wide) } }
            val snapshot by snapshots.collectAsState(initial = initial)
            val access by app.accounts.access.collectAsState()
            val readyId = (access as? AccountAccess.Personal)?.takeIf { it.setup.completed }?.account?.id?.value
            RenderFocusWidget(snapshot?.takeIf { readyId == it.ownerId }, wide && LocalSize.current.width >= 230.dp)
        }
    }
}

@Composable
private fun RenderFocusWidget(state: FocusWidgetState?, wide: Boolean) {
    val context = LocalContext.current
    val theme = state?.theme ?: ThemePreference.SYSTEM
    val background = widgetColor(context, theme, R.color.widget_surface, Color(0xFFF4EEFF), Color(0xFF19142B))
    val foreground = widgetColor(context, theme, R.color.widget_foreground, Color(0xFF282040), Color(0xFFF0E9FF))
    val accent = widgetColor(context, theme, R.color.widget_accent, Color(0xFF6743AA), Color(0xFFCAAFFF))
    Column(
        modifier = GlanceModifier.fillMaxSize().background(background).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (state == null) {
            Text(context.getString(R.string.widget_locked), style = TextStyle(color = foreground), maxLines = 1)
            Button(context.getString(R.string.widget_open), actionStartActivity<MainActivity>(),
                colors = ButtonDefaults.buttonColors(accent, background))
        } else {
            if (!wide) Text(
                context.getString(R.string.app_name), style = TextStyle(color = foreground, fontSize = 11.sp)
            )
            WidgetTimer(state, foreground)
            WidgetSummary(state, foreground, accent, background)
            if (wide) WidgetDetails(state, foreground, accent, background)
            WidgetControls(state, wide, accent, background)
        }
    }
}

private fun widgetColor(
    context: Context, theme: ThemePreference, systemColor: Int, day: Color, night: Color
): ColorProvider = ColorProvider(
    when (theme) {
        ThemePreference.SYSTEM -> Color(context.getColor(systemColor))
        ThemePreference.LIGHT -> day
        ThemePreference.DARK -> night
    }
)

@Composable
private fun WidgetSummary(
    state: FocusWidgetState, foreground: ColorProvider, accent: ColorProvider, surface: ColorProvider
) {
    val context = LocalContext.current
    val duration = PekmenFormatters.formatHumanDuration(context, state.todayFocusSeconds)
    val today = if (state.goalMinutes > 0) {
        context.getString(R.string.widget_progress_summary, duration, state.goalMinutes)
    } else context.getString(R.string.widget_today, duration)
    Text(today, style = TextStyle(color = foreground, fontSize = 11.sp), maxLines = 1)
    val progress = widgetProgress(state.todayFocusSeconds, state.goalMinutes)
    val track = ColorProvider(accent.getColor(context).copy(alpha = 0.22f).compositeOver(surface.getColor(context)))
    if (progress > 0f) {
        LinearProgressIndicator(progress, GlanceModifier.fillMaxWidth(), color = accent, backgroundColor = track)
    } else if (state.goalMinutes > 0) {
        Spacer(GlanceModifier.fillMaxWidth().height(4.dp).background(track))
    }
}

@Composable
private fun WidgetTimer(state: FocusWidgetState, foreground: ColorProvider) {
    val context = LocalContext.current
    val clock = state.clock
    val base = clock?.baseElapsedMs
    if (base != null) {
        val remote = RemoteViews(context.packageName, R.layout.widget_focus_chronometer).apply {
            setTextColor(R.id.widget_focus_chrono, foreground.getColor(context).toArgb())
            setChronometer(R.id.widget_focus_chrono, base, null, true)
            setChronometerCountDown(R.id.widget_focus_chrono, clock.countdown)
        }
        AndroidRemoteViews(remote, modifier = GlanceModifier.fillMaxWidth())
    } else {
        Text(
            PekmenFormatters.formatClock(clock?.seconds ?: 0),
            style = TextStyle(color = foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        )
    }
}

internal fun widgetProgress(seconds: Long, goalMinutes: Int): Float =
    if (goalMinutes <= 0) 0f else (seconds / (goalMinutes * 60f)).coerceIn(0f, 1f)

@Composable
private fun WidgetControls(
    state: FocusWidgetState, wide: Boolean, accent: ColorProvider, surface: ColorProvider
) {
    val context = LocalContext.current
    val session = state.session?.session
    val colors = ButtonDefaults.buttonColors(accent, surface)
    Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (session?.status == FocusSessionStatus.AWAITING_NEXT_PHASE && session.awaitingNextPhase == null) {
            Button(context.getString(R.string.widget_open), actionStartActivity<MainActivity>(), colors = colors)
        } else {
            val control = widgetControl(session?.status)
            Button(context.getString(control.label), widgetAction(state, control.command), colors = colors)
        }
        if (wide && session != null) {
            Button(
                context.getString(R.string.widget_finish), widgetAction(state, WidgetCommand.FINISH), colors = colors
            )
        }
    }
}

@Composable
private fun WidgetDetails(
    state: FocusWidgetState, foreground: ColorProvider, accent: ColorProvider, surface: ColorProvider
) {
    val context = LocalContext.current
    state.session?.profile?.let { profile ->
        val name = PekmenFormatters.profileDisplayName(context, profile)
        Text(
            listOfNotNull(name, state.subject).joinToString(" · "),
            style = TextStyle(color = foreground),
            maxLines = 1
        )
    }
    state.nextEvent?.takeIf { state.session == null && LocalSize.current.height >= 150.dp }?.let { event ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                context.getString(R.string.widget_next_event, event.title),
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = foreground),
                maxLines = 1
            )
            if (state.session == null) {
                val action = if (event.allDay) actionStartWidgetActivity(calendarWidgetIntent(context, state))
                else widgetAction(state, WidgetCommand.EVENT)
                val label = if (event.allDay) R.string.widget_choose_duration else R.string.widget_start_event
                Button(context.getString(label), action, colors = ButtonDefaults.buttonColors(accent, surface))
            }
        }
    }
}

private fun calendarWidgetIntent(context: Context, state: FocusWidgetState): Intent =
    Intent(context, MainActivity::class.java).apply {
        val event = requireNotNull(state.nextEvent)
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra(WIDGET_OWNER_EXTRA, state.ownerId)
        putExtra(WIDGET_EVENT_EXTRA, event.eventId)
        putExtra(WIDGET_BEGIN_EXTRA, event.beginWallMs)
    }
