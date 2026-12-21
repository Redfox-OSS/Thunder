package dev.redfox.thunder.ui.now

import android.os.BatteryManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.redfox.bedrock.components.IconTile
import dev.redfox.bedrock.components.ListGroup
import dev.redfox.bedrock.components.ListRow
import dev.redfox.bedrock.effects.Placeholder
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrShapes
import dev.redfox.thunder.R
import dev.redfox.thunder.data.CapacitySource
import dev.redfox.thunder.data.ChargeState
import dev.redfox.thunder.data.ChargeTypes
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.Settings
import dev.redfox.thunder.ui.kit.BatteryCell
import dev.redfox.thunder.ui.kit.CellLabel
import dev.redfox.thunder.ui.kit.CellMode
import dev.redfox.thunder.ui.kit.CellRow
import dev.redfox.thunder.ui.kit.Readout
import dev.redfox.thunder.ui.kit.Section
import dev.redfox.thunder.ui.kit.Sentence
import dev.redfox.thunder.ui.kit.TabPage
import dev.redfox.thunder.ui.kit.Tile
import dev.redfox.thunder.ui.kit.TileGrid
import dev.redfox.thunder.ui.kit.sentence
import kotlin.math.abs

/** Which live number a readout opens as a graph. */
enum class Metric { Current, Power, Temperature, Voltage }

class NowActions(
    val onSettings: () -> Unit,
    val onGraph: (Metric) -> Unit,
    val onAlarms: () -> Unit,
    val onDevices: () -> Unit,
)

@Composable
fun NowScreen(live: Live?, settings: Settings, actions: NowActions) {
    TabPage("Now", onSettings = actions.onSettings) {
        if (live == null) {
            Placeholder(Modifier.fillMaxWidth().height(300.dp), shape = BrShapes.Large)
            return@TabPage
        }
        val r = live.reading
        val charging = r.plugged && r.state != ChargeState.Full
        val (t, tu) = Fmt.temp(r.tempC, settings.tempUnit)
        CellRow(
            cell = { m ->
                BatteryCell(
                    fill = r.level / 100f,
                    mode = if (charging) CellMode.Charging else CellMode.Draining,
                    currentMa = { live.reading.currentMa },
                    modifier = m,
                    description = "Battery at ${r.level} percent, ${if (charging) "charging" else if (r.plugged) "full" else "draining"}",
                ) { CellLabel("${r.level}") }
            },
        ) {
            Readout(
                label = when {
                    r.state == ChargeState.Full -> "Full"
                    r.plugged && r.currentMa < 0 -> "Plugged in, still draining"
                    r.plugged -> "Charging"
                    else -> "Draining"
                },
                value = Fmt.signed(r.currentMa), unit = "mA", accentLabel = charging,
                onClick = { actions.onGraph(Metric.Current) },
            )
            Readout("Power", Fmt.oneDecimal(abs(r.powerW)), "W", onClick = { actions.onGraph(Metric.Power) })
            Readout("Temperature", t, tu, onClick = { actions.onGraph(Metric.Temperature) })
            Readout("Voltage", Fmt.volts(r.voltageMv), "V", onClick = { actions.onGraph(Metric.Voltage) })
        }
        Sentence(sentence(nowSentence(live, settings)))

        val s = live.session
        Section(if (r.plugged) "Since plugged in" else "Since unplugged")
        val cap = live.capacityMah.takeIf { it > 0 }
        val sign = if (r.plugged) "+" else "\u2212"
        TileGrid(
            listOf(
                Tile("Screen on", perHour(s.screenOnMah, s.screenOnMs, cap ?: 0)?.let { sign + it } ?: "–", "%/h",
                    usage(s.screenOnMs, s.screenOnMah), R.drawable.ic_eye),
                Tile("Screen off", perHour(s.screenOffMah, s.screenOffMs, cap ?: 0)?.let { sign + it } ?: "–", "%/h",
                    usage(s.screenOffMs, s.screenOffMah), R.drawable.ic_moon),
                Tile("Deep sleep", Fmt.short(s.deepSleepMs), null,
                    if (s.screenOffMs > 60_000) "${(s.deepSleepMs * 100 / s.screenOffMs).coerceIn(0, 100)}% of screen off" else "While the screen is off",
                    R.drawable.ic_sleep),
                Tile(if (r.plugged) "Added" else "Used", "$sign${Fmt.int(s.mah)}", "mAh",
                    "From ${s.startLevel}% over ${Fmt.duration(r.timeMs - s.startMs)}", R.drawable.ic_plus_circle),
            )
        )

        Section("Battery")
        val held = r.chargeMah ?: (live.capacityMah * r.level / 100)
        val health = if (live.capacitySource != CapacitySource.Design && live.designMah > 0 && cap != null)
            (cap * 100 / live.designMah).coerceAtMost(100) else null
        TileGrid(
            listOf(
                Tile("Holds now", Fmt.int(held), "mAh", cap?.let { "of ${Fmt.int(it)} mAh when full" }, R.drawable.ic_battery),
                Tile("Built for", if (live.designMah > 0) Fmt.int(live.designMah) else "–", if (live.designMah > 0) "mAh" else null,
                    "Design capacity", R.drawable.ic_box),
                Tile("Health", health?.toString() ?: "–", if (health != null) "%" else null,
                    if (health != null) "Estimated" else "Not measured yet", R.drawable.ic_nav_health),
                Tile("Cycles", r.cycleCount?.takeIf { it > 0 }?.let { Fmt.int(it) } ?: "–", null,
                    if (r.cycleCount?.takeIf { it > 0 } != null) "Full charges so far" else "Not reported", R.drawable.ic_cycle),
                Tile("Condition", condition(r.health), null, "As the phone reports it", R.drawable.ic_thermo),
                Tile("Type", r.technology, null, "Battery chemistry", R.drawable.ic_flask),
            )
        )

        Section("More")
        ListGroup {
            ListRow(
                "Alarms", subtitle = alarmSummary(settings),
                leading = { IconTile(painterResource(R.drawable.ic_bell), tint = BedrockTheme.colors.textSecondary) },
                chevron = true, divider = true, onClick = actions.onAlarms,
            )
            ListRow(
                "Bluetooth devices", subtitle = "Headphones, watches and controllers",
                leading = { IconTile(painterResource(R.drawable.ic_bluetooth), tint = BedrockTheme.colors.textSecondary) },
                chevron = true, onClick = actions.onDevices,
            )
        }
    }
}

