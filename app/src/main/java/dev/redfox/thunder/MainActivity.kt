package dev.redfox.thunder

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.rememberHazeState
import dev.redfox.bedrock.effects.LocalHazeState
import dev.redfox.bedrock.motion.BrTransitions
import dev.redfox.bedrock.navigation.BrNavBar
import dev.redfox.bedrock.navigation.BrNavItem
import dev.redfox.bedrock.navigation.rememberCompactNavState
import dev.redfox.bedrock.theme.BedrockAccent
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.thunder.service.MonitorService
import kotlinx.coroutines.launch
import dev.redfox.thunder.ui.charging.ChargingScreen
import dev.redfox.thunder.ui.health.HealthScreen
import dev.redfox.thunder.ui.history.HistoryScreen
import dev.redfox.thunder.ui.now.GraphSheet
import dev.redfox.thunder.ui.now.Metric
import dev.redfox.thunder.ui.now.NowActions
import dev.redfox.thunder.ui.now.NowScreen
import dev.redfox.thunder.ui.settings.AlarmsPage
import dev.redfox.thunder.ui.settings.DevicesPage
import dev.redfox.thunder.ui.settings.SettingsPage
import dev.redfox.thunder.ui.usage.UsageScreen

private val Tabs = listOf(
    BrNavItem(R.drawable.ic_nav_now, "Now"),
    BrNavItem(R.drawable.ic_nav_charging, "Charging"),
    BrNavItem(R.drawable.ic_nav_usage, "Usage"),
    BrNavItem(R.drawable.ic_nav_health, "Health"),
    BrNavItem(R.drawable.ic_nav_history, "History"),
)

/** Pages that open over the tabs. */
enum class Page { None, Settings, Alarms, Devices }

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { MonitorService.start(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        // Always dark, so the bar icons stay light even when the phone is in light mode.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        val app = app
        startDemo(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            BedrockTheme(accent = BedrockAccent.Moss) {
                val haze = rememberHazeState()
                val live by app.monitor.live.collectAsStateWithLifecycle()
                val settings by app.monitor.settings.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var page by rememberSaveable { mutableStateOf(Page.None) }
                var graph by rememberSaveable { mutableStateOf<Metric?>(null) }
                val compact = rememberCompactNavState(resetKey = tab to page)
                val openSettings = { page = Page.Settings }

                CompositionLocalProvider(LocalHazeState provides haze) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(BedrockTheme.colors.background)
                            .nestedScroll(compact.connection),
                    ) {
                        AnimatedContent(
                            targetState = page,
                            transitionSpec = { if (targetState.ordinal > initialState.ordinal) BrTransitions.push() else BrTransitions.pop() },
                            label = "page",
                        ) { p ->
                            when (p) {
                                Page.None -> AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = { BrTransitions.tab(forward = targetState > initialState) },
                                    label = "tab",
                                ) { t ->
                                    when (t) {
                                        0 -> NowScreen(live, settings, NowActions(
                                            onSettings = openSettings,
                                            onGraph = { graph = it },
                                            onAlarms = { page = Page.Alarms },
                                            onDevices = { page = Page.Devices },
                                        ))
                                        1 -> ChargingScreen(live, settings, onSettings = openSettings, onGraph = { graph = it })
                                        2 -> UsageScreen(live, onSettings = openSettings)
                                        3 -> HealthScreen(live, onSettings = openSettings)
                                        else -> HistoryScreen(live, onSettings = openSettings)
                                    }
                                }
                                Page.Settings -> {
                                    BackHandler { page = Page.None }
                                    SettingsPage(
                                        settings,
                                        onBack = { page = Page.None },
                                        onAlarms = { page = Page.Alarms },
                                        onDevices = { page = Page.Devices },
                                    )
                                }
                                Page.Alarms -> {
                                    BackHandler { page = Page.None }
                                    AlarmsPage(settings, onBack = { page = Page.None })
                                }
                                Page.Devices -> {
                                    BackHandler { page = Page.None }
                                    DevicesPage(settings, onBack = { page = Page.None })
                                }
                            }
                        }
                        if (page == Page.None) {
                            BrNavBar(
                                items = Tabs,
                                selectedIndex = tab,
                                onSelect = { tab = it },
                                modifier = Modifier.align(Alignment.BottomCenter),
                                compact = compact.compact,
                            )
                        }
                        GraphSheet(metric = graph, live = live, settings = settings, onDismiss = { graph = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        startDemo(intent)
    }

    /** Debug builds only: `--es demo charging|draining|full` shows scripted readings for screenshots. */
    private fun startDemo(intent: android.content.Intent?) {
        if (!BuildConfig.DEBUG) return
        val scene = intent?.getStringExtra("demo") ?: return
        val pick = dev.redfox.thunder.data.DemoScene.entries.firstOrNull { it.name.equals(scene, ignoreCase = true) } ?: return
        app.scope.launch { app.monitor.startDemo(pick) }
    }

    override fun onStart() {
        super.onStart()
        app.visible = true
        MonitorService.start(this)
    }

    override fun onStop() {
        app.visible = false
        super.onStop()
    }
}
