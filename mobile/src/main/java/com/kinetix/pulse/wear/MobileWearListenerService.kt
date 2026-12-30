package com.kinetix.pulse.wear

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.kinetix.pulse.KinetixMobileApp
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MobileWearListenerService : WearableListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        val raw = messageEvent.data.toString(Charsets.UTF_8)
        when (messageEvent.path) {
            DataLayerContract.PATH_LIVE_TELEMETRY -> {
                runCatching { DataLayerContract.decodeTelemetry(raw) }
                    .onSuccess { MobileSessionBus.emitTelemetry(it) }
                    .onFailure { Log.w(TAG, "Invalid telemetry payload", it) }
            }
            DataLayerContract.PATH_WORKOUT_SUMMARY -> {
                handleWorkoutSummaryJson(raw)
            }
            DataLayerContract.PATH_DISCARD_WORKOUT -> {
                MobileSessionBus.emitDiscarded(raw)
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        dataEvents.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == DataLayerContract.PATH_WORKOUT_SUMMARY
            ) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val raw = dataMap.getString(DataLayerContract.KEY_PAYLOAD_JSON)
                if (!raw.isNullOrBlank()) {
                    handleWorkoutSummaryJson(raw)
                }
            }
        }
    }

    private fun handleWorkoutSummaryJson(rawJson: String) {
        val summary = runCatching { DataLayerContract.decodeSummary(rawJson) }
            .onFailure { Log.e(TAG, "Failed to parse summary payload", it) }
            .getOrNull() ?: return

        // Deduplicate dual DataClient + MessageClient delivery for the same workout session
        val isFirstDelivery = synchronized(processedSessionIds) {
            processedSessionIds.add(summary.sessionId)
        }
        if (!isFirstDelivery) return

        val app = application as? KinetixMobileApp
        if (app == null) {
            MobileSessionBus.emitSummary(summary)
            return
        }

        serviceScope.launch {
            runCatching {
                app.repository.saveCompletedSummary(summary, app.healthConnectManager)
                val synced = app.healthConnectManager.writeWorkoutSummary(summary)
                if (synced) {
                    app.repository.markSyncedToHealthConnect(summary.sessionId)
                }
            }.onFailure {
                Log.e(TAG, "Failed persisting watch workout summary", it)
            }
            // Emit after Room + Health Connect persistence so UI refresh sees latest records immediately
            MobileSessionBus.emitSummary(summary)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "KinetixMobileListener"
        private val processedSessionIds = LinkedHashSet<String>()
    }
}
