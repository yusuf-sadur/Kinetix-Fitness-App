package com.kinetix.pulse

import android.app.Application
import com.kinetix.pulse.data.KinetixRepository
import com.kinetix.pulse.health.HealthConnectManager
import com.kinetix.pulse.reminder.WorkoutReminderScheduler
import com.kinetix.pulse.shared.data.KinetixDatabase
import com.kinetix.pulse.wear.WearableBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KinetixMobileApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KinetixDatabase by lazy { KinetixDatabase.getInstance(this) }
    val repository: KinetixRepository by lazy { KinetixRepository(database.kinetixDao()) }
    val healthConnectManager: HealthConnectManager by lazy { HealthConnectManager(this) }
    val wearableBridge: WearableBridge by lazy { WearableBridge(this) }

    override fun onCreate() {
        super.onCreate()
        WorkoutReminderScheduler.ensureScheduled(this)
        appScope.launch {
            repository.ensureSeeded()
        }
    }
}