private fun nowSentence(live: Live, settings: Settings): String {
    val r = live.reading
    val s = live.session
    val cap = live.capacityMah
    return when {
        r.state == ChargeState.Full -> "*Full.* Unplug whenever you like; keeping it at 100% for hours wears the battery a little faster."
        r.plugged -> {
            val full = live.etaMs?.let { "Full in *${Fmt.duration(it)}*." } ?: "Working out how long it needs."
            val target = live.etaTargetMs?.let { " *${settings.chargeTarget}%* at *${Fmt.clock(r.timeMs + it)}*." } ?: ""
            val type = ChargeTypes.of(live)?.let { "*${it.name}.* " } ?: ""
            type + full + target
        }
        else -> {
            val left = live.etaMs?.let { "At this rate, *${Fmt.duration(it)}* left." } ?: "Working out how long it lasts."
            val on = perHour(s.screenOnMah, s.screenOnMs, cap)
            val off = perHour(s.screenOffMah, s.screenOffMs, cap)
            val rates = if (on != null && off != null) " Screen on uses *$on%* an hour, screen off *$off%*." else ""
            left + rates
        }
    }
}

private fun perHour(mah: Float, ms: Long, cap: Int): String? {
    if (ms < 5 * 60_000 || cap <= 0) return null
    return Fmt.oneDecimal(mah / cap * 100f / (ms / 3_600_000f))
}

private fun usage(ms: Long, mah: Float) = "${Fmt.duration(ms)} · ${Fmt.int(mah)} mAh"

private fun condition(health: Int) = when (health) {
    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
    BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
    BatteryManager.BATTERY_HEALTH_COLD -> "Too cold"
    BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Fault reported"
    else -> "Not reported"
}

private fun alarmSummary(s: Settings): String {
    val on = buildList {
        if (s.chargeAlarm) add("at ${s.chargeTarget}%")
        if (s.fullAlarm) add("when full")
        if (s.lowAlarm) add("below ${s.lowTarget}%")
        if (s.tempAlarm) add("over ${s.tempMax}°C")
    }
    return if (on.isEmpty()) "None set" else "Tells you " + on.joinToString(", ")
}

