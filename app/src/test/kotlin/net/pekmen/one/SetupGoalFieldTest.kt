package net.pekmen.one

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import net.pekmen.one.account.SetupGoalField
import net.pekmen.one.core.designsystem.theme.PekmenOneTheme
import net.pekmen.one.core.model.PersonalSetup
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class SetupGoalFieldTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun invalidDailyGoalExplainsTheRangeAndRejectsNonIntegerInput() {
        val minutes = mutableIntStateOf(30)
        compose.setContent {
            PekmenOneTheme {
                SetupGoalField(
                    minutes.intValue, { minutes.intValue = it }, R.string.setup_daily,
                    R.string.setup_daily_range.takeUnless {
                        PersonalSetup(dailyGoalMinutes = minutes.intValue).hasValidDailyGoal()
                    }
                )
            }
        }
        val field = compose.onNodeWithText("Daily goal in minutes")
        field.performTextReplacement("1441")
        compose.onNodeWithText("Enter 1–1,440 minutes per day.").assertExists()
        field.performTextReplacement("420")
        compose.onNodeWithText("Enter 1–1,440 minutes per day.").assertDoesNotExist()
        field.performTextReplacement("-20")
        compose.runOnIdle { org.junit.Assert.assertEquals(420, minutes.intValue) }
    }
}
