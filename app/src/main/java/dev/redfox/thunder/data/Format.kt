package dev.redfox.thunder.data

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Plain, human formatting shared by the app, the notification, the overlay and the widgets. */
object Fmt {
    private val int = NumberFormat.getIntegerInstance(Locale.getDefault())
    private val clock = DateTimeFormatter.ofPattern("HH:mm")
    private val day = DateTimeFormatter.ofPattern("EEE, d MMM")

    fun int(n: Int): String = int.format(n)
    fun int(n: Float): String = int.format(n.roundToInt())

    /** "−570" with a real minus sign, or "1,903". */
    fun signed(n: Int): String = if (n < 0) "\u2212" + int(-n) else int(n)

    fun oneDecimal(f: Float): String = String.format(Locale.getDefault(), "%.1f", f)
    fun signedDecimal(f: Float): String = if (f < 0) "\u2212" + oneDecimal(-f) else oneDecimal(f)

    fun temp(c: Float, unit: TempUnit): Pair<String, String> = when (unit) {
        TempUnit.Celsius -> oneDecimal(c) to "°C"
        TempUnit.Fahrenheit -> oneDecimal(c * 9 / 5 + 32) to "°F"
        TempUnit.Kelvin -> oneDecimal(c + 273.15f) to "K"
    }

    fun volts(mv: Int): String = String.format(Locale.getDefault(), "%.2f", mv / 1000f)

    /** "4 h 31 m", "12 m", "40 s". */
    fun duration(ms: Long): String {
        val totalMin = abs(ms) / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            // Non-breaking spaces: a duration never splits across lines.
            h > 0 -> "$h\u00A0h\u00A0$m\u00A0m"
            totalMin > 0 -> "$m\u00A0m"
            else -> "${abs(ms) / 1000}\u00A0s"
        }
    }

    /** Same as [duration]; kept so tight spots read the same as everywhere else. */
    fun short(ms: Long): String = duration(ms)

    fun clock(ms: Long): String = clock.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    fun day(ms: Long): String = day.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
}
