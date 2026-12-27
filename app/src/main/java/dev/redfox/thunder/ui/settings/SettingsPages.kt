package dev.redfox.thunder.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.redfox.bedrock.components.BrButton
import dev.redfox.bedrock.components.BrChip
import dev.redfox.bedrock.components.BrDialog
import dev.redfox.bedrock.components.BrProgressRing
import dev.redfox.bedrock.components.BrSlider
import dev.redfox.bedrock.components.BrSwitch
import dev.redfox.bedrock.components.BrTextField
import dev.redfox.bedrock.components.ButtonVariant
import dev.redfox.bedrock.components.EmptyState
import dev.redfox.bedrock.components.IconTile
import dev.redfox.bedrock.components.ListGroup
import dev.redfox.bedrock.components.ListRow
import dev.redfox.bedrock.components.BrPage
import dev.redfox.bedrock.components.SegmentedControl
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.BuildConfig
import dev.redfox.thunder.R
import dev.redfox.thunder.app
import dev.redfox.thunder.data.BtKind
import dev.redfox.thunder.data.CurrentUnit
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Polarity
import dev.redfox.thunder.data.Settings
import dev.redfox.thunder.data.StatusMetric
import dev.redfox.thunder.data.TempUnit
import dev.redfox.thunder.service.MonitorService
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Google Play links here too, so the address must not change. */
private const val PRIVACY_POLICY = "https://debayan.space/thunder/privacy-policy"

private fun Context.save(change: (Settings) -> Settings) {
    app.scope.launch { app.settings.update(change) }
}

@Composable
fun SettingsPage(settings: Settings, onBack: () -> Unit, onAlarms: () -> Unit, onDevices: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var canOverlay by remember { mutableStateOf(AndroidSettings.canDrawOverlays(context)) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            canOverlay = AndroidSettings.canDrawOverlays(context)
            // Came back from granting it: switch it on as asked.
            if (canOverlay && pendingOverlay) { pendingOverlay = false; context.save { it.copy(overlay = true) } }
        }
    }
    var confirmClear by remember { mutableStateOf(false) }
    val tint = BedrockTheme.colors.accentSoft
    val box = BedrockTheme.colors.accentContainer

    BrPage(title = "Settings", onBack = onBack) {
        group("Alerts") {
            ListRow("Alarms", subtitle = "Charge level, full, low and temperature",
                leading = { IconTile(painterResource(R.drawable.ic_bell), tint = tint, container = box) },
                chevron = true, divider = true, onClick = onAlarms)
            ListRow("Bluetooth devices", subtitle = "Battery of headphones, watches and controllers",
                leading = { IconTile(painterResource(R.drawable.ic_bluetooth), tint = tint, container = box) },
                chevron = true, onClick = onDevices)
        }
        item {
            Label("Status bar", "The live number shown in the status bar, beside the clock.")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = BrSpacing.Gutter),
                horizontalArrangement = Arrangement.spacedBy(BrSpacing.S),
            ) {
                listOf(StatusMetric.Current to "Current", StatusMetric.Power to "Power", StatusMetric.Level to "Level",
                    StatusMetric.Temperature to "Temperature", StatusMetric.Off to "Icon only").forEach { (m, label) ->
                    BrChip(label, selected = settings.statusMetric == m, onClick = { context.save { it.copy(statusMetric = m) } })
                }
            }
        }
        group("Floating readout") {
            ListRow(
                "Show over other apps", subtitle = "A small card with current, power, voltage and temperature. Drag it anywhere.",
                trailing = {
                    BrSwitch(settings.overlay && canOverlay, onCheckedChange = { on ->
                        if (on && !canOverlay) {
                            pendingOverlay = true
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } else context.save { it.copy(overlay = on) }
                    })
                },
            )
        }
        item {
            Label("Temperature", null)
            SegmentedControl(
                listOf("°C", "°F", "K"), TempUnit.entries.indexOf(settings.tempUnit),
                onSelect = { i -> context.save { it.copy(tempUnit = TempUnit.entries[i]) } },
                modifier = Modifier.padding(horizontal = BrSpacing.Gutter),
            )
        }
        item { Calibration(settings) }
        group("Data") {
            ListRow("Clear history", subtitle = "Removes saved charges and drains, and health measurements",
                leading = { IconTile(painterResource(R.drawable.ic_trash)) }, divider = true, onClick = { confirmClear = true })
            // Opens in the browser; Thunder itself has no internet permission. Does nothing on a phone without one.
            ListRow("Privacy policy", subtitle = "Opens debayan.space in your browser",
                leading = { IconTile(painterResource(R.drawable.ic_shield)) }, chevron = true,
                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) } })
        }
        item {
            Text(
                "Thunder ${BuildConfig.VERSION_NAME}. Free, with no ads and no tracking: every reading stays on this phone.",
                style = BedrockTheme.typography.caption, color = BedrockTheme.colors.textTertiary,
                modifier = Modifier.padding(horizontal = BrSpacing.Gutter, vertical = BrSpacing.Section),
            )
        }
    }
    BrDialog(
        visible = confirmClear, onDismiss = { confirmClear = false },
        title = "Clear history?", message = "Every saved charge and drain goes, along with the health measurements. This can't be undone.",
        confirmLabel = "Clear", destructive = true,
        onConfirm = { confirmClear = false; context.app.scope.launch { context.app.monitor.clearHistory() } },
    )
}

