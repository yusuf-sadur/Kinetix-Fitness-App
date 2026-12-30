package com.kinetix.pulse

import android.app.Application
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.WearDataLayerRegistry
import com.kinetix.pulse.wear.WearDataSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@OptIn(ExperimentalHorologistApi::class)
class KinetixWearApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val dataLayerRegistry: WearDataLayerRegistry by lazy {
        WearDataLayerRegistry.fromContext(
            application = this,
            coroutineScope = appScope
        )
    }

    val wearDataSync: WearDataSync by lazy {
        WearDataSync(
            context = this,
            registry = dataLayerRegistry
        )
    }
}
