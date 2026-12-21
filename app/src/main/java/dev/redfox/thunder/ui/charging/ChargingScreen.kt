package dev.redfox.thunder.ui.charging

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.redfox.bedrock.components.BrCard
import dev.redfox.bedrock.effects.Placeholder
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrShapes
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.R
import dev.redfox.thunder.app
import dev.redfox.thunder.data.ChargeState
import dev.redfox.thunder.data.ChargeTypes
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.Plug
import dev.redfox.thunder.data.SessionEntity
import dev.redfox.thunder.data.SessionKind
import dev.redfox.thunder.data.Settings
import dev.redfox.thunder.ui.kit.BatteryCell
import dev.redfox.thunder.ui.kit.CellLabel
import dev.redfox.thunder.ui.kit.CellMode
import dev.redfox.thunder.ui.kit.CellRow
import dev.redfox.thunder.ui.kit.LiveGraph
import dev.redfox.thunder.ui.kit.Readout
import dev.redfox.thunder.ui.kit.Section
import dev.redfox.thunder.ui.kit.Sentence
import dev.redfox.thunder.ui.kit.TabPage
import dev.redfox.thunder.ui.kit.Tile
import dev.redfox.thunder.ui.kit.TileGrid
import dev.redfox.thunder.ui.kit.sentence
import dev.redfox.thunder.ui.now.Metric
import kotlin.math.abs

@Composable
fun ChargingScreen(live: Live?, settings: Settings, onSettings: () -> Unit, onGraph: (Metric) -> Unit) {
    val context = LocalContext.current
    val sessions by remember { context.app.db.sessions().all() }.collectAsStateWithLifecycle(emptyList())
    val lastCharge = sessions.firstOrNull { it.kind == SessionKind.Charge }
    TabPage("Charging", onSettings = onSettings) {
        if (live == null) {
            Placeholder(Modifier.fillMaxWidth().height(300.dp), shape = BrShapes.Large)
            return@TabPage
        }
        val r = live.reading
        if (r.plugged) Plugged(live, settings, onGraph) else Unplugged(live, lastCharge)
    }
}

@Composable
private fun Plugged(live: Live, settings: Settings, onGraph: (Metric) -> Unit) {
    val r = live.reading
    val s = live.session
    val full = r.state == ChargeState.Full
    val (t, tu) = Fmt.temp(r.tempC, settings.tempUnit)
    CellRow(
        cell = { m ->
            BatteryCell(
                fill = r.level / 100f, mode = if (full) CellMode.Draining else CellMode.Charging,
                currentMa = { live.reading.currentMa }, modifier = m,
                description = "Charging, ${r.level} percent, ${abs(r.currentMa)} milliamps",
            ) { CellLabel("${r.level}") }
        },
    ) {
        Readout(
            when { full -> "Full"; r.currentMa < 0 -> "Plugged in, still draining"; else -> "Charging" },
            Fmt.signed(r.currentMa), "mA", accentLabel = !full && r.currentMa >= 0, onClick = { onGraph(Metric.Current) },
        )
        Readout("Power", Fmt.oneDecimal(abs(r.powerW)), "W", onClick = { onGraph(Metric.Power) })
        Readout("Full in", live.etaMs?.let { Fmt.short(it) } ?: "–")
        Readout("Average", Fmt.int(s.avgMa), "mA")
    }
    val watts = abs(live.recentMa) * r.voltageMv / 1_000_000f
    val type = ChargeTypes.of(live)
    val target = live.etaTargetMs?.let { " It reaches *${settings.chargeTarget}%* at *${Fmt.clock(r.timeMs + it)}*." } ?: ""
    Sentence(
        sentence(
            when {
                full -> "*Full.* It's topping up in small sips now."
                type == null -> "Plugged into ${plugName(r.plug)}, but the phone is using more than it gets."
                else -> "*${type.name}* from ${plugName(r.plug)}, *${Fmt.oneDecimal(watts)} W* into the battery right now.$target"
            }
        )
    )
    Section("Last 15 minutes")
    BrCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(BrSpacing.L)) {
        val trace = live.trace
        LiveGraph(
            values = trace.map { it.currentMa.toFloat() },
            color = BedrockTheme.colors.accentMain,
            zero = 0f,
            describe = { i -> "${Fmt.signed(trace[i].currentMa)} mA · ${Fmt.clock(trace[i].timeMs)}" },
        )
    }
    Section("This charge")
    val hot = Fmt.temp(s.maxTempC, settings.tempUnit)
    TileGrid(
        listOfNotNull(
            type?.let { Tile("Charging", it.name, null, it.basis, R.drawable.ic_nav_charging) },
            Tile("Started", Fmt.clock(s.startMs), null, "At ${s.startLevel}%, ${Fmt.duration(r.timeMs - s.startMs)} ago", R.drawable.ic_clock),
            Tile("Added", "+${Fmt.int(s.mah)}", "mAh", "+${r.level - s.startLevel}% so far", R.drawable.ic_plus_circle),
            Tile("Lowest", if (s.count > 0) Fmt.signed(s.minMa) else "–", "mA", "Lowest current this charge", R.drawable.ic_arrow_down),
            Tile("Highest", if (s.count > 0) Fmt.signed(s.maxMa) else "–", "mA", "Highest current this charge", R.drawable.ic_arrow_up),
            Tile("Hottest", hot.first, hot.second, "Peak this charge", R.drawable.ic_thermo),
            Tile("Wear", if (live.capacityMah > 0) String.format("%.2f", s.mah / live.capacityMah) else "–", "cycles",
                "Added ÷ full battery", R.drawable.ic_cycle),
        )
    )
    if (type != null) Text2(type.note + " Watts here are what reaches the battery, so they read lower than the charger's label.")
    Text2("Speed changes with heat and level: phones slow down past 80% and when warm, so a charger rarely holds its rated watts for long.")
}

@Composable
private fun Unplugged(live: Live, last: SessionEntity?) {
    val r = live.reading
    CellRow(
        cell = { m ->
            BatteryCell(
                fill = r.level / 100f, mode = CellMode.Draining, currentMa = { live.reading.currentMa }, modifier = m,
                description = "Not charging, ${r.level} percent",
            ) { CellLabel("${r.level}") }
        },
    ) {
        Readout("Last charge", last?.let { "+${it.levelChange}" } ?: "–", if (last != null) "%" else "")
        Readout("Added", last?.let { Fmt.int(it.mah) } ?: "–", if (last != null) "mAh" else "")
        Readout("Took", last?.let { Fmt.short(it.durationMs) } ?: "–")
        Readout("Average", last?.let { Fmt.int(it.avgMa) } ?: "–", if (last != null) "mA" else "")
    }
    Sentence(
        sentence(
            if (last == null) "Plug in to see how fast your charger really is. Every charge is saved to *History*."
            else "Plug in to see live speed. Last time it went from *${last.startLevel}%* to *${last.endLevel}%* on ${Fmt.day(last.startMs)}."
        )
    )
}

@Composable
private fun Text2(text: String) {
    androidx.compose.material3.Text(
        text, style = BedrockTheme.typography.caption, color = BedrockTheme.colors.textTertiary,
        modifier = Modifier.padding(horizontal = BrSpacing.XS, vertical = BrSpacing.L),
    )
}

private fun plugName(p: Plug) = when (p) {
    Plug.Ac -> "a wall charger"
    Plug.Usb -> "USB"
    Plug.Wireless -> "a wireless pad"
    Plug.Dock -> "a dock"
    Plug.None -> "the charger"
}
