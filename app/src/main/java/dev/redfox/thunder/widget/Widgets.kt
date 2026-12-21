package dev.redfox.thunder.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.redfox.thunder.MainActivity
import dev.redfox.thunder.app
import dev.redfox.thunder.data.ChargeState
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import kotlin.math.abs
import kotlin.math.roundToInt

// Bedrock Basalt + Moss, as plain colours: widgets can't read the app's theme.
private val Surface = Color(0xFF1A1A1C)
private val High = Color(0xFF2D2D31)
private val Text1 = Color(0xFFF3F2EF)
private val Text2 = Color(0xA3F3F2EF)
private val Accent = Color(0xFF5CC28A)
private val AccentSoft = Color(0xFFBDEBD0)

enum class WidgetKind { Level, Power, Temperature, Health }

object Widgets {
    suspend fun updateAll(context: Context) {
        LevelWidget().updateAll(context)
        PowerWidget().updateAll(context)
        TempWidget().updateAll(context)
        HealthWidget().updateAll(context)
    }
}

abstract class ThunderWidget(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.app
        if (app.monitor.live.value == null) runCatching { app.monitor.tick() }
        val live = app.monitor.live.value
        val unit = app.monitor.settings.value.tempUnit
        provideContent { Card(kind, live, unit) }
    }
}

class LevelWidget : ThunderWidget(WidgetKind.Level)
class PowerWidget : ThunderWidget(WidgetKind.Power)
class TempWidget : ThunderWidget(WidgetKind.Temperature)
class HealthWidget : ThunderWidget(WidgetKind.Health)

class LevelReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LevelWidget() }
class PowerReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PowerWidget() }
class TempReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TempWidget() }
class HealthReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HealthWidget() }

@Composable
private fun Card(kind: WidgetKind, live: Live?, unit: dev.redfox.thunder.data.TempUnit) {
    val r = live?.reading
    val (label, value, suffix, caption, fill) = when (kind) {
        WidgetKind.Level -> Quint(
            when { r == null -> "Battery"; r.state == ChargeState.Full -> "Full"; r.plugged -> "Charging"; else -> "Battery" },
            r?.level?.toString() ?: "–", "%",
            live?.etaMs?.let { if (r!!.plugged) "Full in ${Fmt.short(it)}" else "${Fmt.short(it)} left" } ?: "",
            (r?.level ?: 0) / 100f,
        )
        WidgetKind.Power -> Quint(
            if (r?.plugged == true) "Charging" else "Using",
            r?.let { Fmt.oneDecimal(abs(it.powerW)) } ?: "–", "W",
            r?.let { "${Fmt.signed(it.currentMa)} mA" } ?: "", null,
        )
        WidgetKind.Temperature -> {
            val t = r?.let { Fmt.temp(it.tempC, unit) }
            Quint("Temperature", t?.first ?: "–", t?.second ?: "", r?.let { "${Fmt.volts(it.voltageMv)} V" } ?: "", null)
        }
        WidgetKind.Health -> {
            val pct = live?.takeIf { it.designMah > 0 }?.let { (it.capacityMah * 100f / it.designMah).roundToInt().coerceAtMost(100) }
            Quint("Health", pct?.toString() ?: "–", if (pct != null) "%" else "",
                live?.let { "${Fmt.int(it.capacityMah)} mAh" } ?: "", pct?.let { it / 100f })
        }
    }
    val accent = r?.plugged == true
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(Surface).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(label, style = TextStyle(color = ColorProvider(if (accent) AccentSoft else Text2), fontSize = 13.sp, fontWeight = FontWeight.Medium))
        Row(verticalAlignment = Alignment.Vertical.Bottom) {
            Text(value, style = TextStyle(color = ColorProvider(Text1), fontSize = 34.sp))
            Text(" $suffix", style = TextStyle(color = ColorProvider(Text2), fontSize = 15.sp))
        }
        if (caption.isNotEmpty()) Text(caption, style = TextStyle(color = ColorProvider(Text2), fontSize = 12.sp), maxLines = 1)
        if (fill != null) {
            Spacer(GlanceModifier.height(8.dp))
            Bar(fill, if (accent || kind == WidgetKind.Health) Accent else AccentSoft)
        }
    }
}

/** A level bar: Glance has no canvas or weights, so the fill is sized from the widget's own width. */
@Composable
private fun Bar(fraction: Float, color: Color) {
    val width = LocalSize.current.width - 28.dp
    val filled = width * fraction.coerceIn(0f, 1f)
    Box(GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp).background(High)) {
        if (filled > 0.dp) Box(GlanceModifier.width(filled).height(6.dp).cornerRadius(3.dp).background(color)) {}
    }
}

private data class Quint(val a: String, val b: String, val c: String, val d: String, val e: Float?)
