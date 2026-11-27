package net.pekmen.one.feature.settings

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import net.pekmen.one.core.designsystem.format.localizedName
import net.pekmen.one.core.model.FocusProfile
import net.pekmen.one.core.platform.samsung.RoutineFocusEvent
import net.pekmen.one.core.platform.samsung.SamsungRoutineBridgeHelper

@Composable
internal fun ZenAndSamsungBridgeCard(
    zenIntegrationEnabled: Boolean,
    routineKeywordEnabled: Boolean,
    hasPolicyAccess: Boolean,
    onToggleZenIntegration: (Boolean) -> Unit,
    onToggleRoutineKeyword: (Boolean) -> Unit,
    onOpenDndPolicySettings: () -> Unit,
    profiles: List<FocusProfile>
) {
    val context = LocalContext.current
    val setupSteps = remember(context) { SamsungRoutineBridgeHelper.oneUiSetupSteps(context) }
    var guideExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_system_bridges_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            SwitchSettingRow(
                label = stringResource(R.string.settings_zen_integration_label),
                checked = zenIntegrationEnabled,
                onCheckedChange = onToggleZenIntegration
            )
            DiagnosticRow(
                title = stringResource(R.string.settings_dnd_policy_access_title),
                status = if (hasPolicyAccess) {
                    stringResource(R.string.settings_status_granted)
                } else {
                    stringResource(R.string.settings_status_missing)
                },
                actionLabel = stringResource(R.string.settings_action_open_system),
                onAction = onOpenDndPolicySettings
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchSettingRow(
                label = stringResource(R.string.settings_routine_keyword_label),
                checked = routineKeywordEnabled,
                onCheckedChange = onToggleRoutineKeyword
            )
            if (routineKeywordEnabled) {
                TextButton(onClick = { guideExpanded = !guideExpanded }) {
                    Text(stringResource(R.string.samsung_routine_guide))
                }
                if (guideExpanded) setupSteps.forEachIndexed { index, step ->
                    Text(
                        text = stringResource(R.string.samsung_numbered_step, index + 1, step),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                profiles.forEach { RoutineProfileCodes(it) }
            }
        }
    }
}

@Composable
private fun RoutineProfileCodes(profile: FocusProfile) {
    var expanded by remember(profile.id) { mutableStateOf(false) }
    val context = LocalContext.current
    TextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(R.string.settings_routine_profile_codes, profile.localizedName()))
    }
    if (expanded) {
        RoutineFocusEvent.entries.forEach { event ->
            val code = SamsungRoutineBridgeHelper.keyword(profile, event)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    code, modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1
                )
                TextButton(onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(code, code))
                }) { Text(stringResource(R.string.samsung_copy_code, event.name.removePrefix("FOCUS_"))) }
            }
        }
    }
}

internal fun openDndPolicySettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    runCatching { context.startActivity(intent) }
}
