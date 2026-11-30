package net.pekmen.one.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.PortableFocusPreferences
import net.pekmen.one.core.model.SkillTargets
import net.pekmen.one.core.model.ThemePreference
import net.pekmen.one.core.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek

class UserPreferencesDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `migration preserves undecodable legacy fields and schedules tracked targets once`() = runTest {
        val file = File(tempFolder.newFolder(), "legacy.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val repo = UserPreferencesDataStore(store, AccountId.parse("10000000-0000-4000-8000-000000000001"))
        repo.savePersonalSetup(PersonalSetup(completed = true))
        repo.markSkillTopic("topic", true)
        val malformed = stringPreferencesKey("local_skill_targets_unknown")
        val legacy = stringPreferencesKey("local_skill_targets_topic")
        store.edit { it[legacy] = "15::3"; it[malformed] = "unknown-format" }
        val generation = repo.recoveryGeneration.first()
        assertEquals(SkillTargets(15, null, 3), repo.preferences.first().skillTargets["topic"])
        repeat(2) { repo.learningSkills.migrateLegacyTargets() }
        assertEquals(generation + 1, repo.recoveryGeneration.first())
        assertEquals("unknown-format", store.data.first()[malformed])
        assertFalse(store.data.first().contains(legacy))
        repo.restoreBackupPreferences(repo.preferences.first(), null, null)
        assertEquals(SkillTargets(15, null, 3), repo.preferences.first().skillTargets["topic"])
    }

    @Test
    fun `weekday override preserves fallback and weekly goal`() = runTest {
        val file = File(tempFolder.newFolder(), "weekday.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val repo = UserPreferencesDataStore(
            store, AccountId.parse("10000000-0000-4000-8000-000000000001")
        )
        repo.savePersonalSetup(PersonalSetup(completed = true, dailyGoalMinutes = 420, weeklyGoalMinutes = 2520))
        repo.setWeekdayGoal(DayOfWeek.MONDAY.value, 0)
        val prefs = repo.preferences.first()
        assertEquals(0, prefs.dailyGoalFor(DayOfWeek.MONDAY))
        assertEquals(420, prefs.dailyGoalFor(DayOfWeek.TUESDAY))
        assertEquals(2520, prefs.weeklyGoalMinutes)
        assertEquals(mapOf(1 to 0), repo.portablePreferences.first().weekdayGoals)
        repo.setWeekdayGoal(DayOfWeek.MONDAY.value, null)
        assertEquals(420, repo.preferences.first().dailyGoalFor(DayOfWeek.MONDAY))
    }

