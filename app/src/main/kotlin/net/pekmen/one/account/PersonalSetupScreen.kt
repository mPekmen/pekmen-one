package net.pekmen.one.account

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import net.pekmen.one.R
import net.pekmen.one.core.designsystem.format.PekmenFormatters
import net.pekmen.one.core.designsystem.format.localizedName
import net.pekmen.one.core.model.FocusProfile
import net.pekmen.one.core.model.BuiltInProfileSlug
import net.pekmen.one.core.model.PersonalSetup

@Composable
@Suppress("CyclomaticComplexMethod") // Step validation, navigation and persistence share one wizard draft.
internal fun PersonalSetupScreen(accounts: PekmenAccounts, active: AccountAccess.Personal) {
    val account = active.account
    val action = rememberAccountAction()
    var draft by remember(account) {
        mutableStateOf(
            active.setup.copy(
                name = active.setup.name.ifBlank { account.name.orEmpty() },
                step = active.setup.step.coerceIn(0, 2)
            )
        )
    }
    var legacyCount by remember(account) { mutableIntStateOf(0) }
    var legacyDialog by remember { mutableStateOf(false) }
    var signOutDialog by remember { mutableStateOf(false) }
    val profiles by account.container.profileRepository.profiles.collectAsStateWithLifecycle(emptyList())

    LaunchedEffect(account) {
        try {
            legacyCount = accounts.legacyCount(account)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            action.run { legacyCount = accounts.legacyCount(account) }
        }
    }

    val moveBack = {
        if (draft.step == 0) {
            signOutDialog = true
        } else {
            action.run {
                val previous = draft.copy(step = draft.step - 1)
                accounts.saveDraft(account, previous)
                draft = previous
            }
        }
    }
    BackHandler { if (!action.busy) moveBack() }

    AccountPage {
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.setup_progress, draft.step + 1, 3))
        when (draft.step) {
            0 -> {
                ProfileFields(draft.name, draft.username, { draft = draft.copy(name = it) }, {
                    draft = draft.copy(username = it)
                })
                if (legacyCount > 0) {
                    OutlinedButton(onClick = { legacyDialog = true }, enabled = !action.busy) {
                        Text(stringResource(R.string.setup_legacy, legacyCount))
                    }
                }
            }
            1 -> SetupFocusForm(draft, profiles) { draft = it }
            2 -> {
                SetupReview(draft, profiles)
                SetupTextField(
                    draft.firstLesson, { draft = draft.copy(firstLesson = it.take(80)) }, R.string.setup_lesson
                )
                SetupPermissions()
            }
        }
        val validFocus = draft.purpose.isNotBlank() && draft.categories.isNotEmpty() &&
            draft.hasValidGoals() && profiles.any { it.id == draft.profileId }
        val ready = when (draft.step) {
            0 -> draft.hasValidIdentity()
            1 -> validFocus
            2 -> validFocus && draft.hasValidIdentity()
            else -> false
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = moveBack, enabled = !action.busy) {
                Text(stringResource(if (draft.step == 0) R.string.auth_sign_out else R.string.account_back))
            }
            Button(enabled = ready && !action.busy, onClick = {
                action.run {
                    if (draft.step == 2) {
                        accounts.finishSetup(account, draft)
                    } else {
                        val next = draft.copy(step = draft.step + 1)
                        accounts.saveDraft(account, next)
                        draft = next
                    }
                }
            }) { Text(stringResource(if (draft.step == 2) R.string.setup_finish else R.string.setup_next)) }
        }
        AccountActionFeedback(action)
    }

    if (legacyDialog) {
        ConfirmAction(R.string.setup_legacy_title, R.string.setup_legacy_description, R.string.setup_legacy_confirm, {
            legacyDialog = false
        }) {
            legacyDialog = false
            action.run {
                accounts.claimLegacy(account)
                legacyCount = 0
            }
        }
    }
    if (signOutDialog) {
        SignOutConfirmation(account.cloud?.hasPendingChanges, onDismiss = { signOutDialog = false }) {
            signOutDialog = false
            action.run { accounts.signOut() }
        }
    }
}

