package dev.redfox.thunder.ui.health

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.redfox.bedrock.components.BrCard
import dev.redfox.bedrock.components.ListGroup
import dev.redfox.bedrock.components.ListRow
import dev.redfox.bedrock.effects.Placeholder
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrShapes
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.app
import dev.redfox.thunder.data.CapacitySource
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.ui.kit.BatteryCell
import dev.redfox.thunder.ui.kit.CellLabel
import dev.redfox.thunder.ui.kit.CellNote
import dev.redfox.thunder.ui.kit.CellMode
import dev.redfox.thunder.ui.kit.CellRow
import dev.redfox.thunder.ui.kit.LiveGraph
import dev.redfox.thunder.ui.kit.Readout
import dev.redfox.thunder.ui.kit.Section
import dev.redfox.thunder.ui.kit.Sentence
import dev.redfox.thunder.ui.kit.TabPage
import dev.redfox.thunder.ui.kit.sentence
import kotlin.math.roundToInt

@Composable
fun HealthScreen(live: Live?, onSettings: () -> Unit) {
    val context = LocalContext.current
    val measured by remember { context.app.db.sessions().measured() }.collectAsStateWithLifecycle(emptyList())
    TabPage("Health", onSettings = onSettings) {
        if (live == null) {
            Placeholder(Modifier.fillMaxWidth().height(300.dp), shape = BrShapes.Large)
            return@TabPage
        }
        val design = live.designMah
        val cap = live.capacityMah
        // Only claim a number once something was actually measured: the design size alone says nothing about wear.
        val health = if (design > 0 && cap > 0 && live.capacitySource != CapacitySource.Design) (cap * 100f / design).roundToInt().coerceAtMost(100) else null
        val lost = if (health != null) (100 - health) / 100f else 0f
        CellRow(
            cell = { m ->
                BatteryCell(
                    fill = if (health != null) health / 100f else 0.96f, mode = CellMode.Health,
                    currentMa = { 0 }, modifier = m, lost = lost, ghost = health == null,
                    description = health?.let { "Battery health $it percent" } ?: "Battery health not measured yet",
                ) { if (health != null) CellLabel("$health") else CellNote("Not measured yet") }
            },
        ) {
            Readout("Health", health?.toString() ?: "–", if (health != null) "%" else "")
            Readout("Holds now", if (health != null) Fmt.int(cap) else "–", if (health != null) "mAh" else "")
            Readout("Built for", if (design > 0) Fmt.int(design) else "–", if (design > 0) "mAh" else "")
            Readout("Cycles", live.reading.cycleCount?.takeIf { it > 0 }?.let { Fmt.int(it) } ?: "–")
        }
        val lostMah = (design - cap).coerceAtLeast(0)
        Sentence(
            sentence(
                when {
                    design == 0 -> "Your phone doesn't report what its battery was built for. Set it in *Settings* to see health."
                    live.capacitySource == CapacitySource.Sessions ->
                        "The hatched band is the *${Fmt.int(lostMah)} mAh* your battery has lost since new. Measured from *${measured.size}* full ${if (measured.size == 1) "charge" else "charges"}."
                    live.capacitySource == CapacitySource.Gauge ->
                        "Read from your phone's *fuel gauge* for now. Charge from about 15% to full once and Thunder measures it itself."
                    else -> "Not measured yet. Charge from about *15%* to *full* in one go, at room temperature, and the first reading appears here."
                }
            )
        )

        if (measured.size >= 2) {
            Section("Capacity over time")
            BrCard(contentPadding = PaddingValues(BrSpacing.L)) {
                val ordered = measured.reversed()
                LiveGraph(
                    values = ordered.map { (it.capacityMah ?: 0).toFloat() },
                    color = BedrockTheme.colors.accentMain,
                    describe = { i -> "${Fmt.int(ordered[i].capacityMah ?: 0)} mAh · ${Fmt.day(ordered[i].startMs)}" },
                )
            }
        }

        if (measured.isNotEmpty()) {
            Section("Measurements")
            ListGroup {
                measured.take(12).forEachIndexed { i, s ->
                    ListRow(
                        title = Fmt.day(s.startMs),
                        subtitle = "${s.startLevel}% → ${s.endLevel}% · +${Fmt.int(s.mah)} mAh",
                        value = "${Fmt.int(s.capacityMah ?: 0)} mAh",
                        divider = i < minOf(measured.size, 12) - 1,
                    )
                }
            }
        }

        Section("How it's measured")
        Text(
            "Every charge that adds more than 60% counts. Thunder adds up what went in and scales it to a full battery, " +
                "then averages your last five. Heat and very fast charging make single readings swing, so the average " +
                "settles after a few charges.",
            style = BedrockTheme.typography.body,
            color = BedrockTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = BrSpacing.XS),
        )
    }
}
