package net.pekmen.one.account

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import net.pekmen.one.core.cloud.auth.AuthSessionRecord
import net.pekmen.one.core.cloud.auth.SupabaseAuthConfig
import net.pekmen.one.core.cloud.sync.OutboxSyncEngine
import net.pekmen.one.core.cloud.sync.SupabaseAccountRecovery
import net.pekmen.one.core.cloud.sync.SupabaseSyncRemoteGateway
import net.pekmen.one.core.cloud.sync.SyncEntityTable
import net.pekmen.one.core.cloud.sync.SyncPullRequest
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.TimeProvider

internal class PersonalCloudSync(
    config: SupabaseAuthConfig,
    private val storage: PersonalAccountStorage,
    timeProvider: TimeProvider
) {
    private val remote = SupabaseSyncRemoteGateway(config)
    private val recovery = SupabaseAccountRecovery(config)
    private val engine = OutboxSyncEngine(
        database = storage.database, remoteGateway = remote, rlsGateProvider = null,
        timeProvider = timeProvider, pullPageSize = 20,
        checkCompatibility = { remote.checkCompatibility(it.accessToken) }
    )
    val pending = storage.database.syncOutboxDao().observePendingCount(storage.accountId.value)
    val setupPending = storage.preferences.recoveryPending
    val hasPendingChanges = combine(pending, setupPending) { count, setup -> count > 0 || setup }
        .distinctUntilChanged()
    val lastSuccessful = storage.preferences.lastCloudSync

    suspend fun recover(session: AuthSessionRecord, pullOnly: Boolean = false): PersonalSetup? {
        remote.checkCompatibility(session.accessToken).getOrThrow()
        val snapshot = recovery.read(session.accessToken, storage.accountId).getOrThrow()
        if (snapshot == null) {
            // A missing manifest cannot authorize a fresh setup when history already exists.
            val hasHistory = SyncEntityTable.entries.any { table ->
                remote.pullDeltas(session.accessToken, SyncPullRequest(table.tableName, 0, "", 1))
                    .getOrThrow().records.isNotEmpty()
            }
            check(!hasHistory) { "Cloud history has no recovery manifest" }
            return null
        }
        if (pullOnly) engine.restoreFromCloud(session).getOrThrow() else engine.sync(session).getOrThrow()
        storage.preferences.savePersonalSetup(snapshot.setup, true, snapshot.revision, snapshot.preferences)
        return snapshot.setup
    }

    suspend fun syncRows(session: AuthSessionRecord): Result<Int> = engine.sync(session)

    suspend fun syncSetup(accessToken: String): PersonalSetup {
        val preferences = storage.preferences
        preferences.learningSkills.migrateLegacyTargets()
        val generation = preferences.recoveryGeneration.first()
        val local = preferences.personalSetup.first()
        val portable = preferences.portablePreferences.first()
        val snapshot = recovery.read(accessToken, storage.accountId).getOrThrow()
        val revision = preferences.recoveryRevision.first()
        if (!preferences.recoveryPending.first()) {
            checkNotNull(snapshot) { "Cloud recovery snapshot is missing" }
            if (snapshot.revision == revision) return local
            val updated = snapshot.setup.copy(firstLesson = local.firstLesson, step = local.step)
            val applied = preferences.savePersonalSetup(
                updated, updated.profileId != local.profileId, snapshot.revision,
                snapshot.preferences, expectedGeneration = generation
            )
            check(applied) { "Local settings changed during recovery" }
            return updated
        }
        val equivalent = snapshot != null && portableSetup(local) == portableSetup(snapshot.setup) &&
            snapshot.preferences == portable
        val confirmed = if (equivalent) snapshot else {
            check((snapshot?.revision ?: 0L) == revision) { "Cloud setup revision has changed" }
            recovery.write(accessToken, storage.accountId, revision, local, portable).getOrThrow()
        }
        checkNotNull(confirmed) { "Cloud setup write needs reconciliation" }
        preferences.confirmRecoveryWrite(confirmed.revision, generation)
        return local
    }

    private fun portableSetup(setup: PersonalSetup): PersonalSetup = setup.copy(firstLesson = "", step = 0)
}
