package dev.redfox.thunder.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A point on the live graphs. */
data class Point(val timeMs: Long, val currentMa: Int, val voltageMv: Int, val tempC: Float, val level: Int)

/** The session in progress, whichever way the energy is flowing. */
data class Session(
    val kind: SessionKind,
    val startMs: Long,
    val startLevel: Int,
    val mah: Float = 0f,
    val minMa: Int = Int.MAX_VALUE,
    val maxMa: Int = 0,
    val sumMa: Double = 0.0,
    val count: Int = 0,
    val maxTempC: Float = 0f,
    val screenOnMs: Long = 0,
    val screenOffMs: Long = 0,
    val deepSleepMs: Long = 0,
    val screenOnMah: Float = 0f,
    val screenOffMah: Float = 0f,
    val plug: String = "",
    /** Charging: the most power the battery took, averaged over a minute so one spike doesn't count. */
    val peakW: Float = 0f,
) {
    val avgMa: Int get() = if (count == 0) 0 else (sumMa / count).roundToInt()
}

data class Live(
    val reading: Reading,
    val designMah: Int,
    /** Best guess at what a full battery holds today: measured sessions, else the fuel gauge, else the design. */
    val capacityMah: Int,
    val capacitySource: CapacitySource,
    val session: Session,
    val trace: List<Point>,
    /** Time to full (charging) or to empty (draining), if there's enough to judge. */
    val etaMs: Long?,
    /** Charging: when it reaches the charge alarm's target. */
    val etaTargetMs: Long?,
    /** Average current over the last two minutes, signed like [Reading.currentMa]. */
    val recentMa: Int,
)

enum class CapacitySource { Sessions, Gauge, Design }

