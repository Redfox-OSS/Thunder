package dev.redfox.thunder.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Which moment the demo shows. */
enum class DemoScene { Charging, Draining, Full }

/**
 * Debug builds only: scripted readings and a believable week of history, so screenshots for the README and the store
 * show a phone mid-charge, mid-day and full. Start it with
 * `adb shell am start -n dev.redfox.thunder/.MainActivity --es demo charging|draining|full`.
 * It replaces the saved history on the device it runs on.
 */
class Demo(val scene: DemoScene) {
    val designMah = 6000
    private val rnd = Random(7)
    private val now get() = System.currentTimeMillis()

    fun reading(): Reading {
        val t = now
        return when (scene) {
            DemoScene.Charging -> Reading(t, 43, ChargeState.Charging, Plug.Ac, jitter(5900, 90), 4012, 34.6f, 2580, 184, 2, "Li-ion", true, chargerW = 25f)
            DemoScene.Draining -> Reading(t, 62, ChargeState.Discharging, Plug.None, -jitter(570, 45), 3875, 36.2f, 3540, 184, 2, "Li-ion", true)
            DemoScene.Full -> Reading(t, 100, ChargeState.Full, Plug.Usb, jitter(4, 3), 4345, 31.8f, 5720, 184, 2, "Li-ion", true)
        }
    }

    fun session(r: Reading): Session = when (scene) {
        DemoScene.Charging -> Session(
            SessionKind.Charge, r.timeMs - 12 * 60_000, 23, mah = 1150f, minMa = 4210, maxMa = 6240,
            sumMa = 5_750.0 * 360, count = 360, maxTempC = 35.1f, screenOnMs = 4 * 60_000, screenOffMs = 8 * 60_000,
            screenOnMah = 380f, screenOffMah = 770f,
            plug = Plug.Ac.name,
        )
        DemoScene.Draining -> Session(
            SessionKind.Discharge, r.timeMs - (5 * 60 + 53) * 60_000L, 96, mah = 1950f, minMa = -1840, maxMa = -95,
            sumMa = 410.0 * 2000, count = 2000, maxTempC = 38.4f,
            screenOnMs = (108) * 60_000L, screenOffMs = (245) * 60_000L, deepSleepMs = (221) * 60_000L,
            screenOnMah = 1480f, screenOffMah = 470f,
        )
        DemoScene.Full -> Session(
            SessionKind.Charge, r.timeMs - 96 * 60_000, 21, mah = 4519f, minMa = 0, maxMa = 2410,
            sumMa = 1_640.0 * 2800, count = 2800, maxTempC = 37.4f, screenOffMs = 96 * 60_000, deepSleepMs = 0,
            plug = Plug.Usb.name,
        )
    }

    /** Fifteen minutes of readings, one every two seconds. */
    fun trace(endMs: Long): List<Point> = (0 until 450).map { i ->
        val t = endMs - (449 - i) * 2_000L
        val x = i / 449f
        val ma = when (scene) {
            DemoScene.Charging -> if (x < 0.1f) (300 + x * 54_000).roundToInt() else (5850 + 190 * sin(x * 40) + rnd.nextInt(-90, 90)).roundToInt()
            DemoScene.Draining -> -(520 + rnd.nextInt(-50, 50) + if (x in 0.42f..0.5f) 900 else 0 + if (x in 0.7f..0.73f) 400 else 0)
            DemoScene.Full -> rnd.nextInt(-8, 12)
        }
        Point(t, ma, 3900 + (x * 100).roundToInt(), 34f + x, 43)
    }

    private fun jitter(base: Int, spread: Int) = base + rnd.nextInt(-spread, spread)

    /** A week: a charge each night that adds 70–80%, a day of use after it, and a short top-up today. */
    suspend fun seed(db: ThunderDb) {
        db.sessions().clear()
        val zone = ZoneId.systemDefault()
        fun at(daysAgo: Long, h: Int, m: Int) =
            LocalDate.now().minusDays(daysAgo).atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
        val capacities = listOf(5740, 5690, 5760, 5720, 5705)
        for (d in 5L downTo 1L) {
            val cap = capacities[(d - 1).toInt()]
            val from = 17 + (d.toInt() * 3) % 9
            val to = if (d % 2 == 0L) 100 else 96
            val added = cap * (to - from) / 100f
            db.sessions().insert(
                SessionEntity(
                    kind = SessionKind.Charge, startMs = at(d, 23, 4), endMs = at(d - 1, 0, 31), startLevel = from, endLevel = to,
                    mah = added, avgMa = 1760, peakMa = 2410, maxTempC = 37.2f, capacityMah = cap, plug = Plug.Ac.name,
                )
            )
            db.sessions().insert(
                SessionEntity(
                    kind = SessionKind.Discharge, startMs = at(d, 8, 12), endMs = at(d, 23, 4), startLevel = 98, endLevel = from,
                    mah = cap * (98 - from) / 100f, avgMa = 395, peakMa = 2210, maxTempC = 39.1f,
                    screenOnMs = (230 + d * 11) * 60_000, screenOffMs = (640 - d * 11) * 60_000, deepSleepMs = (560 - d * 9) * 60_000,
                    screenOnMah = 2900f + d * 40, screenOffMah = 1200f - d * 40,
                )
            )
        }
        val today = LocalDate.now().toString()
        db.usage().upsert(
            listOf(
                AppUsageEntity(today, "com.android.chrome", 65 * 60_000L, 412f),
                AppUsageEntity(today, "com.google.android.youtube", 48 * 60_000L, 388f),
                AppUsageEntity(today, "com.whatsapp", 37 * 60_000L, 201f),
                AppUsageEntity(today, "com.google.android.apps.maps", 22 * 60_000L, 176f),
                AppUsageEntity(today, "com.spotify.music", 18 * 60_000L, 94f),
                AppUsageEntity(today, "com.google.android.gm", 14 * 60_000L, 61f),
                AppUsageEntity(today, "com.google.android.apps.photos", 9 * 60_000L, 38f),
            )
        )
    }
}
