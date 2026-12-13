package net.pekmen.one

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import net.pekmen.one.core.data.SaveSubjectRequest
import net.pekmen.one.core.data.planner.PlannerRepository
import net.pekmen.one.core.data.planner.SavePlannerTaskRequest
import net.pekmen.one.core.designsystem.theme.PekmenOneTheme
import net.pekmen.one.core.model.PlannerTask
import net.pekmen.one.navigation.PekmenAppShell
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PekmenNavigationSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en")
    fun `navigates across M1 screens in English`() {
        val app = ApplicationProvider.getApplicationContext<PekmenApplication>()
        val submitStarted = CompletableDeferred<SavePlannerTaskRequest>()
        val savedTask = CompletableDeferred<Result<PlannerTask>>()
        val planner = app.container.plannerRepository
        val recordingPlanner = object : PlannerRepository by planner {
            override suspend fun saveTask(request: SavePlannerTaskRequest): Result<PlannerTask> {
                submitStarted.complete(request)
                return planner.saveTask(request).also { savedTask.complete(it) }
            }
        }
        composeRule.setContent {
            PekmenOneTheme {
                PekmenAppShell(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    sessionRepository = app.container.sessionRepository,
                    profileRepository = app.container.profileRepository,
                    historyRepository = app.container.historyRepository,
                    learningRepository = app.container.learningRepository,
                    plannerRepository = recordingPlanner,
                    calendarInsertGateway = app.container.calendarInsertGateway,
                    userPreferencesRepository = app.container.userPreferencesRepository,
                    diagnosticsRepository = app.container.diagnosticsRepository,
                    backupPortabilityService = app.container.backupPortabilityService,
                    cloudAccountRepository = app.container.cloudAccountRepository,
                    circlesRepository = app.container.circlesRepository,
                    cloudRlsGateProvider = app.container.cloudRlsGateProvider
                )
            }
        }

        assertFocusStartIsVisible(profile = "Study", start = "Start focus")
        composeRule.onNodeWithText("Learning").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Organize what you study").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Organize what you study").assertIsDisplayed()
        composeRule.onNodeWithText("Planner").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Add task").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Add task").assertIsDisplayed()
        composeRule.onNodeWithText("Summary").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Last 7 days").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Last 7 days").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Open Private Circles"))
        composeRule.onNodeWithText("Open Private Circles").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Private Circles").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Offline mode active (cloud sync gated)").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Dark (Midnight Violet)").assertIsDisplayed()

        val subject = runBlocking {
            app.container.learningRepository.saveSubject(
                SaveSubjectRequest(title = "Geometry", colorHex = 0xFF8B7CF6, weeklyGoalMinutes = 90)
            ).getOrThrow()
        }
        composeRule.onNodeWithText("Learning").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Plan study").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Plan study").performScrollTo().performClick()
        composeRule.onNodeWithText("Task title").performTextInput("Review triangles")
        composeRule.onNodeWithText("Review triangles").assertExists()
        composeRule.onNodeWithText("Save").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        check(submitStarted.isCompleted) { "The Planner editor did not submit the task" }
        val submitted = runBlocking { submitStarted.await() }
        assertEquals(subject.id, submitted.subjectId)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.waitForIdle()
            savedTask.isCompleted
        }
        val result = runBlocking { savedTask.await().getOrThrow() }
        val planned = runBlocking {
            checkNotNull(planner.getTaskById(result.id))
        }
        assertEquals("Review triangles", planned.title)
        assertEquals(subject.id, planned.subjectId)
    }

    @Test
    @Config(qualifiers = "tr")
    fun `navigates across M1 screens in Turkish`() {
        val app = ApplicationProvider.getApplicationContext<PekmenApplication>()
        composeRule.setContent {
            PekmenOneTheme {
                PekmenAppShell(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    sessionRepository = app.container.sessionRepository,
                    profileRepository = app.container.profileRepository,
                    historyRepository = app.container.historyRepository,
                    learningRepository = app.container.learningRepository,
                    plannerRepository = app.container.plannerRepository,
                    calendarInsertGateway = app.container.calendarInsertGateway,
                    userPreferencesRepository = app.container.userPreferencesRepository,
                    diagnosticsRepository = app.container.diagnosticsRepository,
                    backupPortabilityService = app.container.backupPortabilityService,
                    cloudAccountRepository = app.container.cloudAccountRepository,
                    circlesRepository = app.container.circlesRepository,
                    cloudRlsGateProvider = app.container.cloudRlsGateProvider
                )
            }
        }

        assertFocusStartIsVisible(profile = "Çalışma", start = "Odağı başlat")
        composeRule.onNodeWithText("Öğrenme").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Çalıştığınız konuları düzenleyin").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Çalıştığınız konuları düzenleyin").assertIsDisplayed()
        composeRule.onNodeWithText("Planlayıcı").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Görev ekle").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Görev ekle").assertIsDisplayed()
        composeRule.onNodeWithText("Özet").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Son 7 gün").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Son 7 gün").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Özel Çemberleri Aç"))
        composeRule.onNodeWithText("Özel Çemberleri Aç").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Özel Çemberler").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Çevrimdışı mod etkin (bulut eşitleme kapalı)").assertIsDisplayed()
        composeRule.onNodeWithText("Ayarlar").performClick()
        composeRule.onNodeWithText("Koyu (Midnight Violet)").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w840dp-h480dp")
    fun `expanded width rail navigates across all tabs and circles`() {
        val app = ApplicationProvider.getApplicationContext<PekmenApplication>()
        composeRule.setContent {
            PekmenOneTheme {
                PekmenAppShell(
                    widthSizeClass = WindowWidthSizeClass.Expanded,
                    sessionRepository = app.container.sessionRepository,
                    profileRepository = app.container.profileRepository,
                    historyRepository = app.container.historyRepository,
                    learningRepository = app.container.learningRepository,
                    plannerRepository = app.container.plannerRepository,
                    calendarInsertGateway = app.container.calendarInsertGateway,
                    userPreferencesRepository = app.container.userPreferencesRepository,
                    diagnosticsRepository = app.container.diagnosticsRepository,
                    backupPortabilityService = app.container.backupPortabilityService,
                    cloudAccountRepository = app.container.cloudAccountRepository,
                    circlesRepository = app.container.circlesRepository,
                    cloudRlsGateProvider = app.container.cloudRlsGateProvider
                )
            }
        }

        assertFocusStartIsVisible(profile = "Study", start = "Start focus")
        composeRule.onNodeWithText("Learning").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Organize what you study").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Planner").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Add task").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Summary").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Last 7 days").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Open Private Circles"))
        composeRule.onNodeWithText("Open Private Circles").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Private Circles").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Dark (Midnight Violet)").assertIsDisplayed()
    }

    private fun assertFocusStartIsVisible(profile: String, start: String) {
        // The initial layout has no seeded profile and can shift when repository state arrives.
        val selectedProfile = hasText(profile) and isSelected()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(selectedProfile).fetchSemanticsNodes().size == 1
        }
        composeRule.onNodeWithText(start).performScrollTo().assertIsDisplayed()
    }
}
