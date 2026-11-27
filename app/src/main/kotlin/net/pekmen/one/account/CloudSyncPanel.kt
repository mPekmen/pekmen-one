package net.pekmen.one.account

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.pekmen.one.R
import java.text.DateFormat
import java.util.Date

@Composable
internal fun CloudRecoveryScreen(accounts: PekmenAccounts) {
    val scope = rememberCoroutineScope()
    AccountPage {
        Text(stringResource(R.string.cloud_recovery_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.cloud_recovery_failed))
        Button(onClick = { scope.launch { accounts.retryCloudRecovery() } }) {
            Text(stringResource(R.string.cloud_retry))
        }
        OutlinedButton(onClick = { scope.launch { accounts.signOut() } }) {
            Text(stringResource(R.string.auth_sign_out))
        }
    }
}

@Composable
internal fun CloudSyncPanel(accounts: PekmenAccounts, account: ActiveAccount) {
    Text(stringResource(R.string.cloud_sync_title), style = MaterialTheme.typography.titleMedium)
    val cloud = account.cloud
    if (cloud == null) {
        Text(stringResource(R.string.cloud_unavailable))
        return
    }
    val scope = rememberCoroutineScope()
    val status by accounts.syncStatus.collectAsStateWithLifecycle()
    val pending by cloud.pending.collectAsStateWithLifecycle(initialValue = null)
    val setupPending by cloud.setupPending.collectAsStateWithLifecycle(initialValue = true)
    val lastSuccessful by cloud.lastSuccessful.collectAsStateWithLifecycle(initialValue = null)
    val count = pending?.plus(if (setupPending) 1 else 0)
    count?.let { Text(stringResource(R.string.cloud_pending, it)) }
    lastSuccessful?.let {
        Text(stringResource(R.string.cloud_last_sync, DateFormat.getDateTimeInstance().format(Date(it))))
    }
    val message = when {
        status.running -> R.string.cloud_running
        status.failed -> R.string.cloud_failed
        lastSuccessful != null && count == 0 -> R.string.cloud_recoverable
        else -> R.string.cloud_unconfirmed
    }
    Text(stringResource(message))
    OutlinedButton(
        onClick = { scope.launch { accounts.syncPersonal(account.id.value) } },
        enabled = !status.running
    ) { Text(stringResource(if (status.failed) R.string.cloud_retry else R.string.cloud_sync_now)) }
}
