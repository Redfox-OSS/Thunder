package dev.redfox.thunder.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BtKind { Headphones, Speaker, Watch, Controller, Other }

data class BtDevice(
    val address: String,
    val name: String,
    val kind: BtKind,
    val connected: Boolean,
    /** 0–100, or null when the device doesn't share its battery. */
    val level: Int?,
)

/**
 * Battery levels of paired Bluetooth devices. Android tracks these for headsets and many watches but only exposes
 * them through the device's hidden `getBatteryLevel()` and the battery-level broadcast, which is what this reads.
 */
class BluetoothMonitor(private val context: Context) {
    private val _devices = MutableStateFlow<List<BtDevice>>(emptyList())
    val devices: StateFlow<List<BtDevice>> = _devices.asStateFlow()
    private val levels = HashMap<String, Int>()
    private val connected = HashSet<String>()
    var onChange: ((List<BtDevice>) -> Unit)? = null

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context, intent: Intent) {
            val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
            when (intent.action) {
                ActionBatteryLevel -> {
                    val level = intent.getIntExtra(ExtraBatteryLevel, -1)
                    if (level in 0..100) levels[device.address] = level else levels.remove(device.address)
                    connected += device.address
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> connected += device.address
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> { connected -= device.address; levels.remove(device.address) }
            }
            refresh()
        }
    }

    private var registered = false

    fun start() {
        if (registered || !hasPermission()) return
        val filter = IntentFilter().apply {
            addAction(ActionBatteryLevel)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
        refresh()
    }

    fun stop() {
        if (registered) runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        if (!hasPermission()) { _devices.value = emptyList(); return }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
        val list = bonded.map { d ->
            val isConnected = d.address in connected || hidden<Boolean>(d, "isConnected") == true
            val level = levels[d.address] ?: hidden<Int>(d, "getBatteryLevel")?.takeIf { it in 0..100 }
            BtDevice(
                address = d.address,
                name = runCatching { d.alias ?: d.name }.getOrNull() ?: "Unnamed device",
                kind = kindOf(d.bluetoothClass),
                connected = isConnected,
                level = if (isConnected) level else null,
            )
        }.sortedWith(compareByDescending<BtDevice> { it.connected }.thenByDescending { it.level != null }.thenBy { it.name })
        _devices.value = list
        onChange?.invoke(list)
    }

    private fun kindOf(c: BluetoothClass?): BtKind = when (c?.majorDeviceClass) {
        BluetoothClass.Device.Major.AUDIO_VIDEO -> when (c.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> BtKind.Speaker
            else -> BtKind.Headphones
        }
        BluetoothClass.Device.Major.WEARABLE -> BtKind.Watch
        BluetoothClass.Device.Major.PERIPHERAL, BluetoothClass.Device.Major.TOY -> BtKind.Controller
        else -> BtKind.Other
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> hidden(device: BluetoothDevice, method: String): T? =
        runCatching { device.javaClass.getMethod(method).invoke(device) as T }.getOrNull()

    companion object {
        const val ActionBatteryLevel = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val ExtraBatteryLevel = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
