package net.pekmen.one.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.PortableFocusPreferences
import net.pekmen.one.core.model.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UserPreferencesDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