@Composable
private fun SetupReview(draft: PersonalSetup, profiles: List<FocusProfile>) {
    Text(stringResource(R.string.setup_review), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.setup_review_identity, draft.name, draft.username))
    Text(draft.purpose)
    val context = LocalContext.current
    Text(stringResource(
        R.string.setup_review_goals,
        PekmenFormatters.formatHumanDuration(context, draft.dailyGoalMinutes * 60L),
        PekmenFormatters.formatHumanDuration(context, draft.weeklyGoalMinutes * 60L)
    ))
    val profile = profiles.firstOrNull { it.id == draft.profileId }
    if (profile != null) Text(profile.localizedName())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupFocusForm(draft: PersonalSetup, profiles: List<FocusProfile>, update: (PersonalSetup) -> Unit) {
    SetupTextField(draft.purpose, { update(draft.copy(purpose = it.take(120))) }, R.string.setup_purpose)
    Message(R.string.setup_categories)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        profiles.filter { it.builtInSlug != BuiltInProfileSlug.CUSTOM }.forEach { profile ->
            val selected = profile.id in draft.categories
            FilterChip(
                selected = selected,
                onClick = {
                    val ids = if (selected) draft.categories - profile.id else draft.categories + profile.id
                    update(draft.copy(categories = ids))
                },
                label = { Text(profile.localizedName()) }
            )
        }
    }
    val dailyError = if (draft.hasValidDailyGoal()) null else R.string.setup_daily_range
    val weeklyError = when {
        draft.weeklyGoalMinutes !in 1..PersonalSetup.MAX_WEEKLY_MINUTES -> R.string.setup_weekly_range
        draft.hasValidDailyGoal() && !draft.hasValidWeeklyGoal() -> R.string.setup_weekly_below_daily
        else -> null
    }
    SetupGoalField(
        draft.dailyGoalMinutes, { update(draft.copy(dailyGoalMinutes = it)) }, R.string.setup_daily, dailyError
    )
    SetupGoalField(
        draft.weeklyGoalMinutes, { update(draft.copy(weeklyGoalMinutes = it)) }, R.string.setup_weekly, weeklyError
    )
    Message(R.string.setup_profile)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        profiles.forEach { profile ->
            FilterChip(
                selected = profile.id == draft.profileId,
                onClick = { update(draft.copy(profileId = profile.id)) },
                label = { Text(profile.localizedName()) }
            )
        }
    }
}

