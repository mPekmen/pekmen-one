package net.pekmen.one.account

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import net.pekmen.one.core.database.PekmenDatabase
import net.pekmen.one.core.datastore.UserPreferencesDataStore
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.PhaseAlertPreference

internal class PersonalAccountStorage(context: Context, val accountId: AccountId, scope: CoroutineScope) {
    val database = PekmenDatabase.forAccount(context, accountId)
    val preferences = UserPreferencesDataStore.forAccount(context, accountId, scope)
    val phaseAlerts = preferences.phaseAlerts.stateIn(scope, SharingStarted.Eagerly, PhaseAlertPreference())
}
