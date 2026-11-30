package net.pekmen.one.core.cloud.sync

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.pekmen.one.core.cloud.auth.AuthHttpResponse
import net.pekmen.one.core.cloud.auth.AuthHttpTransport
import net.pekmen.one.core.cloud.auth.SupabaseAuthConfig
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.PortableFocusPreferences
import net.pekmen.one.core.model.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseV22TransportTest {
    @Test
    fun schemaCapabilityRejectsOlderOrMalformedExternalResponses() = runTest {
        val ready = SupabaseSyncRemoteGateway(config) { method, url, _, _, body ->
            assertEquals("POST", method)
            assertEquals("/rest/v1/rpc/pekmen_sync_capabilities_v1", url.path)
            assertEquals(emptySet<String>(), body?.keys)
            AuthHttpResponse(
                200, """{"protocolVersion":1,"recoveryWriteVersion":2,"preferencesVersion":2,"skillTargetsVersion":1}"""
            )
        }
        assertTrue(ready.checkCompatibility("fixture-access").isSuccess)
        val older = SupabaseSyncRemoteGateway(config, transportWith(AuthHttpResponse(
            200, """{"protocolVersion":1,"recoveryWriteVersion":2,"preferencesVersion":1}"""
        )))
        assertTrue(older.checkCompatibility("fixture-access").isFailure)
    }

    private val config = requireNotNull(
        SupabaseAuthConfig.parse("https://project.example.test", "sb_publishable_test", "")
    )
    private val account = AccountId.parse("10000000-0000-4000-8000-000000000001")

    @Test
    fun recoveryOnlyTreatsAnEmptySuccessfulResponseAsMissing() = runTest {
        val missing = SupabaseAccountRecovery(config) { method, url, _, bearer, _ ->
            assertEquals("GET", method)
            assertEquals("/rest/v1/pekmen_account_recovery", url.path)
            assertEquals("fixture-access", bearer)
            AuthHttpResponse(200, "[]")
        }
        assertNull(missing.read("fixture-access", account).getOrThrow())

        for (response in listOf(AuthHttpResponse(503, "private-detail"), AuthHttpResponse(200, "{}"))) {
            val unavailable = SupabaseAccountRecovery(config, transportWith(response))
            val failure = unavailable.read("fixture-access", account).exceptionOrNull()
            assertTrue(failure != null)
            assertFalse(failure?.message.orEmpty().contains("private-detail"))
        }
    }

    @Test
    fun recoveryWriteUsesRevisionAndDoesNotSendDeviceOrOwnerFields() = runTest {
        val client = SupabaseAccountRecovery(config) { method, url, _, _, body ->
            assertEquals("POST", method)
            assertEquals("/rest/v1/rpc/pekmen_write_account_recovery_v2", url.path)
            val json = requireNotNull(body)
            assertEquals("2", json.getValue("expected_revision").jsonPrimitive.content)
            val payload = json.getValue("payload").jsonObject
            assertFalse(payload.keys.any { it in setOf("owner_user_id", "completed", "firstLesson", "step") })
            assertEquals("45", payload.getValue("daily_goal_minutes").jsonPrimitive.content)
            AuthHttpResponse(200, "[]")
        }
        val setup = PersonalSetup(
            name = "Synthetic user", username = "fixture_user", purpose = "Study",
            categories = setOf("STUDY"), dailyGoalMinutes = 45, weeklyGoalMinutes = 150, completed = true,
            firstLesson = "Local setup draft label"
        )
        assertNull(client.write("fixture-access", account, 2, setup, PortableFocusPreferences()).getOrThrow())
    }

    @Test
    fun portableSettingsUseOnlyTheExplicitCrossDeviceFields() = runTest {
        val client = SupabaseAccountRecovery(config) { _, url, _, _, body ->
            assertEquals("/rest/v1/rpc/pekmen_write_account_recovery_v2", url.path)
            val prefs = requireNotNull(body).getValue("payload").jsonObject.getValue("focus_preferences").jsonObject
            assertEquals("DARK", prefs.getValue("theme").jsonPrimitive.content)
            assertEquals(
                setOf(
                    "theme", "rolloverHour", "autoStartBreaks", "autoStartNextFocus",
                    "customMinutes", "customBreakEnabled", "weekdayGoals", "skillTopicIds", "skillTargets"
                ),
                prefs.keys
            )
            AuthHttpResponse(200, "[]")
        }
        val setup = PersonalSetup(
            name = "Synthetic user", username = "fixture_user", completed = true,
            purpose = "Study", categories = setOf("STUDY")
        )
        assertNull(client.write(
            "fixture-access", account, 1, setup, PortableFocusPreferences(theme = ThemePreference.DARK)
        ).getOrThrow())
    }

    @Test
    fun recoveryValidatesTheReturnedOwnerAndRevision() = runTest {
        val row = """
            [{"owner_user_id":"${account.value}","revision":2,
              "display_name":"Synthetic user","username":"fixture_user","purpose":"Study",
              "categories":["STUDY"],"daily_goal_minutes":45,"weekly_goal_minutes":150,
              "preferred_profile_id":"30000000-0000-4000-8000-000000000003"}]
        """.trimIndent()
        val own = SupabaseAccountRecovery(config, transportWith(AuthHttpResponse(200, row)))
        val snapshot = requireNotNull(own.read("fixture-access", account).getOrThrow())
        assertTrue(snapshot.setup.completed)
        assertEquals(2L, snapshot.revision)
        assertEquals(45, snapshot.setup.dailyGoalMinutes)
        val other = row.replace(account.value, "20000000-0000-4000-8000-000000000002")
        val foreign = SupabaseAccountRecovery(config, transportWith(AuthHttpResponse(200, other)))
        assertTrue(foreign.read("fixture-access", account).isFailure)
    }

    @Test
    fun syncTransportNeverUploadsActiveSessionsOrCalendarDetails() = runTest {
        var calls = 0
        var sent: JsonObject? = null
        val gateway = SupabaseSyncRemoteGateway(config) { method, url, _, bearer, body ->
            calls++
            sent = body
            assertEquals("POST", method)
            assertEquals("/rest/v1/rpc/pekmen_sync_push_v1", url.path)
            assertEquals("fixture-access", bearer)
            AuthHttpResponse(200, """{"results":[]}""")
        }
        val session = FocusSessionPayload(
            id = "30000000-0000-4000-8000-000000000003",
            profileId = "40000000-0000-4000-8000-000000000004",
            sessionMode = "STOPWATCH", status = "RUNNING", currentPhase = "FOCUS", completedFocusCycles = 0,
            startedAtWallMs = 100, effectiveDayDate = "2026-11-27", actualFocusSec = 0, actualBreakSec = 0,
            pauseCount = 0, isManualEntry = false, wasManuallyAdjusted = false, interruptedByReboot = false,
            sync = SyncMetadataPayload(account.value, 100, 100),
            calendarEventId = 41231, calendarBeginWallMs = 72489, calendarTitle = "Synthetic private calendar title"
        )
        val mutation = SyncMutationItem(
            "fixture-mutation", "focus_sessions", session.id, SyncOpType.UPSERT, 1, 100, session
        )
        assertTrue(gateway.pushMutations("fixture-access", SyncPushRequest(listOf(mutation))).isFailure)
        assertEquals(0, calls)
        val ended = mutation.copy(payload = session.copy(status = "COMPLETED", endedAtWallMs = 1100))
        gateway.pushMutations("fixture-access", SyncPushRequest(listOf(ended))).getOrThrow()
        val body = sent.toString()
        assertEquals(1, calls)
        assertFalse(body.contains("Synthetic private calendar title"))
        assertFalse(body.contains("41231"))
        assertFalse(body.contains("72489"))
    }

    @Test
    fun largeOutboxPageSplitsWithoutChangingMutationIdsOnRetry() = runTest {
        val batches = mutableListOf<List<String>>()
        var failSecondBatch = true
        val gateway = SupabaseSyncRemoteGateway(config) { _, _, _, _, body ->
            val items = requireNotNull(body).getValue("request").jsonObject.getValue("mutations").jsonArray
            batches += items.map { it.jsonObject.getValue("mutationId").jsonPrimitive.content }
            if (failSecondBatch && batches.size == 2) AuthHttpResponse(503, "unavailable")
            else AuthHttpResponse(200, """{"results":[]}""")
        }
        val note = "ö".repeat(50_000)
        val mutations = List(12) { index ->
            val id = "30000000-0000-4000-8000-${(index + 1).toString().padStart(12, '0')}"
            val task = PlannerTaskPayload(
                id = id, title = "Synthetic task", notes = note, recurrenceRule = "NONE",
                status = "TODO", priority = 1, sync = SyncMetadataPayload(account.value, 100, 100)
            )
            SyncMutationItem("fixture-$index", "planner_tasks", id, SyncOpType.UPSERT, 0, 100, task)
        }
        val request = SyncPushRequest(mutations)
        assertTrue(gateway.pushMutations("fixture-access", request).isFailure)
        assertEquals(listOf(7, 5), batches.map { it.size })
        assertEquals(mutations.map { it.mutationId }, batches.flatten())

        val firstAttempt = batches.toList()
        failSecondBatch = false
        batches.clear()
        gateway.pushMutations("fixture-access", request).getOrThrow()
        assertEquals(firstAttempt, batches)
    }

    private fun transportWith(response: AuthHttpResponse) = AuthHttpTransport { _, _, _, _, _ -> response }
}
