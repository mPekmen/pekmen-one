package net.pekmen.one.feature.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import net.pekmen.one.core.designsystem.R as DesignR
import net.pekmen.one.core.model.SkillTargets

@Composable
internal fun TopicSkillActions(
    topicId: String,
    tracked: Boolean,
    targets: SkillTargets,
    onMark: (String, Boolean) -> Unit,
    onSave: ((String, SkillTargets) -> Unit)?
) {
    var editing by rememberSaveable(topicId) { mutableStateOf(false) }
    FilterChip(
        selected = tracked,
        onClick = { onMark(topicId, !tracked) },
        label = { Text(stringResource(R.string.learning_track_as_skill)) }
    )
    if (tracked && onSave != null) {
        TextButton(onClick = { editing = true }) {
            Text(stringResource(R.string.learning_skill_targets_title))
        }
        if (editing) {
            SkillTargetEditor(targets, dismiss = { editing = false }, save = {
                onSave(topicId, it)
                editing = false
            })
        }
    }
}

@Composable
internal fun SkillTargetEditor(initial: SkillTargets, dismiss: () -> Unit, save: (SkillTargets) -> Unit) {
    var daily by rememberSaveable { mutableStateOf(initial.dailyMinutes?.toString().orEmpty()) }
    var weekly by rememberSaveable { mutableStateOf(initial.weeklyMinutes?.toString().orEmpty()) }
    var rating by rememberSaveable { mutableStateOf(initial.selfRating?.toString().orEmpty()) }
    val dailyValid = isOptionalNumberInRange(daily, SkillTargets.MAX_DAILY_MINUTES)
    val weeklyValid = isOptionalNumberInRange(weekly, SkillTargets.MAX_WEEKLY_MINUTES)
    val ratingValid = isOptionalNumberInRange(rating, SkillTargets.MAX_RATING)

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.learning_skill_targets_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.learning_skill_targets_local))
                SkillNumberField(daily, { daily = it }, R.string.learning_skill_daily_target, dailyValid)
                SkillNumberField(weekly, { weekly = it }, R.string.learning_skill_weekly_target, weeklyValid)
                SkillNumberField(rating, { rating = it }, R.string.learning_skill_self_rating, ratingValid)
            }
        },
        confirmButton = {
            TextButton(
                enabled = dailyValid && weeklyValid && ratingValid,
                onClick = { save(SkillTargets(daily.toIntOrNull(), weekly.toIntOrNull(), rating.toIntOrNull())) }
            ) { Text(stringResource(DesignR.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(DesignR.string.action_cancel)) } }
    )
}

private fun isOptionalNumberInRange(value: String, upperBound: Int): Boolean =
    value.isEmpty() || value.toIntOrNull()?.let { it in 1..upperBound } == true

@Composable
private fun SkillNumberField(value: String, update: (String) -> Unit, label: Int, valid: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) update(it) },
        label = { Text(stringResource(label)) },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}
