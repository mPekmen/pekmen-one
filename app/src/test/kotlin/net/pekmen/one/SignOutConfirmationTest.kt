package net.pekmen.one

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.flow.MutableStateFlow
import net.pekmen.one.account.SignOutConfirmation
import net.pekmen.one.core.designsystem.theme.PekmenOneTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class SignOutConfirmationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pendingChangesWarnWithoutPreventingExplicitSignOut() {
        val pending = MutableStateFlow(true)
        var confirmed = false
        composeRule.setContent {
            PekmenOneTheme {
                SignOutConfirmation(pending, onDismiss = {}, onConfirm = { confirmed = true })
            }
        }

        composeRule.onNodeWithText("You have changes waiting to sync.", substring = true).assertIsDisplayed()
        composeRule.onNode(hasClickAction() and hasText("Sign out", ignoreCase = true)).performClick()
        composeRule.runOnIdle { assertTrue(confirmed) }
    }

    @Test
    fun warningClearsWhenSyncCompletesWhileDialogIsOpen() {
        val pending = MutableStateFlow(true)
        composeRule.setContent {
            PekmenOneTheme {
                SignOutConfirmation(pending, onDismiss = {}, onConfirm = {})
            }
        }

        composeRule.onNodeWithText("You have changes waiting to sync.", substring = true).assertIsDisplayed()
        composeRule.runOnIdle { pending.value = false }
        composeRule.onNodeWithText("Your saved work stays on this device.", substring = true).assertIsDisplayed()
    }
}