/** Set when the user flips the overlay on before granting the permission, so it turns on when they come back. */
private var pendingOverlay = false

@Composable
private fun Calibration(settings: Settings) {
    val context = LocalContext.current
    val live by context.app.monitor.live.collectAsStateWithLifecycle()
    val design = context.app.reader.reportedDesignMah
    var size by remember(settings.designOverrideMah) {
        mutableStateOf(if (settings.designOverrideMah > 0) settings.designOverrideMah.toString() else "")
    }
    Column {
        Label("Calibration", "Phones report current in different ways. Auto works it out from the first few readings; change it only if the numbers look wrong.")
        Column(Modifier.padding(horizontal = BrSpacing.Gutter), verticalArrangement = Arrangement.spacedBy(BrSpacing.M)) {
            Caption("Unit")
            SegmentedControl(listOf("Auto", "Microamps", "Milliamps"), CurrentUnit.entries.indexOf(settings.unit),
                onSelect = { i -> context.save { it.copy(unit = CurrentUnit.entries[i]) } })
            Caption("Sign")
            SegmentedControl(listOf("Auto", "Normal", "Flipped"), Polarity.entries.indexOf(settings.polarity),
                onSelect = { i -> context.save { it.copy(polarity = Polarity.entries[i]) } })
            val raw = remember(live) { context.app.reader.rawCurrent() }
            val detected = listOfNotNull(
                settings.detectedMicro?.let { if (it) "microamps" else "milliamps" },
                settings.detectedInverted?.let { if (it) "flipped sign" else "normal sign" },
            ).joinToString(", ").ifEmpty { "still learning" }
            Text(
                "The phone says $raw right now, read as ${live?.reading?.currentMa?.let { Fmt.signed(it) } ?: "–"} mA. Auto found: $detected.",
                style = BedrockTheme.typography.caption, color = BedrockTheme.colors.textSecondary,
            )
        }
        ListGroup(Modifier.padding(horizontal = BrSpacing.Gutter).padding(top = BrSpacing.L)) {
            ListRow("Dual-cell battery", subtitle = "Doubles the current for phones with two cells that report one",
                trailing = { BrSwitch(settings.dualCell, onCheckedChange = { on -> context.save { it.copy(dualCell = on) } }) })
        }
        BrTextField(
            value = size,
            onValueChange = { v ->
                size = v.filter(Char::isDigit).take(5)
                val n = size.toIntOrNull() ?: 0
                if (n == 0 || n >= 500) context.save { it.copy(designOverrideMah = n) }
            },
            label = "Battery size (mAh)",
            placeholder = if (design > 0) "$design, as the phone reports" else "Not reported by this phone",
            supportingText = "Leave empty to use what the phone reports.",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(horizontal = BrSpacing.Gutter).padding(top = BrSpacing.L),
        )
    }
}

@Composable
fun AlarmsPage(settings: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    BrPage(title = "Alarms", subtitle = "A notification with sound, once each time it happens.", onBack = onBack) {
        item {
            AlarmCard(
                title = "Charged to a level", on = settings.chargeAlarm,
                onToggle = { v -> context.save { it.copy(chargeAlarm = v) } },
                value = settings.chargeTarget, range = 50..100, step = 5, suffix = "%",
                caption = { "Tells you at $it%, so you can unplug before it's full." },
                onValue = { v -> context.save { it.copy(chargeTarget = v) } },
            )
        }
        item {
            AlarmCard(
                title = "Fully charged", on = settings.fullAlarm,
                onToggle = { v -> context.save { it.copy(fullAlarm = v) } },
            )
        }
        item {
            AlarmCard(
                title = "Battery low", on = settings.lowAlarm,
                onToggle = { v -> context.save { it.copy(lowAlarm = v) } },
                value = settings.lowTarget, range = 5..50, step = 5, suffix = "%",
                caption = { "Tells you when it drops to $it%." },
                onValue = { v -> context.save { it.copy(lowTarget = v) } },
            )
        }
        item {
            AlarmCard(
                title = "Battery hot", on = settings.tempAlarm,
                onToggle = { v -> context.save { it.copy(tempAlarm = v) } },
                value = settings.tempMax, range = 35..50, step = 1, suffix = "°C",
                caption = { "Tells you when it reaches $it°C. Heat wears a battery fastest." },
                onValue = { v -> context.save { it.copy(tempMax = v) } },
            )
        }
    }
}

