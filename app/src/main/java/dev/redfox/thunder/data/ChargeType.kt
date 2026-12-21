package dev.redfox.thunder.data

import android.os.Build
import kotlin.math.roundToInt

/** How fast a charge is, in words people know: the phone maker's own name when it's that fast, or a plain one. */
data class ChargeType(
    /** "SUPERVOOC", "Super fast charging", "Slow charging"… */
    val name: String,
    val tier: Tier,
    /** One plain sentence on what that means. */
    val note: String,
    /** The power it was judged on, as the battery sees it. */
    val watts: Float = 0f,
    /** What the charger said it can supply, when that's what the judgement rests on. */
    val chargerW: Float? = null,
) {
    /** Where the name comes from, in a few words. */
    val basis: String
        get() = chargerW?.let { "Charger offers ${it.roundToInt()}\u00A0W" } ?: "Best ${"%.1f".format(watts)}\u00A0W into the battery"

    enum class Tier { Slow, Standard, Fast, Brand }
}

/**
 * Names a charge from the power the battery actually takes, measured at its best stretch (so the slow-down past 80%
 * doesn't demote a fast charge).
 *
 * A phone can't see which charger is plugged in, but each maker's own fast charging (SUPERVOOC, HyperCharge,
 * FlashCharge, TurboPower, Samsung's super fast charging) only reaches its speed with that maker's charger and cable
 * talking its protocol. So a battery taking that much power means the official setup is doing its job. Thresholds sit
 * well under each rating, because the battery takes less than the charger's label: some goes to the phone itself and
 * some is lost as heat.
 */
object ChargeTypes {
    /** What the charger supplies that never reaches the battery: the phone running, and heat. */
    const val ChargerToBattery = 0.75f

    /**
     * The charge right now, or null when it isn't charging. Uses the strongest of the best minute so far, the last two
     * minutes, and the charger's own negotiated power scaled to what a battery would see.
     */
    fun of(live: Live, maker: String = Build.MANUFACTURER, brand: String = Build.BRAND): ChargeType? {
        val r = live.reading
        if (!r.plugged || r.state == ChargeState.Full || live.recentMa <= 0) return null
        val now = live.recentMa * r.voltageMv / 1_000_000f
        val charger = (r.chargerW ?: 0f) * ChargerToBattery
        val measured = maxOf(now, live.session.peakW)
        val best = maxOf(measured, charger)
        return classify(best, r.plug, maker, brand).copy(watts = measured, chargerW = r.chargerW?.takeIf { charger > measured })
    }

    fun classify(peakW: Float, plug: Plug, maker: String = Build.MANUFACTURER, brand: String = Build.BRAND): ChargeType {
        val who = "$maker $brand".lowercase()
        val m = maker.replaceFirstChar { it.uppercase() }
        fun own(name: String) = ChargeType(
            name, ChargeType.Tier.Brand,
            "$m's own fast charging, which only reaches this speed with the official charger and cable.",
        )
        if (plug == Plug.Wireless) {
            return when {
                ("oppo" in who || "oneplus" in who || "realme" in who) && peakW >= 20f -> own("AIRVOOC")
                ("xiaomi" in who || "redmi" in who || "poco" in who) && peakW >= 20f -> own("Wireless HyperCharge")
                peakW >= 7.5f -> ChargeType("Fast wireless charging", ChargeType.Tier.Fast, "A fast wireless pad. Cables still charge faster and cooler.")
                else -> ChargeType("Wireless charging", ChargeType.Tier.Standard, "A standard wireless pad.")
            }
        }
        val branded = when {
            "oneplus" in who || "oppo" in who || "realme" in who -> when {
                peakW >= 35f -> own("SUPERVOOC")
                peakW >= 15f -> own("VOOC")
                else -> null
            }
            "xiaomi" in who || "redmi" in who || "poco" in who -> if (peakW >= 40f) own("HyperCharge") else null
            "vivo" in who || "iqoo" in who -> if (peakW >= 25f) own("FlashCharge") else null
            "motorola" in who || "moto" in who -> if (peakW >= 15f) own("TurboPower") else null
            "samsung" in who -> when {
                peakW >= 30f -> ChargeType("Super fast charging 2.0", ChargeType.Tier.Brand, "Samsung's 45 W charging. It needs a 45 W PPS charger and a 5 A cable.")
                peakW >= 16f -> ChargeType("Super fast charging", ChargeType.Tier.Brand, "Samsung's 25 W charging. It needs a PPS charger, like Samsung's own.")
                peakW >= 10f -> ChargeType("Fast charging", ChargeType.Tier.Fast, "Samsung's adaptive fast charging, about 15 W.")
                else -> null
            }
            else -> null
        }
        if (branded != null) return branded
        return when {
            peakW >= 15f -> ChargeType("Fast charging", ChargeType.Tier.Fast, "A fast charger doing its job.")
            peakW >= 7.5f -> ChargeType("Standard charging", ChargeType.Tier.Standard, "A regular charger. A fast one would fill it sooner.")
            plug == Plug.Usb && peakW < 4.5f -> ChargeType("Slow charging", ChargeType.Tier.Slow, "Probably a computer's USB port or an old charger. A wall charger would be much faster.")
            else -> ChargeType("Slow charging", ChargeType.Tier.Slow, "An old or weak charger, or a thin cable. A newer one would be much faster.")
        }
    }
}
