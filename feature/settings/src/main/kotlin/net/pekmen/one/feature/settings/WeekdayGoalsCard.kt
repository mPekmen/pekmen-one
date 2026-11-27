package net.pekmen.one.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.pekmen.one.core.model.UserPreferences
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun WeekdayGoalsCard(prefs: UserPreferences, onSave: (Int, Int?) -> Unit) {
    var day by rememberSaveable { mutableStateOf(DayOfWeek.MONDAY) }
    val existing = prefs.weekdayGoals[day.value]
    var text by rememberSaveable(day, existing) { mutableStateOf(existing?.toString().orEmpty()) }
    val minutes = text.toIntOrNull()?.takeIf { it in 0..1440 }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_weekday_goals), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_weekday_goal_default, prefs.dailyGoalMinutes))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DayOfWeek.entries) { option ->
                    FilterChip(
                        selected = day == option,
                        onClick = { day = option },
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = { Text(option.getDisplayName(TextStyle.FULL, Locale.getDefault())) }
                    )
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 4 && it.all { c -> c in '0'..'9' }) text = it },
                label = { Text(stringResource(R.string.settings_weekday_goal_minutes)) },
                isError = text.isNotBlank() && minutes == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
            Row {
                TextButton(enabled = minutes != null, onClick = { onSave(day.value, minutes) }) {
                    Text(stringResource(R.string.settings_weekday_goal_save))
                }
                TextButton(enabled = existing != null, onClick = { onSave(day.value, null) }) {
                    Text(stringResource(R.string.settings_weekday_goal_reset))
                }
            }
        }
    }
}
