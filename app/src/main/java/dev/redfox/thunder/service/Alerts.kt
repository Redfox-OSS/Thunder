package dev.redfox.thunder.service

import android.content.Context
import dev.redfox.thunder.data.BtDevice
import dev.redfox.thunder.data.ChargeState
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.Reading
import dev.redfox.thunder.data.Settings

/** Fires each alarm once per crossing: a charge alarm once per charge, a temperature alarm once until it cools. */
class Alerts(private val context: Context) {
    private var chargeFired = false
    private var fullFired = false
    private var lowFired = false
    private var tempFired = false
    private val btFired = HashSet<String>()

    fun check(live: Live, prev: Reading?, s: Settings) {
        val r = live.reading
        if (prev != null && prev.plugged != r.plugged) {
            chargeFired = false; fullFired = false; lowFired = false
        }
        if (s.chargeAlarm && r.plugged && !chargeFired && r.level >= s.chargeTarget && live.session.startLevel < s.chargeTarget) {
            chargeFired = true
            Notifications.alert(context, 10, "Charged to ${r.level}%", "You asked to know at ${s.chargeTarget}%. Unplug now to go easy on the battery.")
        }
        if (s.fullAlarm && r.plugged && !fullFired && (r.state == ChargeState.Full || r.level >= 100)) {
            fullFired = true
            Notifications.alert(context, 11, "Fully charged", "The battery is at 100%.")
        }
        if (s.lowAlarm && !r.plugged && !lowFired && r.level <= s.lowTarget) {
            lowFired = true
            val left = live.etaMs?.let { " About ${Fmt.duration(it)} left at this rate." } ?: ""
            Notifications.alert(context, 12, "Battery at ${r.level}%", "Time to find a charger.$left")
        }
        if (s.tempAlarm) {
            if (!tempFired && r.tempC >= s.tempMax) {
                tempFired = true
                val (t, u) = Fmt.temp(r.tempC, s.tempUnit)
                Notifications.alert(context, 13, "Battery is hot: $t $u", "Heat wears a battery fastest. Let it rest or take it off the charger.")
            } else if (tempFired && r.tempC <= s.tempMax - 2) {
                tempFired = false
            }
        }
    }

    fun checkBluetooth(devices: List<BtDevice>, s: Settings) {
        if (!s.btLowAlarm) return
        devices.forEach { d ->
            val level = d.level ?: return@forEach
            if (level <= s.btLowTarget && d.address !in btFired) {
                btFired += d.address
                Notifications.alert(context, 100 + (d.address.hashCode() and 0xff), "${d.name} at $level%", "Charge it soon.")
            } else if (level > s.btLowTarget + 5) {
                btFired -= d.address
            }
        }
    }
}
