package net.pekmen.one.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.BuiltInProfiles
import net.pekmen.one.core.model.EffectiveDayCalculator
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.PhaseAlertPreference
import net.pekmen.one.core.model.PortableFocusPreferences
import net.pekmen.one.core.model.SkillTargets
import net.pekmen.one.core.model.ThemePreference
import net.pekmen.one.core.model.UserPreferences
import java.io.IOException

private val Context.pekmenPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pekmen_user_preferences"
)

class UserPreferencesDataStore(
    private val dataStore: DataStore<Preferences>,
    private val account: AccountId? = null
) {
    constructor(context: Context) : this(context.applicationContext.pekmenPreferencesDataStore)

    val personalSetup: Flow<PersonalSetup> = dataStore.data.map { prefs ->
        PersonalSetup(
            name = prefs[SETUP_NAME].orEmpty(),
            username = prefs[SETUP_USERNAME].orEmpty(),
            purpose = prefs[SETUP_PURPOSE].orEmpty(),
            categories = prefs[SETUP_CATEGORIES].orEmpty(),
            dailyGoalMinutes = prefs[SETUP_DAILY] ?: 30,
            weeklyGoalMinutes = prefs[SETUP_WEEKLY] ?: 150,
            profileId = prefs[SETUP_PROFILE] ?: BuiltInProfiles.STUDY_ID,
            firstLesson = prefs[SETUP_LESSON].orEmpty(),
            firstLessonId = prefs[SETUP_LESSON_ID],
            step = (prefs[SETUP_STEP] ?: 0).coerceIn(0, 2),
            completed = prefs[SETUP_COMPLETED] ?: false
        )
    }

    val recoveryRevision: Flow<Long> = dataStore.data.map { it[RECOVERY_REVISION] ?: 0L }
    val recoveryPending: Flow<Boolean> = dataStore.data.map { it[RECOVERY_PENDING] ?: true }
    val recoveryGeneration: Flow<Long> = dataStore.data.map { it[RECOVERY_GENERATION] ?: 0L }
    val lastCloudSync: Flow<Long?> = dataStore.data.map { it[LAST_CLOUD_SYNC] }
    val portablePreferences: Flow<PortableFocusPreferences> = preferencesSnapshot()
    val widgetSuggestions = WidgetSuggestionPreferences(dataStore, account)
    val learningSkills = LearningSkillPreferences(dataStore, account, SKILL_TOPIC_IDS, ::markRecoveryChanged)

    suspend fun setWeekdayGoal(day: Int, minutes: Int?) {
        check(account != null)
        require(day in 1..7 && (minutes == null || minutes in 0..1440))
        dataStore.edit { prefs ->
            val existing = decodeWeekdayGoals(prefs[WEEKDAY_GOALS])
            val next = if (minutes == null) existing - day else existing + (day to minutes)
            if (next != existing) {
                prefs[WEEKDAY_GOALS] = encodeWeekdayGoals(next)
                markRecoveryChanged(prefs)
            }
        }
    }

    suspend fun markSkillTopic(id: String, enabled: Boolean) {
        check(account != null)
        dataStore.edit { prefs ->
            val existing = prefs[SKILL_TOPIC_IDS].orEmpty()
            val next = if (enabled) existing + id else existing - id
            require(next.size <= 100) { "Too many tracked skill topics" }
            if (next != existing) {
                prefs[SKILL_TOPIC_IDS] = next
                markRecoveryChanged(prefs)
            }
        }
    }

    /** Confirm that the preference store is writable without exposing changes before Room commits. */
    suspend fun prepareBackupPreferencesRestore(restoreId: String) {
        dataStore.edit { it[PREPARED_BACKUP_RESTORE_ID] = restoreId }
    }

    /** Apply the backed-up fields in one snapshot. Null study fields are absent in older archives. */
    suspend fun restoreBackupPreferences(
        backup: UserPreferences,
        weekdayGoals: Map<Int, Int>?,
        skillTopicIds: Set<String>?,
        restoreId: String? = null,
        skillTargets: Map<String, SkillTargets>? = null,
        customBreakEnabled: Boolean? = null
    ) {
        require(weekdayGoals.orEmpty().all { (day, minutes) -> day in 1..7 && minutes in 0..1440 })
        require(skillTopicIds.orEmpty().size <= 100)
        val rolloverHour = backup.dayRolloverHour.coerceIn(
            EffectiveDayCalculator.MIN_ROLLOVER_HOUR, EffectiveDayCalculator.MAX_ROLLOVER_HOUR
        )
        val customMinutes = backup.defaultCustomMinutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        dataStore.edit { prefs ->
            if (restoreId != null && prefs[LAST_BACKUP_RESTORE_ID] == restoreId) return@edit
            val previousPortable = readPortablePreferences(prefs)
            prefs[KEY_THEME] = backup.themePreference.name
            prefs[KEY_DAY_ROLLOVER_HOUR] = rolloverHour
            prefs[KEY_AUTO_START_BREAKS] = backup.autoStartBreaks
            prefs[KEY_AUTO_START_NEXT_FOCUS] = backup.autoStartNextFocus
            prefs[KEY_DEFAULT_CUSTOM_MINUTES] = customMinutes
            prefs[KEY_ZEN_INTEGRATION_ENABLED] = backup.zenIntegrationEnabled
            prefs[KEY_ROUTINE_KEYWORD_ENABLED] = backup.routineKeywordEnabled
            val profileId = backup.selectedProfileId
            if (profileId == null) {
                prefs.remove(KEY_SELECTED_PROFILE_ID)
            } else {
                prefs[KEY_SELECTED_PROFILE_ID] = profileId
            }
            weekdayGoals?.let { prefs[WEEKDAY_GOALS] = encodeWeekdayGoals(it) }
            skillTopicIds?.let { prefs[SKILL_TOPIC_IDS] = it }
            skillTargets?.let { learningSkills.replace(prefs, it) }
            customBreakEnabled?.let { prefs[KEY_CUSTOM_BREAK] = it }
            if (readPortablePreferences(prefs) != previousPortable) markRecoveryChanged(prefs)
            restoreId?.let {
                prefs[LAST_BACKUP_RESTORE_ID] = it
                if (prefs[PREPARED_BACKUP_RESTORE_ID] == it) prefs.remove(PREPARED_BACKUP_RESTORE_ID)
            }
        }
    }

    val phaseAlerts: Flow<PhaseAlertPreference> = dataStore.data.map {
        PhaseAlertPreference(it[PHASE_SOUND] ?: true, it[PHASE_VIBRATION] ?: true)
    }

    suspend fun setPhaseSound(enabled: Boolean) {
        dataStore.edit { it[PHASE_SOUND] = enabled }
    }

    suspend fun setPhaseVibration(enabled: Boolean) {
        dataStore.edit { it[PHASE_VIBRATION] = enabled }
    }

    suspend fun savePersonalSetup(
        setup: PersonalSetup,
        applySelectedProfile: Boolean = false,
        confirmedRevision: Long? = null,
        restoredPreferences: PortableFocusPreferences? = null,
        expectedGeneration: Long? = null
    ): Boolean {
        check(account != null) { "Setup requires an account-scoped store" }
        var applied = false
        dataStore.edit { prefs ->
            if (expectedGeneration != null && expectedGeneration != (prefs[RECOVERY_GENERATION] ?: 0L)) return@edit
            prefs[SETUP_NAME] = setup.name
            prefs[SETUP_USERNAME] = setup.username
            prefs[SETUP_PURPOSE] = setup.purpose
            prefs[SETUP_CATEGORIES] = setup.categories
            prefs[SETUP_DAILY] = setup.dailyGoalMinutes
            prefs[SETUP_WEEKLY] = setup.weeklyGoalMinutes
            prefs[SETUP_PROFILE] = setup.profileId
            prefs[SETUP_LESSON] = setup.firstLesson
            val firstLessonId = setup.firstLessonId
            if (firstLessonId == null) prefs.remove(SETUP_LESSON_ID)
            else prefs[SETUP_LESSON_ID] = firstLessonId
            prefs[SETUP_STEP] = setup.step
            prefs[SETUP_COMPLETED] = setup.completed
            if (confirmedRevision != null) prefs[RECOVERY_REVISION] = confirmedRevision
            prefs[RECOVERY_PENDING] = setup.completed && confirmedRevision == null
            if (setup.completed && confirmedRevision == null) markRecoveryChanged(prefs)
            restoredPreferences?.let { restored ->
                prefs[KEY_THEME] = restored.theme.name
                prefs[KEY_DAY_ROLLOVER_HOUR] = restored.rolloverHour
                prefs[KEY_AUTO_START_BREAKS] = restored.autoStartBreaks
                prefs[KEY_AUTO_START_NEXT_FOCUS] = restored.autoStartNextFocus
                prefs[KEY_DEFAULT_CUSTOM_MINUTES] = restored.customMinutes
                prefs[KEY_CUSTOM_BREAK] = restored.customBreakEnabled
                prefs[WEEKDAY_GOALS] = encodeWeekdayGoals(restored.weekdayGoals)
                prefs[SKILL_TOPIC_IDS] = restored.skillTopicIds
                restored.skillTargets?.let { learningSkills.replace(prefs, it) }
            }
            if (applySelectedProfile) prefs[KEY_SELECTED_PROFILE_ID] = setup.profileId
            applied = true
        }
        return applied
    }

    suspend fun confirmRecoveryWrite(revision: Long, generation: Long) {
        check(account != null)
        dataStore.edit { prefs ->
            prefs[RECOVERY_REVISION] = revision
            prefs[RECOVERY_PENDING] = generation != (prefs[RECOVERY_GENERATION] ?: 0L)
        }
    }

    suspend fun recordSuccessfulCloudSync(wallTime: Long) {
        check(account != null)
        dataStore.edit { it[LAST_CLOUD_SYNC] = wallTime }
    }

    private fun preferencesSnapshot(): Flow<PortableFocusPreferences> = dataStore.data.map(::readPortablePreferences)

    private fun readPortablePreferences(prefs: Preferences): PortableFocusPreferences =
        PortableFocusPreferences(
            theme = ThemePreference.entries.firstOrNull { it.name == prefs[KEY_THEME] } ?: ThemePreference.SYSTEM,
            rolloverHour = (prefs[KEY_DAY_ROLLOVER_HOUR] ?: EffectiveDayCalculator.DEFAULT_ROLLOVER_HOUR)
                .coerceIn(EffectiveDayCalculator.MIN_ROLLOVER_HOUR, EffectiveDayCalculator.MAX_ROLLOVER_HOUR),
            autoStartBreaks = prefs[KEY_AUTO_START_BREAKS] ?: false,
            autoStartNextFocus = prefs[KEY_AUTO_START_NEXT_FOCUS] ?: false,
            customMinutes = (prefs[KEY_DEFAULT_CUSTOM_MINUTES] ?: DEFAULT_CUSTOM_MINUTES)
                .coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES),
            customBreakEnabled = prefs[KEY_CUSTOM_BREAK] ?: false,
            weekdayGoals = decodeWeekdayGoals(prefs[WEEKDAY_GOALS]),
            skillTopicIds = prefs[SKILL_TOPIC_IDS].orEmpty(),
            skillTargets = learningSkills.read(prefs)
        )

    private fun markRecoveryChanged(prefs: MutablePreferences) {
        if (account != null && prefs[SETUP_COMPLETED] == true) {
            prefs[RECOVERY_PENDING] = true
            prefs[RECOVERY_GENERATION] = (prefs[RECOVERY_GENERATION] ?: 0L) + 1
        }
    }

    private suspend fun <T> setPortablePreference(key: Preferences.Key<T>, value: T) {
        dataStore.edit { prefs ->
            if (prefs[key] != value) {
                prefs[key] = value
                markRecoveryChanged(prefs)
            }
        }
    }

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                themePreference = prefs[KEY_THEME]
                    ?.let { raw -> ThemePreference.entries.firstOrNull { it.name == raw } }
                    ?: ThemePreference.SYSTEM,
                dayRolloverHour = (prefs[KEY_DAY_ROLLOVER_HOUR] ?: EffectiveDayCalculator.DEFAULT_ROLLOVER_HOUR)
                    .coerceIn(
                        EffectiveDayCalculator.MIN_ROLLOVER_HOUR,
                        EffectiveDayCalculator.MAX_ROLLOVER_HOUR
                    ),
                selectedProfileId = prefs[KEY_SELECTED_PROFILE_ID],
                autoStartBreaks = prefs[KEY_AUTO_START_BREAKS] ?: false,
                autoStartNextFocus = prefs[KEY_AUTO_START_NEXT_FOCUS] ?: false,
                defaultCustomMinutes = (prefs[KEY_DEFAULT_CUSTOM_MINUTES] ?: DEFAULT_CUSTOM_MINUTES)
                    .coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES),
                activeOwnerUserId = account?.value ?: prefs[KEY_ACTIVE_OWNER_USER_ID],
                zenIntegrationEnabled = prefs[KEY_ZEN_INTEGRATION_ENABLED] ?: false,
                routineKeywordEnabled = prefs[KEY_ROUTINE_KEYWORD_ENABLED] ?: false,
                customBreakEnabled = prefs[KEY_CUSTOM_BREAK] ?: false,
                dailyGoalMinutes = prefs[SETUP_DAILY].takeIf { prefs[SETUP_COMPLETED] == true } ?: 0,
                weeklyGoalMinutes = prefs[SETUP_WEEKLY].takeIf { prefs[SETUP_COMPLETED] == true } ?: 0,
                preferredProfileIds = prefs[SETUP_CATEGORIES].takeIf { prefs[SETUP_COMPLETED] == true }.orEmpty(),
                weekdayGoals = decodeWeekdayGoals(prefs[WEEKDAY_GOALS]),
                skillTopicIds = prefs[SKILL_TOPIC_IDS].orEmpty(),
                skillTargets = learningSkills.read(prefs)
            )
        }

    suspend fun setThemePreference(preference: ThemePreference) {
        setPortablePreference(KEY_THEME, preference.name)
    }

    suspend fun setDayRolloverHour(hour: Int) {
        val clamped = hour.coerceIn(
            EffectiveDayCalculator.MIN_ROLLOVER_HOUR,
            EffectiveDayCalculator.MAX_ROLLOVER_HOUR
        )
        setPortablePreference(KEY_DAY_ROLLOVER_HOUR, clamped)
    }

    suspend fun setSelectedProfileId(profileId: String?) {
        dataStore.edit { prefs ->
            if (profileId == null) {
                prefs.remove(KEY_SELECTED_PROFILE_ID)
            } else {
                prefs[KEY_SELECTED_PROFILE_ID] = profileId
            }
        }
    }

    suspend fun setAutoStartBreaks(enabled: Boolean) {
        setPortablePreference(KEY_AUTO_START_BREAKS, enabled)
    }

    suspend fun setAutoStartNextFocus(enabled: Boolean) {
        setPortablePreference(KEY_AUTO_START_NEXT_FOCUS, enabled)
    }

    suspend fun setDefaultCustomMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        setPortablePreference(KEY_DEFAULT_CUSTOM_MINUTES, clamped)
    }

    suspend fun setCustomBreakEnabled(enabled: Boolean) {
        setPortablePreference(KEY_CUSTOM_BREAK, enabled)
    }

    suspend fun setActiveOwnerUserId(ownerUserId: String?) {
        check(account == null) { "The owner of an account-scoped store cannot change" }
        val normalized = ownerUserId?.trim()?.ifEmpty { null }
        dataStore.edit { prefs ->
            if (normalized == null) {
                prefs.remove(KEY_ACTIVE_OWNER_USER_ID)
            } else {
                prefs[KEY_ACTIVE_OWNER_USER_ID] = normalized
            }
        }
    }

    suspend fun setZenIntegrationEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ZEN_INTEGRATION_ENABLED] = enabled }
    }

    suspend fun setRoutineKeywordEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ROUTINE_KEYWORD_ENABLED] = enabled }
    }

    companion object {
        /** Open once per account in the application composition root. */
        fun forAccount(context: Context, account: AccountId, scope: CoroutineScope): UserPreferencesDataStore {
            val appContext = context.applicationContext
            val store = PreferenceDataStoreFactory.create(scope = scope) {
                appContext.preferencesDataStoreFile("pekmen_user_preferences_${account.value}")
            }
            return UserPreferencesDataStore(store, account)
        }

        private const val DEFAULT_CUSTOM_MINUTES = 45
        private const val MIN_CUSTOM_MINUTES = 1
        private const val MAX_CUSTOM_MINUTES = 480

        private val KEY_THEME = stringPreferencesKey("theme_preference")
        private val LAST_BACKUP_RESTORE_ID = stringPreferencesKey("last_backup_restore_id")
        private val PREPARED_BACKUP_RESTORE_ID = stringPreferencesKey("prepared_backup_restore_id")
        private val KEY_DAY_ROLLOVER_HOUR = intPreferencesKey("day_rollover_hour")
        private val KEY_SELECTED_PROFILE_ID = stringPreferencesKey("selected_profile_id")
        private val KEY_AUTO_START_BREAKS = booleanPreferencesKey("auto_start_breaks")
        private val KEY_AUTO_START_NEXT_FOCUS = booleanPreferencesKey("auto_start_next_focus")
        private val KEY_DEFAULT_CUSTOM_MINUTES = intPreferencesKey("default_custom_minutes")
        private val KEY_CUSTOM_BREAK = booleanPreferencesKey("custom_break")
        private val KEY_ACTIVE_OWNER_USER_ID = stringPreferencesKey("active_owner_user_id")
        private val KEY_ZEN_INTEGRATION_ENABLED = booleanPreferencesKey("zen_integration_enabled")
        private val KEY_ROUTINE_KEYWORD_ENABLED = booleanPreferencesKey("routine_keyword_enabled")
        private val SETUP_NAME = stringPreferencesKey("setup_name")
        private val SETUP_USERNAME = stringPreferencesKey("setup_username")
        private val SETUP_PURPOSE = stringPreferencesKey("setup_purpose")
        private val SETUP_CATEGORIES = stringSetPreferencesKey("setup_categories")
        private val SETUP_DAILY = intPreferencesKey("setup_daily_minutes")
        private val SETUP_WEEKLY = intPreferencesKey("setup_weekly_minutes")
        private val SETUP_PROFILE = stringPreferencesKey("setup_profile")
        private val SETUP_LESSON = stringPreferencesKey("setup_lesson")
        private val SETUP_LESSON_ID = stringPreferencesKey("setup_lesson_id")
        private val SETUP_STEP = intPreferencesKey("setup_step")
        private val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        private val RECOVERY_REVISION = longPreferencesKey("setup_recovery_revision")
        private val RECOVERY_PENDING = booleanPreferencesKey("setup_recovery_pending")
        private val RECOVERY_GENERATION = longPreferencesKey("setup_recovery_generation")
        private val LAST_CLOUD_SYNC = longPreferencesKey("last_confirmed_cloud_sync")
        private val WEEKDAY_GOALS = stringSetPreferencesKey("weekday_focus_goals")
        private val SKILL_TOPIC_IDS = stringSetPreferencesKey("skill_topic_ids")
        private val PHASE_SOUND = booleanPreferencesKey("phase_alert_sound")
        private val PHASE_VIBRATION = booleanPreferencesKey("phase_alert_vibration")
    }
}

private fun decodeWeekdayGoals(entries: Set<String>?): Map<Int, Int> =
    entries.orEmpty().mapNotNull { entry ->
        val day = entry.substringBefore(':').toIntOrNull()?.takeIf { it in 1..7 }
        val goal = entry.substringAfter(':', "").toIntOrNull()?.takeIf { it in 0..1440 }
        if (day != null && goal != null) day to goal else null
    }.toMap()

private fun encodeWeekdayGoals(goals: Map<Int, Int>): Set<String> =
    goals.map { (day, value) -> "$day:$value" }.toSet()
