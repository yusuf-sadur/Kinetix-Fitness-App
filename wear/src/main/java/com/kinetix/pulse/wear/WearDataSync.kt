package com.kinetix.pulse.wear

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.WearDataLayerRegistry
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.model.LiveWorkoutTelemetry
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.tasks.await

/**
 * Powered by Google Horologist WearDataLayerRegistry + Play Services Wearable DataClient/MessageClient
 * to stream live telemetry and durably sync completed workouts back to Pixel 9 Pro XL.
 */
@OptIn(ExperimentalHorologistApi::class)
class WearDataSync(
    context: Context,
    private val registry: WearDataLayerRegistry
) {
    private val dataClient = registry.dataClient
    private val messageClient = registry.messageClient
    private val nodeClient = Wearable.getNodeClient(context)

    @Volatile private var cachedNodes: List<Node> = emptyList()
    @Volatile private var cachedNodesAtMs: Long = 0L

    private suspend fun getConnectedNodesCached(): List<Node> {
        val now = SystemClock.elapsedRealtime()
        val current = cachedNodes
        if (current.isNotEmpty() && now - cachedNodesAtMs < NODE_CACHE_TTL_MS) {
            return current
        }
        val fetched = nodeClient.connectedNodes.await()
        cachedNodes = fetched
        cachedNodesAtMs = now
        return fetched
    }

    suspend fun sendLiveTelemetry(telemetry: LiveWorkoutTelemetry) {
        val bytes = DataLayerContract.encodeTelemetry(telemetry).toByteArray(Charsets.UTF_8)
        runCatching {
            val nodes = getConnectedNodesCached()
            nodes.forEach { node ->
                runCatching {
                    messageClient.sendMessage(
                        node.id,
                        DataLayerContract.PATH_LIVE_TELEMETRY,
                        bytes
                    ).await()
                }.onFailure {
                    cachedNodesAtMs = 0L
                }
            }
        }.onFailure {
            cachedNodesAtMs = 0L
            Log.d(TAG, "Live telemetry skip (phone disconnected)", it)
        }
    }

    suspend fun syncCompletedWorkoutSummary(summary: WorkoutSummaryPayload): Boolean {
        val rawJson = DataLayerContract.encodeSummary(summary)
        val bytes = rawJson.toByteArray(Charsets.UTF_8)

        val putSuccess = runCatching {
            val putRequest = PutDataMapRequest.create(DataLayerContract.PATH_WORKOUT_SUMMARY).apply {
                dataMap.putString(DataLayerContract.KEY_PAYLOAD_JSON, rawJson)
                dataMap.putString(DataLayerContract.KEY_SESSION_ID, summary.sessionId)
                dataMap.putLong(DataLayerContract.KEY_TIMESTAMP_MS, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            dataClient.putDataItem(putRequest).await()
            true
        }.onFailure {
            Log.e(TAG, "Failed writing summary to DataClient", it)
        }.getOrDefault(false)

        runCatching {
            val nodes = nodeClient.connectedNodes.await()
            nodes.forEach { node ->
                runCatching {
                    messageClient.sendMessage(
                        node.id,
                        DataLayerContract.PATH_WORKOUT_SUMMARY,
                        bytes
                    ).await()
                }
            }
        }

        return putSuccess
    }

    suspend fun sendDiscardWorkout(sessionId: String) {
        val bytes = sessionId.toByteArray(Charsets.UTF_8)
        runCatching {
            val nodes = getConnectedNodesCached()
            nodes.forEach { node ->
                runCatching {
                    messageClient.sendMessage(
                        node.id,
                        DataLayerContract.PATH_DISCARD_WORKOUT,
                        bytes
                    ).await()
                }
            }
        }
    }

    companion object {
        private const val TAG = "KinetixWearSync"
        private const val NODE_CACHE_TTL_MS = 15_000L
    }
}