    @Test
    fun `skill targets stay scoped to the account and enqueue recovery writes`() = runTest {
        val accountA = AccountId.parse("10000000-0000-4000-8000-000000000001")
        val accountB = AccountId.parse("10000000-0000-4000-8000-000000000002")
        val fileA = File(tempFolder.newFolder(), "skill-a.preferences_pb")
        val fileB = File(tempFolder.newFolder(), "skill-b.preferences_pb")
        val a = UserPreferencesDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { fileA }, accountA)
        val b = UserPreferencesDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { fileB }, accountB)
        val topic = "synthetic-topic"
        val targets = SkillTargets(dailyMinutes = 15, weeklyMinutes = 60, selfRating = 3)
        a.savePersonalSetup(PersonalSetup(completed = true))
        assertTrue(runCatching { a.learningSkills.setTargets(topic, targets) }.isFailure)
        a.markSkillTopic(topic, true)
        b.markSkillTopic(topic, true)
        val generation = a.recoveryGeneration.first()
        a.learningSkills.setTargets(topic, targets)
        assertEquals(mapOf(topic to targets), a.preferences.first().skillTargets)
        assertTrue(b.preferences.first().skillTargets.isEmpty())
        assertEquals(generation + 1, a.recoveryGeneration.first())
        assertEquals(mapOf(topic to targets), a.portablePreferences.first().skillTargets)
        a.markSkillTopic(topic, false)
        assertTrue(a.preferences.first().skillTargets.isEmpty())
        a.markSkillTopic(topic, true)
        assertEquals(targets, a.preferences.first().skillTargets[topic])
        a.learningSkills.setTargets(topic, SkillTargets())
        assertTrue(a.preferences.first().skillTargets.isEmpty())
    }

    @Test
    fun `updates theme rollover hour and profile selection persistently`() = runTest {
        val testScope = TestScope(testScheduler)
        val file = File(tempFolder.newFolder(), "test.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = testScope.backgroundScope) { file }
        val repo = UserPreferencesDataStore(dataStore)

        val initial = repo.preferences.first()
        assertEquals(ThemePreference.SYSTEM, initial.themePreference)
        assertEquals(4, initial.dayRolloverHour)

        repo.setThemePreference(ThemePreference.DARK)
        repo.setDayRolloverHour(25) // clamped to 12
        repo.setAutoStartBreaks(true)
        repo.setDefaultCustomMinutes(60)

        val updated = repo.preferences.first()
        assertEquals(ThemePreference.DARK, updated.themePreference)
        assertEquals(12, updated.dayRolloverHour)
        assertEquals(true, updated.autoStartBreaks)
        assertEquals(60, updated.defaultCustomMinutes)
    }

    @Test
    fun `backup preferences commit once and preserve fields absent from the archive`() = runTest {
        val file = File(tempFolder.newFolder(), "backup.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val account = AccountId.parse("10000000-0000-4000-8000-000000000001")
        val repo = UserPreferencesDataStore(store, account)
        repo.savePersonalSetup(PersonalSetup(completed = true))
        repo.setWeekdayGoal(DayOfWeek.MONDAY.value, 25)
        repo.setCustomBreakEnabled(true)
        val generation = repo.recoveryGeneration.first()
        val backup = UserPreferences(
            themePreference = ThemePreference.DARK,
            dayRolloverHour = 6,
            autoStartBreaks = true,
            defaultCustomMinutes = 60
        )

        repo.restoreBackupPreferences(backup, weekdayGoals = null, skillTopicIds = null)
        val imported = repo.portablePreferences.first()
        assertEquals(ThemePreference.DARK, imported.theme)
        assertEquals(60, imported.customMinutes)
        assertEquals(6, imported.rolloverHour)
        assertTrue(imported.autoStartBreaks)
        assertTrue(imported.customBreakEnabled)
        assertEquals(mapOf(1 to 25), imported.weekdayGoals)
        assertEquals(generation + 1, repo.recoveryGeneration.first())

        repo.restoreBackupPreferences(backup, weekdayGoals = null, skillTopicIds = null)
        assertEquals(generation + 1, repo.recoveryGeneration.first())
    }

    @Test
    fun `replaying completed backup preferences preserves subsequent edits`() = runTest {
        val file = File(tempFolder.newFolder(), "backup-replay.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val repo = UserPreferencesDataStore(store)
        val backup = UserPreferences(themePreference = ThemePreference.DARK)
        repo.restoreBackupPreferences(backup, weekdayGoals = null, skillTopicIds = null, restoreId = "restore-a")
        repo.setThemePreference(ThemePreference.LIGHT)

        repo.restoreBackupPreferences(backup, weekdayGoals = null, skillTopicIds = null, restoreId = "restore-a")
        assertEquals(ThemePreference.LIGHT, repo.portablePreferences.first().theme)
        repo.restoreBackupPreferences(backup, weekdayGoals = null, skillTopicIds = null, restoreId = "restore-b")
        assertEquals(ThemePreference.DARK, repo.portablePreferences.first().theme)
    }

    @Test
    fun `confirmed recovery keeps account goals and retains edits made during upload`() = runTest {
        val file = File(tempFolder.newFolder(), "recovery.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val account = AccountId.parse("10000000-0000-4000-8000-000000000001")
        val repo = UserPreferencesDataStore(store, account)
        val setup = PersonalSetup(completed = true, dailyGoalMinutes = 420, weeklyGoalMinutes = 2520)
        repo.savePersonalSetup(setup)
        val sentGeneration = repo.recoveryGeneration.first()
        repo.setThemePreference(ThemePreference.DARK)
        repo.confirmRecoveryWrite(revision = 4, generation = sentGeneration)
        assertTrue(repo.recoveryPending.first())
        assertEquals(4L, repo.recoveryRevision.first())
        assertFalse(repo.savePersonalSetup(
            setup, confirmedRevision = 5, restoredPreferences = PortableFocusPreferences(),
            expectedGeneration = sentGeneration
        ))
        assertEquals(ThemePreference.DARK, repo.portablePreferences.first().theme)
        assertEquals(420, repo.preferences.first().dailyGoalMinutes)
        assertEquals(2520, repo.preferences.first().weeklyGoalMinutes)
    }
}
