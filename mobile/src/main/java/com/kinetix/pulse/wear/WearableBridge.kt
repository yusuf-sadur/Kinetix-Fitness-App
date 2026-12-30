package com.kinetix.pulse.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.model.EditActiveSetCommand
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.ReminderNudgePayload
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.tasks.await
import java.util.concurrent.Executors

data class WatchLaunchResult(
    val syncedToDataLayer: Boolean,
    val connectedWatchName: String?,
    val watchLaunched: Boolean,
    val statusMessage: String
)

class WearableBridge(private val context: Context) {

    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val capabilityClient by lazy { Wearable.getCapabilityClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }
    private val remoteActivityHelper by lazy {
        RemoteActivityHelper(context, Executors.newSingleThreadExecutor())
    }

    suspend fun findConnectedWatchNodes(): List<Node> {
        return try {
            val capabilityInfo = capabilityClient
                .getCapability(
                    DataLayerContract.CAPABILITY_WEAR_COMPANION,
                    CapabilityClient.FILTER_REACHABLE
                )
                .await()
            val capableNodes = capabilityInfo.nodes.toList()
            if (capableNodes.isNotEmpty()) {
                capableNodes
            } else {
                nodeClient.connectedNodes.await()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to query connected Wear OS nodes", t)
            emptyList()
        }
    }

    /**
     * 1. Serializes the complete WorkoutPlanPayload and writes it to Wearable DataClient (durable).
     * 2. Sends an immediate MessageClient trigger on `/kinetix/start_workout` to all paired watches.
     * 3. Invokes RemoteActivityHelper to automatically wake and launch MainActivity on Pixel Watch 4.
     */
    suspend fun sendPlanAndLaunchWatch(plan: WorkoutPlanPayload): WatchLaunchResult {
        val jsonPayload = DataLayerContract.encodePlan(plan)
        val payloadBytes = jsonPayload.toByteArray(Charsets.UTF_8)

        var dataLayerWritten = false
        try {
            val putRequest = PutDataMapRequest.create(DataLayerContract.PATH_WORKOUT_PLAN).apply {
                dataMap.putString(DataLayerContract.KEY_PAYLOAD_JSON, jsonPayload)
                dataMap.putString(DataLayerContract.KEY_SESSION_ID, plan.sessionId)
                dataMap.putLong(DataLayerContract.KEY_TIMESTAMP_MS, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()

            dataClient.putDataItem(putRequest).await()
            dataLayerWritten = true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing workout plan to Wearable DataClient", t)
        }

        val nodes = findConnectedWatchNodes()
        if (nodes.isEmpty()) {
            return WatchLaunchResult(
                syncedToDataLayer = dataLayerWritten,
                connectedWatchName = null,
                watchLaunched = false,
                statusMessage = "Running on Pixel 9 Pro XL · Pair Pixel Watch 4 for live watch sync"
            )
        }

        var launchedCount = 0
        val primaryNode = nodes.firstOrNull { it.isNearby } ?: nodes.first()

        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(
                    node.id,
                    DataLayerContract.PATH_START_WORKOUT,
                    payloadBytes
                ).await()
            }.onFailure {
                Log.w(TAG, "MessageClient start_workout failed for ${node.displayName}", it)
            }

            runCatching {
                val remoteIntent = Intent(Intent.ACTION_VIEW).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    data = Uri.parse(
                        "${DataLayerContract.REMOTE_WORKOUT_URI}?sessionId=${plan.sessionId}"
                    )
                }
                remoteActivityHelper.startRemoteActivity(remoteIntent, node.id).await()
                launchedCount++
            }.onFailure {
                Log.w(TAG, "RemoteActivityHelper launch fallback for ${node.displayName}", it)
            }
        }

        return WatchLaunchResult(
            syncedToDataLayer = dataLayerWritten,
            connectedWatchName = primaryNode.displayName,
            watchLaunched = launchedCount > 0 || dataLayerWritten,
            statusMessage = "Launched on ${primaryNode.displayName} · Live sync active"
        )
    }

    suspend fun sendStopWorkout(sessionId: String) {
        val nodes = findConnectedWatchNodes()
        val bytes = sessionId.toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_STOP_WORKOUT, bytes).await()
            }
        }
    }

    suspend fun sendAdvancePhase(sessionId: String) {
        val nodes = findConnectedWatchNodes()
        val bytes = sessionId.toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_ADVANCE_PHASE, bytes).await()
            }
        }
    }

    suspend fun sendSelectActivity(activityId: String) {
        val nodes = findConnectedWatchNodes()
        val bytes = activityId.toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_SELECT_ACTIVITY, bytes).await()
            }
        }
    }

    suspend fun sendPauseWorkout(paused: Boolean) {
        val nodes = findConnectedWatchNodes()
        val bytes = paused.toString().toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_PAUSE_WORKOUT, bytes).await()
            }
        }
    }

    suspend fun sendUndoLastSet() {
        val nodes = findConnectedWatchNodes()
        val bytes = "undo".toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_UNDO_LAST_SET, bytes).await()
            }
        }
    }

    suspend fun sendAddAndSelectExercise(exercise: PlannedExercise) {
        val nodes = findConnectedWatchNodes()
        val bytes = DataLayerContract.encodePlannedExercise(exercise).toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_ADD_AND_SELECT_EXERCISE, bytes).await()
            }
        }
    }

    suspend fun sendEditActiveSet(command: EditActiveSetCommand) {
        val nodes = findConnectedWatchNodes()
        val bytes = DataLayerContract.encodeEditActiveSet(command).toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_EDIT_ACTIVE_SET, bytes).await()
            }
        }
    }

    suspend fun sendAdjustActiveWeight(delta: Double) {
        val nodes = findConnectedWatchNodes()
        val bytes = delta.toString().toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_ADJUST_ACTIVE_WEIGHT, bytes).await()
            }
        }
    }

    suspend fun sendDiscardWorkout(sessionId: String) {
        runCatching {
            val planUri = Uri.Builder()
                .scheme(PutDataRequest.WEAR_URI_SCHEME)
                .authority("*")
                .path(DataLayerContract.PATH_WORKOUT_PLAN)
                .build()
            dataClient.deleteDataItems(planUri, DataClient.FILTER_PREFIX).await()
        }
        val nodes = findConnectedWatchNodes()
        val bytes = sessionId.toByteArray(Charsets.UTF_8)
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_DISCARD_WORKOUT, bytes).await()
            }
        }
    }

    /** Sends a native accountability/motivation reminder nudge directly to Pixel Watch 4. */
    suspend fun sendReminderNudge(nudge: ReminderNudgePayload): Boolean {
        val nodes = findConnectedWatchNodes()
        if (nodes.isEmpty()) return false
        val bytes = DataLayerContract.encodeReminder(nudge).toByteArray(Charsets.UTF_8)
        var delivered = false
        nodes.forEach { node ->
            runCatching {
                messageClient.sendMessage(node.id, DataLayerContract.PATH_REMINDER_NUDGE, bytes).await()
                delivered = true
            }.onFailure {
                Log.w(TAG, "Failed sending reminder nudge to ${node.displayName}", it)
            }
        }
        return delivered
    }

    companion object {
        private const val TAG = "KinetixWearBridge"
    }
}
