package net.pekmen.one

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class AccountGateLaunchTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun configuredPreviewDisplaysSignInWithoutBypassingAccountGate() {
        assumeTrue(System.getenv("PEKMEN_PREVIEW_REQUIRED") == "true")
        assertTrue(BuildConfig.SUPABASE_URL.isNotBlank())
        assertTrue(BuildConfig.SUPABASE_ANON_KEY.startsWith("sb_publishable_"))
        assertTrue(BuildConfig.AUTH_REDIRECT_HOST.isNotBlank())
        val signIn = compose.activity.getString(R.string.auth_sign_in)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(signIn).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(signIn).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.auth_configuration)).assertDoesNotExist()
        compose.onNodeWithText("Start focus").assertDoesNotExist()
    }

    @Test
    fun coldStartWithoutCredentialsKeepsPersonalNavigationClosed() {
        assumeTrue(BuildConfig.SUPABASE_URL.isBlank())
        val configurationMessage = compose.activity.getString(R.string.auth_configuration)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(configurationMessage).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(configurationMessage).assertIsDisplayed()
        compose.onNodeWithText("Start focus").assertDoesNotExist()
    }
}
