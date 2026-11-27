package net.pekmen.one.account

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.pekmen.one.R
import net.pekmen.one.core.model.PhaseAlertPreference

@Composable
internal fun PhaseAlertPanel(account: ActiveAccount) {
    val store = account.container.userPreferencesDataStore
    val prefs by store.phaseAlerts.collectAsStateWithLifecycle(PhaseAlertPreference())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Text(stringResource(R.string.phase_alert_title), style = MaterialTheme.typography.titleMedium)
    PhaseSwitch(stringResource(R.string.phase_alert_sound), prefs.sound) {
        scope.launch { store.setPhaseSound(it) }
    }
    PhaseSwitch(stringResource(R.string.phase_alert_vibration), prefs.vibration) {
        scope.launch { store.setPhaseVibration(it) }
    }
    Text(stringResource(R.string.phase_alert_exact_help))
    TextButton(onClick = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        })
    }) { Text(stringResource(R.string.phase_alert_system)) }
}

@Composable
private fun PhaseSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
