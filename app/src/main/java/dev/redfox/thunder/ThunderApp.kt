package dev.redfox.thunder

import android.app.Application
import android.content.Context
import dev.redfox.thunder.data.BatteryReader
import dev.redfox.thunder.data.BluetoothMonitor
import dev.redfox.thunder.data.Monitor
import dev.redfox.thunder.data.SettingsStore
import dev.redfox.thunder.data.ThunderDb
import dev.redfox.thunder.service.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ThunderApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var db: ThunderDb private set
    lateinit var settings: SettingsStore private set
    lateinit var reader: BatteryReader private set
    lateinit var monitor: Monitor private set
    lateinit var bluetooth: BluetoothMonitor private set

    /** True while the app is on screen: the service samples every second instead of every two. */
    @Volatile var visible: Boolean = false

    override fun onCreate() {
        super.onCreate()
        db = ThunderDb.open(this)
        settings = SettingsStore(this)
        reader = BatteryReader(this)
        monitor = Monitor(this, reader, settings, db, scope)
        bluetooth = BluetoothMonitor(this)
        Notifications.createChannels(this)
    }
}

val Context.app: ThunderApp get() = applicationContext as ThunderApp