class Monitor(
    private val context: Context,
    private val reader: BatteryReader,
    private val store: SettingsStore,
    private val db: ThunderDb,
    private val scope: CoroutineScope,
) {
    val settings: StateFlow<Settings> = store.settings.stateIn(scope, SharingStarted.Eagerly, Settings())

    private val _live = MutableStateFlow<Live?>(null)
    val live: StateFlow<Live?> = _live.asStateFlow()

    private val measured = db.sessions().measured().stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("monitor", Context.MODE_PRIVATE)
    private val trace = ArrayDeque<Point>()
    private var session: Session? = null
    private var last: Reading? = null
    private var lastElapsed = 0L
    private var lastUptime = 0L
    private var lastSampleSaved = 0L
    private var lastFlush = 0L

    // Per-app accounting for today.
    private var usageDay = ""
    private val usage = HashMap<String, Pair<Long, Float>>()
    private var foreground: String? = null
    private var lastEventsAt = 0L

    var onReading: ((Live, Reading?) -> Unit)? = null

    val designMah: Int get() = demo?.designMah ?: settings.value.designOverrideMah.takeIf { it > 0 } ?: reader.reportedDesignMah

    /** Debug builds only: scripted readings for screenshots (see [Demo]). */
    @Volatile var demo: Demo? = null
        private set

    suspend fun startDemo(scene: DemoScene) {
        val d = Demo(scene)
        d.seed(db)
        demo = d
        tick()
    }

    /** Takes one reading, folds it into the session and the per-app totals, and publishes it. */
    suspend fun tick() = lock.withLock {
        demo?.let { d ->
            val r = d.reading()
            session = d.session(r)
            trace.clear()
            trace.addAll(d.trace(r.timeMs))
            last = r
            _live.value = build(r)
            return@withLock
        }
        val s = settings.value
        val (r, learned) = reader.read(s)
        if (learned.micro != s.detectedMicro || learned.inverted != s.detectedInverted) {
            scope.launch { store.update { it.copy(detectedMicro = learned.micro, detectedInverted = learned.inverted) } }
        }
        val elapsed = SystemClock.elapsedRealtime()
        val uptime = SystemClock.uptimeMillis()
        val prev = last
        val kind = if (r.plugged) SessionKind.Charge else SessionKind.Discharge

        if (session == null) session = restore(kind, r) ?: Session(kind, r.timeMs, r.level, plug = r.plug.name)
        if (session!!.kind != kind) {
            close(session!!, prev ?: r)
            session = Session(kind, r.timeMs, r.level, plug = r.plug.name)
        }

        if (prev != null) {
            val dt = (r.timeMs - prev.timeMs).coerceAtLeast(0)
            // The fuel gauge's counter is exact across sleep; integrating current is the fallback.
            val counterDelta = if (r.chargeMah != null && prev.chargeMah != null) (r.chargeMah - prev.chargeMah).toFloat() else null
            val integrated = (prev.currentMa + r.currentMa) / 2f * dt / 3_600_000f
            val delta = if (counterDelta != null && dt > 20_000) counterDelta else integrated
            val amount = if (kind == SessionKind.Charge) max(0f, delta) else max(0f, -delta)
            val dElapsed = elapsed - lastElapsed
            val sleep = if (!prev.screenOn) (dElapsed - (uptime - lastUptime)).coerceAtLeast(0) else 0
            val cur = session!!
            val absMa = abs(r.currentMa)
            session = cur.copy(
                mah = cur.mah + amount,
                minMa = min(cur.minMa, r.currentMa),
                maxMa = max(cur.maxMa, r.currentMa),
                sumMa = cur.sumMa + absMa,
                count = cur.count + 1,
                maxTempC = max(cur.maxTempC, r.tempC),
                screenOnMs = cur.screenOnMs + if (prev.screenOn) dt else 0,
                screenOffMs = cur.screenOffMs + if (!prev.screenOn) dt else 0,
                deepSleepMs = cur.deepSleepMs + sleep,
                screenOnMah = cur.screenOnMah + if (prev.screenOn) amount else 0f,
                screenOffMah = cur.screenOffMah + if (!prev.screenOn) amount else 0f,
            )
            if (prev.screenOn && kind == SessionKind.Discharge) attribute(dt, amount)
        }

        trace.addLast(Point(r.timeMs, r.currentMa, r.voltageMv, r.tempC, r.level))
        while (trace.isNotEmpty() && trace.first().timeMs < r.timeMs - TraceWindowMs) trace.removeFirst()

        last = r
        lastElapsed = elapsed
        lastUptime = uptime

        val live = build(r)
        _live.value = live
        onReading?.invoke(live, prev)

        val sampleGap = if (r.screenOn) 30_000 else 0
        if (r.timeMs - lastSampleSaved >= sampleGap) {
            lastSampleSaved = r.timeMs
            db.samples().insert(SampleEntity(r.timeMs, r.level, r.currentMa, r.voltageMv, r.tempC, r.screenOn))
        }
        if (r.timeMs - lastFlush >= 60_000) {
            lastFlush = r.timeMs
            flush()
        }
    }

    private fun build(r: Reading): Live {
        val design = designMah
        val sessions = measured.value.take(5).mapNotNull { it.capacityMah }
        val gauge = r.chargeMah?.takeIf { r.level >= 50 }?.let { it * 100 / r.level }
        val (capacity, source) = when {
            sessions.isNotEmpty() -> sessions.average().roundToInt() to CapacitySource.Sessions
            gauge != null && design > 0 && gauge in (design / 2)..(design * 13 / 10) -> gauge to CapacitySource.Gauge
            gauge != null && design == 0 -> gauge to CapacitySource.Gauge
            else -> design to CapacitySource.Design
        }
        val recent = trace.filter { it.timeMs >= r.timeMs - 120_000 }
        val recentMa = if (recent.isEmpty()) r.currentMa else recent.map { it.currentMa }.average().roundToInt()
        val minute = recent.filter { it.timeMs >= r.timeMs - 60_000 }
        if (session!!.kind == SessionKind.Charge && minute.size >= 5 && r.timeMs - minute.first().timeMs >= 30_000) {
            val w = minute.map { it.currentMa.toFloat() * it.voltageMv / 1_000_000f }.average().toFloat()
            if (w > session!!.peakW) session = session!!.copy(peakW = w)
        }
        val s = session!!
        val elapsedH = (r.timeMs - s.startMs) / 3_600_000f
        var eta: Long? = null
        var etaTarget: Long? = null
        if (capacity > 0) {
            if (r.plugged && r.state != ChargeState.Full && recentMa > 30) {
                eta = chargeEta(r.level, 100, capacity, recentMa)
                val target = settings.value.chargeTarget
                if (r.level < target) etaTarget = chargeEta(r.level, target, capacity, recentMa)
            } else if (!r.plugged) {
                // Since unplugged once there's enough of it; the last two minutes before that.
                val rate = if (elapsedH > 0.25f && s.mah > 5f) s.mah / elapsedH else abs(min(recentMa, -1)).toFloat()
                if (rate > 5f) eta = (r.level / 100f * capacity / rate * 3_600_000).toLong()
            }
        }
        return Live(r, design, capacity, source, s, trace.toList(), eta, etaTarget, recentMa)
    }

    /** Charging slows past 80%, so the stretch above it is counted at about two thirds of the current. */
    private fun chargeEta(from: Int, to: Int, capacity: Int, ma: Int): Long {
        val fast = (min(to, 80) - from).coerceAtLeast(0)
        val slow = (to - max(from, 80)).coerceAtLeast(0)
        val hours = (fast + slow * 1.5f) / 100f * capacity / ma
        return (hours * 3_600_000).toLong()
    }

    private suspend fun close(s: Session, end: Reading) {
        if (end.timeMs - s.startMs < 60_000) return
        val gain = end.level - s.startLevel
        val capacity = if (s.kind == SessionKind.Charge && gain >= 60 && s.mah > 0) (s.mah / gain * 100).roundToInt() else null
        db.sessions().insert(
            SessionEntity(
                kind = s.kind, startMs = s.startMs, endMs = end.timeMs, startLevel = s.startLevel, endLevel = end.level,
                mah = s.mah, avgMa = s.avgMa, peakMa = if (s.kind == SessionKind.Charge) s.maxMa else -s.minMa,
                maxTempC = s.maxTempC, screenOnMs = s.screenOnMs, screenOffMs = s.screenOffMs, deepSleepMs = s.deepSleepMs,
                screenOnMah = s.screenOnMah, screenOffMah = s.screenOffMah, capacityMah = capacity, plug = s.plug,
            )
        )
        prefs.edit().remove("session").apply()
    }

    /** Picks the session up again after the process was killed, if it still matches the plug state. */
    private fun restore(kind: SessionKind, r: Reading): Session? = runCatching {
        val j = JSONObject(prefs.getString("session", null) ?: return null)
        if (j.getString("kind") != kind.name) return null
        if (r.timeMs - j.getLong("savedMs") > 6 * 3_600_000L) return null
        Session(
            kind = kind, startMs = j.getLong("startMs"), startLevel = j.getInt("startLevel"),
            mah = j.getDouble("mah").toFloat(), minMa = j.getInt("minMa"), maxMa = j.getInt("maxMa"),
            sumMa = j.getDouble("sumMa"), count = j.getInt("count"), maxTempC = j.getDouble("maxTempC").toFloat(),
            screenOnMs = j.getLong("screenOnMs"), screenOffMs = j.getLong("screenOffMs"), deepSleepMs = j.getLong("deepSleepMs"),
            screenOnMah = j.getDouble("screenOnMah").toFloat(), screenOffMah = j.getDouble("screenOffMah").toFloat(),
            plug = j.optString("plug"), peakW = j.optDouble("peakW", 0.0).toFloat(),
        )
    }.getOrNull()

    private suspend fun flush() {
        session?.let { s ->
            val j = JSONObject()
                .put("kind", s.kind.name).put("startMs", s.startMs).put("startLevel", s.startLevel)
                .put("mah", s.mah.toDouble()).put("minMa", s.minMa).put("maxMa", s.maxMa).put("sumMa", s.sumMa)
                .put("count", s.count).put("maxTempC", s.maxTempC.toDouble()).put("screenOnMs", s.screenOnMs)
                .put("screenOffMs", s.screenOffMs).put("deepSleepMs", s.deepSleepMs)
                .put("screenOnMah", s.screenOnMah.toDouble()).put("screenOffMah", s.screenOffMah.toDouble())
                .put("plug", s.plug).put("peakW", s.peakW.toDouble()).put("savedMs", System.currentTimeMillis())
            prefs.edit().putString("session", j.toString()).apply()
        }
        if (usage.isNotEmpty()) {
            db.usage().upsert(usage.map { (pkg, v) -> AppUsageEntity(usageDay, pkg, v.first, v.second) })
        }
        val now = System.currentTimeMillis()
        db.samples().prune(now - 7 * 86_400_000L)
        db.usage().prune(LocalDate.now().minusDays(30).toString())
    }

    private suspend fun attribute(dt: Long, mah: Float) {
        if (!hasUsageAccess(context)) return
        val today = LocalDate.now().toString()
        if (today != usageDay) {
            if (usage.isNotEmpty()) db.usage().upsert(usage.map { (pkg, v) -> AppUsageEntity(usageDay, pkg, v.first, v.second) })
            usage.clear()
            usageDay = today
            db.usage().dayOnce(today).forEach { usage[it.pkg] = it.foregroundMs to it.mah }
        }
        updateForeground()
        val pkg = foreground ?: return
        val old = usage[pkg] ?: (0L to 0f)
        usage[pkg] = (old.first + dt) to (old.second + mah)
    }

    private fun updateForeground() {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val from = if (lastEventsAt == 0L) now - 60_000 else lastEventsAt
        val events = usm.queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) foreground = e.packageName
        }
        lastEventsAt = now
    }

    /** Saves the session now; called when the service stops. */
    suspend fun save() = lock.withLock { flush() }

    suspend fun clearHistory() {
        db.sessions().clear()
    }

    companion object {
        const val TraceWindowMs = 15 * 60_000L
    }
}

fun hasUsageAccess(context: Context): Boolean {
    val ops = context.getSystemService(AppOpsManager::class.java)
    return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
        AppOpsManager.MODE_ALLOWED
}