@Composable
internal fun SetupGoalField(minutes: Int, setMinutes: (Int) -> Unit, @StringRes label: Int, @StringRes error: Int?) {
    val context = LocalContext.current
    OutlinedTextField(
        value = if (minutes == 0) "" else minutes.toString(),
        onValueChange = { raw ->
            if (raw.length <= 5 && raw.all(Char::isDigit)) setMinutes(raw.toIntOrNull() ?: 0)
        },
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = {
            Text(if (error != null) stringResource(error) else
                PekmenFormatters.formatHumanDuration(context, minutes * 60L))
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SetupPermissions() {
    Message(R.string.setup_permissions)
    SetupPermission(Manifest.permission.READ_CALENDAR, R.string.setup_calendar)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        SetupPermission(Manifest.permission.POST_NOTIFICATIONS, R.string.setup_notifications)
    }
}

@Composable
private fun SetupPermission(permission: String, label: Int) {
    val context = LocalContext.current
    fun grantedNow() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember(permission, context) { mutableStateOf(grantedNow()) }
    var denied by remember(permission) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = grantedNow() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    if (granted) {
        Text(stringResource(R.string.setup_permission_status, stringResource(label)))
    } else {
        OutlinedButton(onClick = { launcher.launch(permission) }) { Text(stringResource(label)) }
        if (denied) Message(R.string.setup_permission_denied)
    }
}

@Composable
internal fun AccountProfileScreen(
    accounts: PekmenAccounts,
    active: AccountAccess.Personal,
    onBack: () -> Unit
) {
    var name by remember { mutableStateOf(active.setup.name) }
    var username by remember { mutableStateOf(active.setup.username) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var editPreferences by remember { mutableStateOf(false) }
    val action = rememberAccountAction()
    BackHandler(!action.busy, onBack)
    AccountPage {
        Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineSmall)
        Text(active.account.email)
        ProfileFields(name, username, { name = it; saved = false }, { username = it; saved = false })
        Button(
            onClick = {
                action.run {
                    accounts.updateProfile(active.account, name, username)
                    saved = true
                }
            },
            enabled = active.setup.copy(name = name, username = username).hasValidIdentity() && !action.busy
        ) { Text(stringResource(R.string.account_save)) }
        if (saved) Message(R.string.account_saved)
        TextButton(onClick = { editPreferences = !editPreferences }, enabled = !action.busy) {
            Text(stringResource(R.string.account_focus_preferences))
        }
        if (editPreferences) {
            FocusPreferencesEditor(accounts, active) { editPreferences = false }
        }
        CloudSyncPanel(accounts, active.account)
        FocusCalendarSources(active.account)
        PhaseAlertPanel(active.account)
        OutlinedButton(onClick = { confirmSignOut = true }, enabled = !action.busy) {
            Text(stringResource(R.string.auth_sign_out))
        }
        TextButton(onClick = onBack, enabled = !action.busy) { Text(stringResource(R.string.account_back)) }
        AccountActionFeedback(action)
    }
    if (confirmSignOut) {
        SignOutConfirmation(active.account.cloud?.hasPendingChanges, onDismiss = { confirmSignOut = false }) {
            confirmSignOut = false
            action.run { accounts.signOut() }
        }
    }
}

@Composable
private fun FocusPreferencesEditor(
    accounts: PekmenAccounts,
    active: AccountAccess.Personal,
    onSaved: () -> Unit
) {
    val profiles by active.account.container.profileRepository.profiles.collectAsStateWithLifecycle(emptyList())
    val action = rememberAccountAction()
    var draft by remember(active.setup) { mutableStateOf(active.setup) }
    SetupFocusForm(draft, profiles) { draft = it }
    val valid = draft.purpose.isNotBlank() && draft.categories.isNotEmpty() && draft.hasValidGoals()
    Button(
        enabled = valid && !action.busy && profiles.any { it.id == draft.profileId },
        onClick = {
            action.run {
                accounts.updateFocusPreferences(active.account, draft)
                onSaved()
            }
        }
    ) { Text(stringResource(R.string.account_save_focus_preferences)) }
    AccountActionFeedback(action)
}

@Composable
internal fun SignOutConfirmation(pendingChanges: Flow<Boolean>?, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val hasPendingChanges = pendingChanges?.collectAsStateWithLifecycle(initialValue = null)?.value
    val summary = when {
        hasPendingChanges == true -> R.string.account_sign_out_pending
        pendingChanges != null && hasPendingChanges == null -> R.string.account_sign_out_pending_unknown
        else -> R.string.account_sign_out_hint
    }
    ConfirmAction(R.string.auth_sign_out, summary, R.string.auth_sign_out, onDismiss, onConfirm)
}

@Composable
private fun ConfirmAction(title: Int, summary: Int, label: Int, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(summary)) },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(label)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.account_cancel)) } }
    )
}

@Composable
private fun ProfileFields(name: String, username: String, setName: (String) -> Unit, setUsername: (String) -> Unit) {
    SetupTextField(name, { setName(it.take(80)) }, R.string.setup_name)
    SetupTextField(username, { setUsername(it.take(24)) }, R.string.setup_username)
    Message(R.string.setup_username_hint)
}

@Composable
private fun SetupTextField(value: String, onChange: (String) -> Unit, label: Int) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}
