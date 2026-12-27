package dev.redfox.thunder.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.content.ContextCompat
import dev.redfox.thunder.app
import dev.redfox.thunder.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps readings coming while the app is closed: one reading a second while the app is open, every two seconds with
 * the screen on, every thirty with it off (Android stretches that further in deep sleep, which is fine: the fuel
 * gauge's counter covers the gap exactly). Battery, screen and plug events wake it early so every change is counted
 * against the right screen state.
 */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private lateinit var alerts: Alerts
    private lateinit var overlay: Overlay
    private var lastNotify = 0L
    private var lastWidgets = 0L
    private var lastWidgetLevel = -1

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { wake.trySend(Unit) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        alerts = Alerts(this)
        overlay = Overlay(this)
        val app = app
        startForeground(
            Notifications.LiveId,
            Notifications.live(this, app.monitor.live.value, app.monitor.settings.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(this, events, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        app.monitor.onReading = { live, prev ->
            val s = app.monitor.settings.value
            alerts.check(live, prev, s)
            overlay.update(live, s.tempUnit)
            val now = System.currentTimeMillis()
            if (now - lastNotify >= 2_000 || prev?.plugged != live.reading.plugged) {
                lastNotify = now
                getSystemService(NotificationManager::class.java)
                    .notify(Notifications.LiveId, Notifications.live(this, live, s))
            }
            if (live.reading.level != lastWidgetLevel || now - lastWidgets >= 60_000 || prev?.plugged != live.reading.plugged) {
                lastWidgets = now
                lastWidgetLevel = live.reading.level
                scope.launch { runCatching { Widgets.updateAll(this@MonitorService) } }
            }
        }
        app.bluetooth.onChange = { alerts.checkBluetooth(it, app.monitor.settings.value) }
        app.bluetooth.start()

        scope.launch {
            app.monitor.settings.map { it.overlay }.distinctUntilChanged().collect { on ->
                withContext(Dispatchers.Main) { if (on) overlay.show() else overlay.hide() }
            }
        }
        scope.launch {
            while (isActive) {
                runCatching { app.monitor.tick() }
                val live = app.monitor.live.value
                val interval = when {
                    app.visible -> 1_000L
                    live?.reading?.screenOn != false -> 2_000L
                    else -> 30_000L
                }
                withTimeoutOrNull(interval) { wake.receive() }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ActionStop) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Bluetooth permission may have just been granted, or the overlay switched on.
        app.bluetooth.start()
        wake.trySend(Unit)
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(events) }
        app.bluetooth.stop()
        app.monitor.onReading = null
        overlay.hide()
        runBlocking { runCatching { app.monitor.save() } }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ActionStop = "dev.redfox.thunder.STOP"

        /** The notification's Stop button. Monitoring starts again when Thunder is opened or the phone restarts. */
        fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context, 1, Intent(context, MonitorService::class.java).setAction(ActionStop), PendingIntent.FLAG_IMMUTABLE,
        )

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
        }
    }
}

/** Starts monitoring again after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { MonitorService.start(context) }
        }
    }
}
