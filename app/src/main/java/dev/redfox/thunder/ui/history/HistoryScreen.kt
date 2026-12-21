package dev.redfox.thunder.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.redfox.bedrock.components.BrCard
import dev.redfox.bedrock.components.BrChip
import dev.redfox.bedrock.components.BrProgressBar
import dev.redfox.bedrock.components.BrSheet
import dev.redfox.bedrock.components.BrTag
import dev.redfox.bedrock.components.EmptyState
import dev.redfox.bedrock.components.ListGroup
import dev.redfox.bedrock.components.ListRow
import dev.redfox.bedrock.components.TagTone
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.R
import dev.redfox.thunder.app
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.SessionEntity
import dev.redfox.thunder.data.SessionKind
import dev.redfox.thunder.ui.kit.LiveGraph
import dev.redfox.thunder.ui.kit.Section
import dev.redfox.thunder.ui.kit.TabPage
import kotlin.math.abs

@Composable
fun HistoryScreen(live: Live?, onSettings: () -> Unit) {
    val context = LocalContext.current
    val sessions by remember { context.app.db.sessions().all() }.collectAsStateWithLifecycle(emptyList())
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<SessionEntity?>(null) }
    val shown = sessions.filter {
        when (filter) { 1 -> it.kind == SessionKind.Charge; 2 -> it.kind == SessionKind.Discharge; else -> true }
    }.take(300)

    TabPage("History", onSettings = onSettings) {
        live?.let { LiveSession(it) }
        Row(Modifier.padding(top = BrSpacing.XL), horizontalArrangement = Arrangement.spacedBy(BrSpacing.S)) {
            listOf("All", "Charging", "Draining").forEachIndexed { i, label ->
                BrChip(label, selected = filter == i, onClick = { filter = i })
            }
        }
        if (shown.isEmpty()) {
            EmptyState(
                icon = painterResource(R.drawable.ic_nav_history),
                title = if (sessions.isEmpty()) "Nothing logged yet" else "None of these yet",
                message = "Each time you plug in or unplug, the stretch before it is saved here with what it added or used.",
                modifier = Modifier.padding(top = BrSpacing.Section),
            )
            return@TabPage
        }
        shown.groupBy { Fmt.day(it.startMs) }.forEach { (day, list) ->
            Section(day)
            ListGroup {
                list.forEachIndexed { i, s ->
                    ListRow(
                        title = "${s.startLevel}% → ${s.endLevel}%",
                        subtitle = "${Fmt.clock(s.startMs)}–${Fmt.clock(s.endMs)} · ${Fmt.duration(s.durationMs)}",
                        value = "${if (s.kind == SessionKind.Charge) "+" else "\u2212"}${Fmt.int(s.mah)} mAh",
                        divider = i < list.lastIndex,
                        onClick = { open = s },
                    )
                }
            }
        }
    }
    SessionSheet(open, onDismiss = { open = null })
}

@Composable
private fun LiveSession(live: Live) {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    val s = live.session
    val r = live.reading
    val change = r.level - s.startLevel
    BrCard(contentPadding = PaddingValues(BrSpacing.L)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Live session", style = type.labelSmall, color = colors.textSecondary, modifier = Modifier.weight(1f))
            BrTag(if (r.plugged) "Charging" else "Draining", tone = if (r.plugged) TagTone.Accent else TagTone.Neutral)
        }
        Row(Modifier.fillMaxWidth().padding(top = BrSpacing.S), verticalAlignment = Alignment.Bottom) {
            Text("${s.startLevel}% → ${r.level}%", style = type.figureLarge, color = colors.textPrimary, modifier = Modifier.weight(1f))
            Text(Fmt.duration(r.timeMs - s.startMs), style = type.figure, color = colors.textSecondary)
        }
        Text(
            "${if (change >= 0) "+" else "\u2212"}${abs(change)}% · ${if (r.plugged) "+" else "\u2212"}${Fmt.int(s.mah)} mAh · since ${Fmt.clock(s.startMs)}",
            style = type.caption, color = colors.textSecondary, modifier = Modifier.padding(top = BrSpacing.XS),
        )
        BrProgressBar(
            progress = r.level / 100f,
            color = if (r.plugged) colors.accentMain else colors.accentSoft,
            modifier = Modifier.fillMaxWidth().padding(top = BrSpacing.M),
        )
    }
}

@Composable
private fun SessionSheet(session: SessionEntity?, onDismiss: () -> Unit) {
    var last by remember { mutableStateOf<SessionEntity?>(null) }
    if (session != null) last = session
    val s = last
    val context = LocalContext.current
    var currents by remember { mutableStateOf<List<Pair<Long, Int>>>(emptyList()) }
    LaunchedEffect(session) {
        if (session != null) currents = context.app.db.samples().between(session.startMs, session.endMs).map { it.timeMs to it.currentMa }
    }
    BrSheet(
        visible = session != null, onDismiss = onDismiss,
        title = s?.let { if (it.kind == SessionKind.Charge) "Charge" else "Drain" },
    ) {
        if (s == null) return@BrSheet
        Column(Modifier.padding(horizontal = BrSpacing.Gutter).padding(bottom = BrSpacing.XL)) {
            if (currents.size >= 2) {
                LiveGraph(
                    values = currents.map { it.second.toFloat() },
                    color = BedrockTheme.colors.accentMain,
                    zero = 0f,
                    describe = { i -> "${Fmt.signed(currents[i].second)} mA · ${Fmt.clock(currents[i].first)}" },
                    modifier = Modifier.padding(bottom = BrSpacing.L),
                )
            }
            val hours = s.durationMs / 3_600_000f
            ListGroup {
                ListRow("When", value = "${Fmt.day(s.startMs)}, ${Fmt.clock(s.startMs)}–${Fmt.clock(s.endMs)}", divider = true)
                ListRow("Level", value = "${s.startLevel}% → ${s.endLevel}%", divider = true)
                ListRow(if (s.kind == SessionKind.Charge) "Added" else "Used", value = "${Fmt.int(s.mah)} mAh", divider = true)
                ListRow("Rate", value = if (hours > 0.02f) "${Fmt.oneDecimal(abs(s.levelChange) / hours)}%/h" else "–", divider = true)
                ListRow("Average · peak", value = "${Fmt.int(s.avgMa)} · ${Fmt.int(s.peakMa)} mA", divider = true)
                if (s.kind == SessionKind.Discharge) {
                    ListRow("Screen on", value = "${Fmt.duration(s.screenOnMs)} · ${Fmt.int(s.screenOnMah)} mAh", divider = true)
                    ListRow("Screen off", value = "${Fmt.duration(s.screenOffMs)} · ${Fmt.int(s.screenOffMah)} mAh", divider = true)
                    ListRow("Deep sleep", value = Fmt.duration(s.deepSleepMs), divider = true)
                }
                s.capacityMah?.let { ListRow("Full battery from this", value = "${Fmt.int(it)} mAh", divider = true) }
                ListRow("Hottest", value = "${Fmt.oneDecimal(s.maxTempC)} °C")
            }
        }
    }
}
