package net.pekmen.one.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalSetupTest {
    @Test
    fun goalsMustFitDailyAndWeeklyRangesAndAgree() {
        assertTrue(PersonalSetup().hasValidGoals())
        assertTrue(PersonalSetup(dailyGoalMinutes = 420, weeklyGoalMinutes = 2520).hasValidGoals())
        assertTrue(PersonalSetup(dailyGoalMinutes = 1, weeklyGoalMinutes = 1).hasValidGoals())
        assertTrue(PersonalSetup(dailyGoalMinutes = 1440, weeklyGoalMinutes = 10080).hasValidGoals())
        assertFalse(PersonalSetup(dailyGoalMinutes = 0).hasValidGoals())
        assertFalse(PersonalSetup(dailyGoalMinutes = 1441, weeklyGoalMinutes = 2000).hasValidGoals())
        assertFalse(PersonalSetup(dailyGoalMinutes = 60, weeklyGoalMinutes = 59).hasValidGoals())
        assertFalse(PersonalSetup(weeklyGoalMinutes = 10081).hasValidGoals())
    }
}
