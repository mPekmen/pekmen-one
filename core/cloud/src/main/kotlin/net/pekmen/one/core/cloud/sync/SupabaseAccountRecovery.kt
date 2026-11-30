package net.pekmen.one.core.cloud.sync

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import net.pekmen.one.core.cloud.auth.AuthHttpTransport
import net.pekmen.one.core.cloud.auth.HttpsAuthTransport
import net.pekmen.one.core.cloud.auth.SupabaseAuthConfig
import net.pekmen.one.core.model.AccountId
import net.pekmen.one.core.model.PersonalSetup
import net.pekmen.one.core.model.PortableFocusPreferences
import net.pekmen.one.core.model.SkillTargets
import net.pekmen.one.core.model.ThemePreference
import java.io.IOException

data class AccountRecoverySnapshot(
    val setup: PersonalSetup,
    val revision: Long,
    val preferences: PortableFocusPreferences? = null
)

class SupabaseAccountRecovery internal constructor(
    private val config: SupabaseAuthConfig,
    private val transport: AuthHttpTransport
) {
    constructor(config: SupabaseAuthConfig) : this(config, HttpsAuthTransport)

    /** Only a successful response containing an empty list confirms absence. */
    suspend fun read(accessToken: String, account: AccountId): Result<AccountRecoverySnapshot?> = request(
        method = "GET",
        path = "/rest/v1/pekmen_account_recovery?owner_user_id=eq.${account.value}",
        accessToken = accessToken,
        account = account,
        body = null
    )

    /** Revision zero creates the first snapshot. An empty success result means a revision conflict. */
    suspend fun write(
        accessToken: String,
        account: AccountId,
        expectedRevision: Long,
        setup: PersonalSetup,
        preferences: PortableFocusPreferences
    ): Result<AccountRecoverySnapshot?> {
        val validSetup = setup.completed && setup.hasValidIdentity() && setup.hasValidGoals()
        if (!validSetup || expectedRevision < 0L) {
            return Result.failure(IllegalArgumentException("Invalid account recovery snapshot"))
        }
        val payload = RecoveryFields(
            displayName = setup.name,
            username = setup.username,
            purpose = setup.purpose,
            categories = setup.categories,
            dailyGoalMinutes = setup.dailyGoalMinutes,
            weeklyGoalMinutes = setup.weeklyGoalMinutes,
            preferredProfileId = setup.profileId,
            firstLessonId = setup.firstLessonId,
            preferences = RecoveryPreferenceFields(preferences)
        )
        return request(
            method = "POST",
            path = "/rest/v1/rpc/pekmen_write_account_recovery_v2",
            accessToken = accessToken,
            account = account,
            body = buildJsonObject {
                put("expected_revision", expectedRevision)
                put("payload", codec.encodeToJsonElement(RecoveryFields.serializer(), payload))
            }
        )
    }

    private suspend fun request(
        method: String,
        path: String,
        accessToken: String,
        account: AccountId,
        body: JsonObject?
    ): Result<AccountRecoverySnapshot?> = try {
        require(accessToken.isNotBlank())
        val response = transport.request(
            method, config.origin.resolve(path), config.publishableKey, accessToken, body
        )
        if (response.status !in 200..299) {
            Result.failure(IOException("Account recovery HTTP ${response.status}"))
        } else {
            val rows = codec.decodeFromString<List<JsonObject>>(response.body)
            require(rows.size <= 1)
            Result.success(rows.singleOrNull()?.let { decodeRow(it, account) })
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        Result.failure(IOException("Account recovery request failed"))
    }

    private fun decodeRow(row: JsonObject, account: AccountId): AccountRecoverySnapshot {
        require(row["owner_user_id"]?.jsonPrimitive?.contentOrNull == account.value)
        val revision = requireNotNull(row["revision"]?.jsonPrimitive?.longOrNull)
        require(revision > 0L)
        val fields = codec.decodeFromJsonElement(RecoveryFields.serializer(), row)
        val setup = PersonalSetup(
            name = fields.displayName,
            username = fields.username,
            purpose = fields.purpose,
            categories = fields.categories,
            dailyGoalMinutes = fields.dailyGoalMinutes,
            weeklyGoalMinutes = fields.weeklyGoalMinutes,
            profileId = fields.preferredProfileId,
            firstLessonId = fields.firstLessonId,
            completed = true
        )
        require(setup.hasValidIdentity() && setup.hasValidGoals() && setup.purpose.isNotBlank() &&
            setup.categories.isNotEmpty())
        return AccountRecoverySnapshot(setup, revision, fields.preferences?.toDomain())
    }

    @Serializable
    private data class RecoveryFields(
        @SerialName("display_name") val displayName: String,
        val username: String,
        val purpose: String,
        val categories: Set<String>,
        @SerialName("daily_goal_minutes") val dailyGoalMinutes: Int,
        @SerialName("weekly_goal_minutes") val weeklyGoalMinutes: Int,
        @SerialName("preferred_profile_id") val preferredProfileId: String,
        @SerialName("first_lesson_id") val firstLessonId: String? = null,
        @SerialName("focus_preferences") val preferences: RecoveryPreferenceFields? = null
    )

    @Serializable
    private data class RecoveryPreferenceFields(
        val theme: String,
        val rolloverHour: Int,
        val autoStartBreaks: Boolean,
        val autoStartNextFocus: Boolean,
        val customMinutes: Int,
        val customBreakEnabled: Boolean,
        val weekdayGoals: Map<Int, Int> = emptyMap(),
        val skillTopicIds: Set<String> = emptySet(),
        val skillTargets: Map<String, List<Int?>>? = null
    ) {
        constructor(prefs: PortableFocusPreferences) : this(
            prefs.theme.name, prefs.rolloverHour, prefs.autoStartBreaks, prefs.autoStartNextFocus,
            prefs.customMinutes, prefs.customBreakEnabled, prefs.weekdayGoals, prefs.skillTopicIds,
            prefs.skillTargets.orEmpty().mapValues { it.value.toValues() }
        )

        fun toDomain(): PortableFocusPreferences {
            require(rolloverHour in 0..12 && customMinutes in 1..480)
            require(weekdayGoals.all { (day, minutes) -> day in 1..7 && minutes in 0..1440 })
            require(skillTopicIds.size <= 100 && skillTargets.orEmpty().keys.all { it in skillTopicIds })
            return PortableFocusPreferences(
                ThemePreference.valueOf(theme), rolloverHour, autoStartBreaks, autoStartNextFocus,
                customMinutes, customBreakEnabled, weekdayGoals, skillTopicIds,
                skillTargets?.mapValues { SkillTargets.fromValues(it.value) }
            )
        }
    }

    companion object {
        private val codec = SyncPayloadJson.codec
    }
}
