package dev.redfox.thunder.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.redfox.bedrock.components.BrChip
import dev.redfox.bedrock.components.BrSheet
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.app
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.Point
import dev.redfox.thunder.data.Settings
import dev.redfox.thunder.data.TempUnit
import dev.redfox.thunder.ui.kit.LiveGraph

private val Ranges = listOf("15 min" to 15 * 60_000L, "1 h" to 3_600_000L, "6 h" to 6 * 3_600_000L, "24 h" to 24 * 3_600_000L)

/** A sheet with one metric drawn over time. The first range is live from memory; longer ones come from storage. */
@Composable
fun GraphSheet(metric: Metric?, live: Live?, settings: Settings, onDismiss: () -> Unit) {
    // Keep the last metric while the sheet slides away.
    var shown by remember { mutableStateOf(Metric.Current) }
    if (metric != null) shown = metric
    var range by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    var stored by remember { mutableStateOf<List<Point>>(emptyList()) }
    LaunchedEffect(range, metric) {
        if (metric != null && range > 0) {
            val now = System.currentTimeMillis()
            stored = context.app.db.samples().between(now - Ranges[range].second, now)
                .map { Point(it.timeMs, it.currentMa, it.voltageMv, it.tempC, it.level) }
        }
    }
    val points = if (range == 0) live?.trace.orEmpty() else stored
    val colors = BedrockTheme.colors
    val unit = settings.tempUnit

    BrSheet(visible = metric != null, onDismiss = onDismiss, title = title(shown)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = BrSpacing.Gutter).padding(bottom = BrSpacing.XL)) {
            Row(horizontalArrangement = Arrangement.spacedBy(BrSpacing.S), modifier = Modifier.padding(bottom = BrSpacing.L)) {
                Ranges.forEachIndexed { i, (label, _) -> BrChip(label, selected = range == i, onClick = { range = i }) }
            }
            val values = points.map { value(shown, it, unit) }
            val color = if (live?.reading?.plugged == true || shown == Metric.Temperature) colors.accentMain else colors.accentSoft
            LiveGraph(
                values = values,
                color = color,
                zero = if (shown == Metric.Current || shown == Metric.Power) 0f else null,
                describe = { i ->
                    val p = points[i]
                    val ago = (System.currentTimeMillis() - p.timeMs)
                    "${format(shown, values[i], unit)} · ${if (ago < 5_000) "now" else Fmt.clock(p.timeMs)}"
                },
            )
            if (values.size >= 2) {
                Row(Modifier.fillMaxWidth().padding(top = BrSpacing.L), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat("Lowest", format(shown, values.min(), unit))
                    Stat("Average", format(shown, values.average().toFloat(), unit))
                    Stat("Highest", format(shown, values.max(), unit))
                }
            } else {
                Text(
                    if (range == 0) "Readings appear here as they come in." else "Nothing stored for this stretch yet.",
                    style = BedrockTheme.typography.body, color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = BedrockTheme.typography.caption, color = BedrockTheme.colors.textSecondary)
        Text(value, style = BedrockTheme.typography.figure, color = BedrockTheme.colors.textPrimary)
    }
}

private fun title(m: Metric) = when (m) {
    Metric.Current -> "Current"
    Metric.Power -> "Power"
    Metric.Temperature -> "Temperature"
    Metric.Voltage -> "Voltage"
}

private fun value(m: Metric, p: Point, unit: TempUnit): Float = when (m) {
    Metric.Current -> p.currentMa.toFloat()
    Metric.Power -> p.currentMa * p.voltageMv / 1_000_000f
    Metric.Temperature -> when (unit) {
        TempUnit.Celsius -> p.tempC
        TempUnit.Fahrenheit -> p.tempC * 9 / 5 + 32
        TempUnit.Kelvin -> p.tempC + 273.15f
    }
    Metric.Voltage -> p.voltageMv / 1000f
}

private fun format(m: Metric, v: Float, unit: TempUnit): String = when (m) {
    Metric.Current -> "${Fmt.signed(v.toInt())} mA"
    Metric.Power -> "${Fmt.signedDecimal(v)} W"
    Metric.Temperature -> "${Fmt.oneDecimal(v)} ${Fmt.temp(0f, unit).second}"
    Metric.Voltage -> "${Fmt.volts((v * 1000).toInt())} V"
}
