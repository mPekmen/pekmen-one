package net.pekmen.one.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.SkillTargets

class LearningSkillPreferences internal constructor(
    private val store: DataStore<Preferences>,
    private val account: AccountId?,
    private val trackedIdsKey: Preferences.Key<Set<String>>,
    private val markChanged: (MutablePreferences) -> Unit
) {
    suspend fun setTargets(topicId: String, targets: SkillTargets) {
        check(account != null)
        store.edit { prefs ->
            migrate(prefs)
            require(topicId in prefs[trackedIdsKey].orEmpty()) { "Skill topic is not tracked" }
            if (read(prefs)[topicId] != targets.takeUnless { it == SkillTargets() }) {
                put(prefs, topicId, targets.takeUnless { it == SkillTargets() })
                markChanged(prefs)
            }
        }
    }

    suspend fun migrateLegacyTargets() {
        if (account != null) store.edit(::migrate)
    }

    internal fun migrate(prefs: MutablePreferences) {
        if (account == null || prefs[MIGRATED] == true) return
        var migratedTrackedTarget = false
        for ((key, value) in prefs.asMap().toMap()) {
            if (!key.name.startsWith(LEGACY_PREFIX)) continue
            val topicId = key.name.removePrefix(LEGACY_PREFIX)
            val legacy = (value as? String)?.let(::decodeTargets)
            if (topicId.isNotBlank() && legacy != null && prefs[targetsKey(topicId)] == null) {
                put(prefs, topicId, legacy)
                if (topicId in prefs[trackedIdsKey].orEmpty()) migratedTrackedTarget = true
            }
        }
        prefs[MIGRATED] = true
        if (migratedTrackedTarget) markChanged(prefs)
    }

    internal fun replace(prefs: MutablePreferences, targets: Map<String, SkillTargets>) {
        val ids = prefs[trackedIdsKey].orEmpty()
        require(targets.keys.all { it in ids } && targets.values.none { it == SkillTargets() })
        for (id in ids) put(prefs, id, targets[id])
    }

    internal fun read(prefs: Preferences): Map<String, SkillTargets> {
        if (account == null) return emptyMap()
        return prefs[trackedIdsKey].orEmpty().mapNotNull { topicId ->
            val legacyKey = stringPreferencesKey(LEGACY_PREFIX + topicId)
            val raw = prefs[targetsKey(topicId)] ?: prefs.asMap()[legacyKey] as? String
            raw?.let(::decodeTargets)?.let { topicId to it }
        }.toMap()
    }

    private fun targetsKey(topicId: String) = stringPreferencesKey("portable_skill_targets_$topicId")

    private fun put(prefs: MutablePreferences, topicId: String, targets: SkillTargets?) {
        val legacyKey = stringPreferencesKey(LEGACY_PREFIX + topicId)
        if ((prefs.asMap()[legacyKey] as? String)?.let(::decodeTargets) != null) prefs.remove(legacyKey)
        val key = targetsKey(topicId)
        if (targets == null) prefs.remove(key)
        else prefs[key] = targets.toValues().joinToString(":") { it?.toString().orEmpty() }
    }

    private fun decodeTargets(value: String): SkillTargets? {
        val fields = value.split(':')
        if (fields.size != 3) return null
        return runCatching {
            SkillTargets.fromValues(fields.map { it.takeIf(String::isNotEmpty)?.toInt() })
        }.getOrNull()
    }

    private companion object {
        const val LEGACY_PREFIX = "local_skill_targets_"
        val MIGRATED = booleanPreferencesKey("skill_targets_v1_migration_complete")
    }
}
