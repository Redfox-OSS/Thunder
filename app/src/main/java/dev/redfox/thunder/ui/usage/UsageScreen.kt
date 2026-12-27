package dev.redfox.thunder.ui.usage

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.redfox.bedrock.components.BrButton
import dev.redfox.bedrock.components.ButtonVariant
import dev.redfox.bedrock.components.ListGroup
import dev.redfox.bedrock.components.ListRow
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.app
import dev.redfox.thunder.data.AppUsageEntity
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.hasUsageAccess
import dev.redfox.thunder.ui.kit.Band
import dev.redfox.thunder.ui.kit.BatteryCell
import dev.redfox.thunder.ui.kit.CellLabel
import dev.redfox.thunder.ui.kit.CellNote
import dev.redfox.thunder.ui.kit.CellMode
import dev.redfox.thunder.ui.kit.CellRow
import dev.redfox.thunder.ui.kit.Readout
import dev.redfox.thunder.ui.kit.Section
import dev.redfox.thunder.ui.kit.Sentence
import dev.redfox.thunder.ui.kit.TabPage
import dev.redfox.thunder.ui.kit.sentence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** One app's day: time on screen from the system, battery drawn from Thunder's own tracking. */
data class AppDay(val pkg: String, val name: String, val foregroundMs: Long, val mah: Float)

@Composable
fun UsageScreen(live: Live?, onSettings: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    // Checked again every time the screen comes back, so returning from system settings unlocks it at once.
    val demo = context.app.monitor.demo != null
    var allowed by remember { mutableStateOf(demo || hasUsageAccess(context)) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = demo || hasUsageAccess(context) }
    }
    val today = LocalDate.now().toString()
    val tracked by remember(today) { context.app.db.usage().day(today) }.collectAsStateWithLifecycle(emptyList())
    val apps by produceState(emptyList<AppDay>(), allowed, tracked) {
        value = when {
            demo -> withContext(Dispatchers.IO) { tracked.map { AppDay(it.pkg, label(context, it.pkg), it.foregroundMs, it.mah) } }
            allowed -> withContext(Dispatchers.IO) { merge(context, tracked) }
            else -> emptyList()
        }
    }

    TabPage("Usage", onSettings = onSettings) {
        val total = apps.sumOf { it.mah.toDouble() }.toFloat()
        val screen = apps.sumOf { it.foregroundMs }
        val ramp = rampColors()
        val top = apps.filter { it.mah > 0.05f }.take(ramp.size - 1)
        val rest = total - top.sumOf { it.mah.toDouble() }.toFloat()
        val bands = top.mapIndexed { i, a -> Band(a.mah, ramp[i]) } + if (rest > 0.05f) listOf(Band(rest, ramp.last())) else emptyList()
        val cap = live?.capacityMah ?: 0

        CellRow(
            cell = { m ->
                BatteryCell(
                    fill = 0.8f, mode = CellMode.Usage, currentMa = { 0 }, modifier = m,
                    bands = bands, ghost = bands.isEmpty(),
                    description = "Used ${Fmt.int(total)} milliamp hours today across ${top.size} apps",
                ) {
                    when {
                        !allowed -> CellNote("Waiting for usage access")
                        bands.isEmpty() -> CellNote("Nothing counted yet")
                        else -> CellLabel(Fmt.int(total), " mAh")
                    }
                }
            },
        ) {
            if (!allowed) {
                // The ask sits beside the cell, clear of the nav bar.
                Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Text(
                        "See which apps use your battery.",
                        style = BedrockTheme.typography.headline, color = BedrockTheme.colors.textPrimary,
                    )
                    Text(
                        "Thunder needs usage access to see which app is on screen, even while Thunder is closed, and count its battery use. Nothing leaves your phone.",
                        style = BedrockTheme.typography.body, color = BedrockTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = BrSpacing.S, bottom = BrSpacing.L),
                    )
                    BrButton(
                        text = "Allow",
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        variant = ButtonVariant.Primary,
                    )
                }
                return@CellRow
            }
            Readout("Used today", Fmt.int(total), "mAh")
            Readout("Of a full charge", if (cap > 0) Fmt.oneDecimal(total / cap * 100) else "–", if (cap > 0) "%" else "")
            Readout("Screen time", Fmt.short(screen))
            Readout("Apps", "${apps.count { it.foregroundMs > 0 }}")
        }

        if (!allowed) return@TabPage
        val leader = top.firstOrNull()
        Sentence(
            sentence(
                when {
                    leader == null -> "Nothing counted yet today. Battery use is added up while the screen is on and an app is in front."
                    else -> "*${leader.name}* used the most: *${Fmt.int(leader.mah)} mAh* in ${Fmt.duration(leader.foregroundMs)}."
                }
            )
        )

        if (apps.isNotEmpty()) {
            Section("App breakdown")
            ListGroup {
                apps.forEachIndexed { i, a ->
                    val color = top.indexOf(a).takeIf { it >= 0 }?.let { ramp[it] }
                    ListRow(
                        title = a.name,
                        subtitle = "${Fmt.duration(a.foregroundMs)} on screen",
                        leading = { AppIcon(a.pkg, color) },
                        value = when { a.mah >= 10f -> "${Fmt.int(a.mah)} mAh"; a.mah >= 0.05f -> "${Fmt.oneDecimal(a.mah)} mAh"; else -> "–" },
                        divider = i < apps.lastIndex,
                    )
                }
            }
        }
    }
}

