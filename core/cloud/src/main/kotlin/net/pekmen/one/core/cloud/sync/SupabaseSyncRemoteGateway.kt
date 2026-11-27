package net.pekmen.one.core.cloud.sync

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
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
        return rpc(
            "pekmen_sync_push_v1",
            accessToken,
            transferable,
            SyncPushRequest.serializer(),
            SyncPushResponse.serializer()
        ).mapCatching { response ->
            response.copy(results = response.results.map { ack ->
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
    ): Result<Response> = try {
        require(accessToken.isNotBlank())
        val codec = SyncPayloadJson.codec
        val body = buildJsonObject { put("request", codec.encodeToJsonElement(input, request)) }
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
