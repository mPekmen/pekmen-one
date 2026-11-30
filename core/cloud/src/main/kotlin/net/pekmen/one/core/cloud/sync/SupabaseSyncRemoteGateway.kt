package net.pekmen.one.core.cloud.sync

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import net.pekmen.one.core.cloud.auth.AuthHttpTransport
import net.pekmen.one.core.cloud.auth.BoundedSupabaseTransport
import net.pekmen.one.core.cloud.auth.SupabaseAuthConfig
import net.pekmen.one.core.model.FocusSessionStatus
import java.io.IOException

/** Authenticated PostgREST transport. Server error bodies may contain private row data. */
class SupabaseSyncRemoteGateway internal constructor(
    private val config: SupabaseAuthConfig,
    private val transport: AuthHttpTransport
) : SyncRemoteGateway {
    constructor(config: SupabaseAuthConfig) : this(config, BoundedSupabaseTransport(MAX_SYNC_RESPONSE_BYTES))

    /** Checks the wire contract only. Authorization is enforced in PostgreSQL. */
    suspend fun checkCompatibility(accessToken: String): Result<Unit> = rpc(
        function = "pekmen_sync_capabilities_v1",
        accessToken = accessToken,
        body = buildJsonObject {},
        output = SyncCapabilities.serializer()
    ).mapCatching { capabilities ->
        check(capabilities.protocolVersion == 1 && capabilities.recoveryWriteVersion == 2 &&
            capabilities.preferencesVersion == 2 && capabilities.skillTargetsVersion == 1) {
            "Unsupported cloud sync schema"
        }
    }

    override suspend fun pushMutations(
        accessToken: String,
        request: SyncPushRequest
    ): Result<SyncPushResponse> {
        if (request.mutations.any { !it.payload.canTravelBetweenDevices() }) {
            return Result.failure(IOException("Active focus sessions are local to this device"))
        }
        val transferable = request.copy(mutations = request.mutations.map {
            it.copy(payload = it.payload.withoutDeviceCalendar())
        })
        val results = mutableListOf<SyncMutationAck>()
        for (batch in transferable.batchesWithinServerLimit()) {
            val response = rpc(
                "pekmen_sync_push_v1",
                accessToken,
                batch,
                SyncPushRequest.serializer(),
                SyncPushResponse.serializer()
            ).getOrElse { return Result.failure(it) }
            results += response.results
        }
        return runCatching {
            SyncPushResponse(results.map { ack ->
                ack.copy(winningPayload = ack.winningPayload?.validateRemotePayload())
            })
        }
    }

    override suspend fun pullDeltas(
        accessToken: String,
        request: SyncPullRequest
    ): Result<SyncPullResponse> = rpc(
        "pekmen_sync_pull_v1", accessToken, request, SyncPullRequest.serializer(), SyncPullResponse.serializer()
    ).mapCatching { response ->
        response.copy(records = response.records.map { it.copy(payload = it.payload.validateRemotePayload()) })
    }

    private suspend fun <Request, Response> rpc(
        function: String,
        accessToken: String,
        request: Request,
        input: KSerializer<Request>,
        output: KSerializer<Response>
    ): Result<Response> = rpc(
        function, accessToken,
        buildJsonObject { put("request", SyncPayloadJson.codec.encodeToJsonElement(input, request)) },
        output
    )

    private suspend fun <Response> rpc(
        function: String, accessToken: String, body: JsonObject, output: KSerializer<Response>
    ): Result<Response> = try {
        require(accessToken.isNotBlank())
        val codec = SyncPayloadJson.codec
        val result = transport.request(
            "POST", config.origin.resolve("/rest/v1/rpc/$function"), config.publishableKey, accessToken, body
        )
        if (result.status in 200..299) {
            Result.success(codec.decodeFromString(output, result.body))
        } else {
            Result.failure(IOException("Cloud sync HTTP ${result.status}"))
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        Result.failure(IOException("Cloud sync request failed"))
    }

    companion object {
        private const val MAX_SYNC_RESPONSE_BYTES = 4 * 1024 * 1024
    }
}

private const val MAX_PUSH_BYTES = 1024 * 1024
private const val MAX_PUSH_MUTATIONS = 20
private const val LARGE_PUSH_BATCH_SIZE = 7
private val jsonWithWhitespace = Json(SyncPayloadJson.codec) { prettyPrint = true }

private fun SyncPushRequest.batchesWithinServerLimit(): List<SyncPushRequest> {
    // The RPC measures jsonb::text, whose separators include whitespace. Pretty printing
    // conservatively accounts for that overhead for these integer/string/boolean DTOs.
    // Seven individually valid mutations of at most 128 KiB always fit within 1 MiB.
    return mutations.chunked(MAX_PUSH_MUTATIONS).flatMap { page ->
        val batch = SyncPushRequest(page)
        val bytes = jsonWithWhitespace.encodeToString(SyncPushRequest.serializer(), batch)
            .encodeToByteArray().size
        if (bytes <= MAX_PUSH_BYTES) listOf(batch) else page.chunked(LARGE_PUSH_BATCH_SIZE).map(::SyncPushRequest)
    }
}

@Serializable
private data class SyncCapabilities(
    val protocolVersion: Int,
    val recoveryWriteVersion: Int,
    val preferencesVersion: Int,
    val skillTargetsVersion: Int = 0
)

private fun SyncEntityPayload.canTravelBetweenDevices(): Boolean =
    this !is FocusSessionPayload ||
        (status == FocusSessionStatus.COMPLETED.name || status == FocusSessionStatus.ABANDONED.name) &&
        endedAtWallMs != null && segments.all { it.endedAtWallMs != null }

private fun SyncEntityPayload.withoutDeviceCalendar(): SyncEntityPayload =
    if (this is FocusSessionPayload) {
        copy(calendarEventId = null, calendarBeginWallMs = null, calendarTitle = null)
    } else {
        this
    }

private fun SyncEntityPayload.validateRemotePayload(): SyncEntityPayload {
    if (!canTravelBetweenDevices()) throw IOException("Cloud sync returned an active focus session")
    return withoutDeviceCalendar()
}