/** The cell's layers, one family from deep to light so they read as one liquid in strata, then grey for the rest. */
@Composable
private fun rampColors(): List<Color> {
    val a = BedrockTheme.colors.accent
    return listOf(
        lerp(a.main, a.deep, 0.35f), a.main, lerp(a.main, a.soft, 0.3f), lerp(a.main, a.soft, 0.55f),
        lerp(a.main, a.soft, 0.75f), a.soft, BedrockTheme.colors.surfaceHigh,
    )
}

@Composable
private fun AppIcon(pkg: String, dot: Color?) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(34.dp)) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(34.dp).clip(CircleShape)) }
            ?: Box(Modifier.size(34.dp).clip(CircleShape).background(BedrockTheme.colors.surfaceHigh))
        if (dot != null) {
            Box(Modifier.size(12.dp).align(androidx.compose.ui.Alignment.BottomEnd).clip(CircleShape).background(BedrockTheme.colors.surface).padding(2.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            }
        }
    }
}

/** Joins the system's screen time for today with Thunder's battery counts. */
private fun merge(context: Context, tracked: List<AppUsageEntity>): List<AppDay> {
    val usm = context.getSystemService(UsageStatsManager::class.java)
    val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val stats = usm.queryAndAggregateUsageStats(start, System.currentTimeMillis())
    val pm = context.packageManager
    val byPkg = tracked.associateBy { it.pkg }
    val pkgs = (stats.filterValues { it.totalTimeInForeground > 30_000 }.keys + byPkg.keys)
        .filter { it != launcher(context) }
    return pkgs.map { pkg ->
        val name = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        AppDay(pkg, name, stats[pkg]?.totalTimeInForeground ?: byPkg[pkg]?.foregroundMs ?: 0, byPkg[pkg]?.mah ?: 0f)
    }.sortedWith(compareByDescending<AppDay> { it.mah }.thenByDescending { it.foregroundMs })
}

/** An installed app's name, or a readable one for the demo's sample apps that aren't installed. */
private fun label(context: Context, pkg: String): String =
    runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }
        .getOrElse {
            when (pkg) {
                "com.android.chrome" -> "Chrome"; "com.google.android.youtube" -> "YouTube"; "com.whatsapp" -> "WhatsApp"
                "com.google.android.apps.maps" -> "Maps"; "com.spotify.music" -> "Spotify"; "com.google.android.gm" -> "Gmail"
                "com.google.android.apps.photos" -> "Photos"; else -> pkg
            }
        }

/** The home screen counts as time on screen but isn't an app people think of; it's left out of the list. */
private fun launcher(context: Context): String? =
    context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName
