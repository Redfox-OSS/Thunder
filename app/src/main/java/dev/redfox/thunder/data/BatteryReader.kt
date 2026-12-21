package dev.redfox.thunder.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ChargeState { Charging, Discharging, Full, NotCharging }

enum class Plug { None, Ac, Usb, Wireless, Dock }

/** One moment of the battery, already calibrated: [currentMa] is positive when energy flows into the battery. */
data class Reading(
    val timeMs: Long,
    val level: Int,
    val state: ChargeState,
    val plug: Plug,
    val currentMa: Int,
    val voltageMv: Int,
    val tempC: Float,
    /** What the fuel gauge says is in the battery right now, if the phone reports it. */
    val chargeMah: Int?,
    val cycleCount: Int?,
    val health: Int,
    val technology: String,
    val screenOn: Boolean,
    /** What the charger agreed to supply, from its negotiated maximum current and voltage, if the phone says. */
    val chargerW: Float? = null,
) {
    val plugged: Boolean get() = plug != Plug.None
    /** Positive while charging. */
    val powerW: Float get() = currentMa * voltageMv / 1_000_000f
}

/**
 * Reads the battery from [BatteryManager] and the sticky battery broadcast, and works out what the hardware means.
 *
 * Phones disagree on units and sign: most report current in microamps, some in milliamps, and some flip the sign. In
 * Auto mode this watches the raw numbers and settles on an answer: any magnitude over 15,000 can only be microamps, and
 * a positive reading while the battery is discharging means the sign is inverted. What it learns is returned so the
 * caller can save it.
 */
class BatteryReader(private val context: Context) {
    private val manager = context.getSystemService(BatteryManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    /** Design capacity from the framework's power profile, the same number the system's own battery screens use. */
    val reportedDesignMah: Int by lazy {
        runCatching {
            val cls = Class.forName("com.android.internal.os.PowerProfile")
            val profile = cls.getConstructor(Context::class.java).newInstance(context)
            (cls.getMethod("getBatteryCapacity").invoke(profile) as Double).roundToInt()
        }.getOrDefault(0).takeIf { it > 500 } ?: 0
    }

    /** Readings in a row whose sign disagreed with the charge state; three in a row flips the polarity. */
    private var disagreements = 0

    data class Learned(val micro: Boolean?, val inverted: Boolean?)

    fun read(settings: Settings): Pair<Reading, Learned> {
        val sticky: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) l * 100 / s else null
        } ?: manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plug = when {
            plugged and BatteryManager.BATTERY_PLUGGED_AC != 0 -> Plug.Ac
            plugged and BatteryManager.BATTERY_PLUGGED_USB != 0 -> Plug.Usb
            plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> Plug.Wireless
            plugged and BatteryManager.BATTERY_PLUGGED_DOCK != 0 -> Plug.Dock
            else -> Plug.None
        }
        val state = if (plug == Plug.None) ChargeState.Discharging else when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargeState.Charging
            BatteryManager.BATTERY_STATUS_FULL -> ChargeState.Full
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeState.NotCharging
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeState.Discharging
            else -> if (plug == Plug.None) ChargeState.Discharging else ChargeState.Charging
        }

        val raw = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        var micro = settings.detectedMicro
        var inverted = settings.detectedInverted
        if (abs(raw) > 15_000) micro = true
        val useMicro = when (settings.unit) {
            CurrentUnit.MicroAmps -> true
            CurrentUnit.MilliAmps -> false
            CurrentUnit.Auto -> micro ?: false
        }
        var ma = if (useMicro) raw / 1000 else raw
        // Learn the sign only while clearly discharging on battery, where the true sign must be negative.
        if (plug == Plug.None && abs(ma) > 20) {
            val looksInverted = ma > 0
            val current = inverted ?: false
            if (looksInverted != current) {
                if (++disagreements >= 3) { inverted = looksInverted; disagreements = 0 }
            } else {
                disagreements = 0
                if (inverted == null) inverted = current
            }
        }
        val flip = when (settings.polarity) {
            Polarity.Normal -> false
            Polarity.Inverted -> true
            Polarity.Auto -> inverted ?: false
        }
        if (flip) ma = -ma
        if (settings.dualCell) ma *= 2

        val counterRaw = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeMah = when {
            counterRaw <= 0 || counterRaw == Int.MIN_VALUE -> null
            counterRaw > 100_000 -> counterRaw / 1000
            else -> counterRaw
        }?.let { if (settings.dualCell) it * 2 else it }

        val cycles = sticky?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 }
        val maxUa = sticky?.getIntExtra("max_charging_current", 0) ?: 0
        val maxUv = sticky?.getIntExtra("max_charging_voltage", 0) ?: 0
        val chargerW = (maxUa / 1_000_000f * maxUv / 1_000_000f).takeIf { plugged != 0 && it in 2f..250f }
        val reading = Reading(
            timeMs = System.currentTimeMillis(),
            level = level.coerceIn(0, 100),
            state = state,
            plug = plug,
            currentMa = ma,
            voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
            tempC = (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            chargeMah = chargeMah,
            cycleCount = cycles,
            health = sticky?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
                ?: BatteryManager.BATTERY_HEALTH_UNKNOWN,
            technology = sticky?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() } ?: "Li-ion",
            screenOn = power.isInteractive,
            chargerW = chargerW,
        )
        return reading to Learned(micro, inverted)
    }

    /** Raw numbers for the calibration screen. */
    fun rawCurrent(): Int = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
}
