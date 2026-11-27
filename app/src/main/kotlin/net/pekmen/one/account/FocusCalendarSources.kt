package net.pekmen.one.account

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.pekmen.one.PekmenApplication
import net.pekmen.one.R
import net.pekmen.one.widget.availableFocusCalendarEvents

@Composable
internal fun FocusCalendarSources(account: ActiveAccount) {
    val local = account.container
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext as PekmenApplication
    var calendars by remember(account) { mutableStateOf<Map<Long, String>?>(null) }
    val selected by local.userPreferencesDataStore.widgetSuggestions.calendarIds.collectAsStateWithLifecycle(emptySet())
    TextButton(onClick = {
        scope.launch {
            calendars = local.availableFocusCalendarEvents(local.diagnosticsRepository.currentWallTimeMs())
                .mapNotNull { event -> event.calendarId?.let { id -> id to event.calendarDisplayName.orEmpty() } }
                .toMap()
        }
    }) { Text(stringResource(R.string.widget_calendar_sources)) }
    if (calendars?.isEmpty() == true) Text(stringResource(R.string.widget_calendar_no_sources))
    calendars.orEmpty().forEach { (id, name) ->
        val enabled = id.toString() in selected
        val label = name.takeUnless { it.isBlank() || '@' in it }
            ?: stringResource(R.string.widget_calendar_number, id)
        Row(
            modifier = Modifier.heightIn(min = 48.dp).toggleable(enabled, role = Role.Checkbox) { checked ->
                scope.launch {
                    local.userPreferencesDataStore.widgetSuggestions.selectCalendar(id, checked)
                    app.requestFocusWidgetsUpdate()
                }
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = enabled, onCheckedChange = null)
            Text(label)
        }
    }
}