/** A switch with an optional threshold slider that only shows while the alarm is on. */
@Composable
private fun AlarmCard(
    title: String,
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    value: Int = 0,
    range: IntRange = 0..0,
    step: Int = 1,
    suffix: String = "",
    caption: ((Int) -> String)? = null,
    onValue: (Int) -> Unit = {},
) {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    var shown by remember(value) { mutableFloatStateOf(value.toFloat()) }
    ListGroup(Modifier.padding(horizontal = BrSpacing.Gutter).padding(bottom = BrSpacing.M)) {
        ListRow(title, trailing = { BrSwitch(on, onCheckedChange = onToggle) })
        if (caption != null && on) {
            Column(Modifier.padding(horizontal = BrSpacing.L).padding(bottom = BrSpacing.L)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${shown.roundToInt()}", style = type.figureLarge, color = colors.textPrimary)
                    Text(" $suffix", style = type.body, color = colors.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                }
                BrSlider(
                    value = shown,
                    onValueChange = { shown = it },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    steps = (range.last - range.first) / step - 1,
                    onValueChangeFinished = { onValue(shown.roundToInt()) },
                    modifier = Modifier.padding(vertical = BrSpacing.S),
                )
                Text(caption(shown.roundToInt()), style = type.caption, color = colors.textSecondary)
            }
        }
    }
}

@Composable
fun DevicesPage(settings: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    val bt = context.app.bluetooth
    var granted by remember { mutableStateOf(bt.hasPermission()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        if (it) MonitorService.start(context)
    }
    val devices by bt.devices.collectAsStateWithLifecycle()
    LaunchedEffect(granted) { if (granted) { bt.start(); bt.refresh() } }

    BrPage(title = "Bluetooth devices", onBack = onBack) {
        if (!granted) {
            item {
                EmptyState(
                    icon = painterResource(R.drawable.ic_bluetooth),
                    title = "See your devices' battery",
                    message = "Thunder needs permission to see paired Bluetooth devices. It only reads their names and battery levels.",
                    actionLabel = "Allow",
                    onAction = { ask.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                    modifier = Modifier.padding(top = BrSpacing.Section),
                )
            }
            return@BrPage
        }
        item {
            ListGroup(Modifier.padding(horizontal = BrSpacing.Gutter)) {
                ListRow("Low battery alarm", subtitle = "When a connected device drops to ${settings.btLowTarget}%",
                    trailing = { BrSwitch(settings.btLowAlarm, onCheckedChange = { v -> context.save { it.copy(btLowAlarm = v) } }) })
            }
        }
        if (devices.isEmpty()) {
            item {
                EmptyState(
                    icon = painterResource(R.drawable.ic_bluetooth), title = "No paired devices",
                    message = "Pair headphones, a watch or a controller in Bluetooth settings and they'll show up here.",
                    modifier = Modifier.padding(top = BrSpacing.Section),
                )
            }
            return@BrPage
        }
        item {
            Label("Paired", "Not every device shares its battery level; those show a dash.")
            ListGroup(Modifier.padding(horizontal = BrSpacing.Gutter)) {
                devices.forEachIndexed { i, d ->
                    ListRow(
                        title = d.name,
                        subtitle = if (d.connected) "Connected" else "Not connected",
                        leading = {
                            IconTile(
                                painterResource(
                                    when (d.kind) {
                                        BtKind.Headphones -> R.drawable.ic_headphones
                                        BtKind.Watch -> R.drawable.ic_watch
                                        BtKind.Speaker -> R.drawable.ic_speaker
                                        BtKind.Controller -> R.drawable.ic_gamepad
                                        BtKind.Other -> R.drawable.ic_device
                                    }
                                ),
                                tint = if (d.connected) BedrockTheme.colors.accentSoft else BedrockTheme.colors.textSecondary,
                                container = if (d.connected) BedrockTheme.colors.accentContainer else BedrockTheme.colors.surfaceHigh,
                            )
                        },
                        trailing = {
                            BrProgressRing(progress = (d.level ?: 0) / 100f, size = 40.dp, strokeWidth = 3.dp) {
                                Text(d.level?.let { "$it" } ?: "–", style = BedrockTheme.typography.labelSmall, color = BedrockTheme.colors.textPrimary)
                            }
                        },
                        divider = i < devices.lastIndex,
                    )
                }
            }
        }
        item {
            BrButton(
                text = "Refresh", onClick = { bt.refresh() }, variant = ButtonVariant.Plain,
                modifier = Modifier.fillMaxWidth().padding(BrSpacing.Gutter),
            )
        }
    }
}

private fun LazyListScope.group(title: String, rows: @Composable () -> Unit) {
    item {
        Label(title, null)
        ListGroup(Modifier.padding(horizontal = BrSpacing.Gutter)) { rows() }
    }
}

@Composable
private fun Label(title: String, note: String?) {
    Column(Modifier.padding(start = BrSpacing.Gutter + BrSpacing.XS, end = BrSpacing.Gutter, top = BrSpacing.XL, bottom = BrSpacing.M)) {
        Text(title, style = BedrockTheme.typography.label, color = BedrockTheme.colors.textPrimary)
        if (note != null) Text(note, style = BedrockTheme.typography.caption, color = BedrockTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = BedrockTheme.typography.labelSmall, color = BedrockTheme.colors.textSecondary)
}

