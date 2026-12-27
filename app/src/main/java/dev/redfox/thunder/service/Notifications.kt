package dev.redfox.thunder.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import dev.redfox.thunder.MainActivity
import dev.redfox.thunder.R
import dev.redfox.thunder.data.ChargeState
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.Settings
import dev.redfox.thunder.data.StatusMetric
import kotlin.math.abs
import kotlin.math.roundToInt

object Notifications {
    const val Live = "live"
    const val Alerts = "alerts"
    const val LiveId = 1

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(Live, "Live battery", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The always-on notification that keeps readings coming and shows a number in the status bar"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(Alerts, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Charge level, temperature and Bluetooth battery alarms"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build(),
                )
                enableVibration(true)
            }
        )
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun live(context: Context, live: Live?, settings: Settings): Notification {
        val b = Notification.Builder(context, Live)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open(context))
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "Stop monitoring", MonitorService.stopIntent(context)).build())
        if (live == null) {
            return b.setSmallIcon(R.drawable.ic_stat_thunder).setContentTitle("Reading the battery").build()
        }
        val r = live.reading
        val (t, tu) = Fmt.temp(r.tempC, settings.tempUnit)
        val title = when {
            r.state == ChargeState.Full -> "${r.level}% · full"
            r.plugged -> "${r.level}% · charging ${Fmt.int(abs(r.currentMa))} mA · ${Fmt.oneDecimal(abs(r.powerW))} W"
            else -> "${r.level}% · using ${Fmt.int(abs(r.currentMa))} mA · ${Fmt.oneDecimal(abs(r.powerW))} W"
        }
        val eta = live.etaMs?.let { if (r.plugged) "Full in ${Fmt.duration(it)}" else "About ${Fmt.duration(it)} left" }
        val text = listOfNotNull(eta, "$t $tu", "${Fmt.volts(r.voltageMv)} V").joinToString(" · ")
        val icon = when (settings.statusMetric) {
            StatusMetric.Off -> Icon.createWithResource(context, R.drawable.ic_stat_thunder)
            StatusMetric.Level -> textIcon("${r.level}", "%")
            StatusMetric.Temperature -> textIcon("${r.tempC.roundToInt()}", "°")
            StatusMetric.Current -> textIcon(Fmt.int(abs(r.currentMa)).replace(",", ""), "mA")
            StatusMetric.Power -> textIcon(Fmt.oneDecimal(abs(r.powerW)), "W")
        }
        return b.setSmallIcon(icon).setContentTitle(title).setContentText(text).build()
    }

    /** The status bar can only show a monochrome icon, so the live number is drawn into one: value over unit. */
    private fun textIcon(value: String, unit: String): Icon {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        p.textSize = 62f
        while (p.measureText(value) > size - 2 && p.textSize > 30f) p.textSize -= 2f
        c.drawText(value, size / 2f, 60f, p)
        p.textSize = 34f
        c.drawText(unit, size / 2f, 94f, p)
        return Icon.createWithBitmap(bmp)
    }

    fun alert(context: Context, id: Int, title: String, text: String) {
        val n = Notification.Builder(context, Alerts)
            .setSmallIcon(R.drawable.ic_stat_thunder)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(open(context))
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}
