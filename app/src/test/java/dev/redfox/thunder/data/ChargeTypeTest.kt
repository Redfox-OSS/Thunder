package dev.redfox.thunder.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ChargeTypeTest {
    private fun name(w: Float, maker: String, brand: String = maker, plug: Plug = Plug.Ac) =
        ChargeTypes.classify(w, plug, maker, brand).name

    @Test fun brandNamesNeedTheirSpeed() {
        assertEquals("SUPERVOOC", name(55f, "OnePlus"))
        assertEquals("VOOC", name(20f, "OPPO"))
        assertEquals("HyperCharge", name(60f, "Xiaomi", "Redmi"))
        assertEquals("FlashCharge", name(40f, "vivo", "iQOO"))
        assertEquals("TurboPower", name(22f, "motorola"))
    }

    @Test fun samsungTiers() {
        assertEquals("Super fast charging 2.0", name(34f, "samsung"))
        assertEquals("Super fast charging", name(19f, "samsung"))
        assertEquals("Fast charging", name(11f, "samsung"))
        assertEquals("Slow charging", name(5f, "samsung"))
    }

    @Test fun aBrandOnAWeakChargerGetsAPlainName() {
        assertEquals("Standard charging", name(9f, "OnePlus"))
        assertEquals("Fast charging", name(20f, "Xiaomi"))
        assertEquals("Fast charging", name(20f, "Google"))
        assertEquals("Slow charging", name(2.5f, "Google", plug = Plug.Usb))
    }

    @Test fun wireless() {
        assertEquals("AIRVOOC", name(30f, "OnePlus", plug = Plug.Wireless))
        assertEquals("Fast wireless charging", name(10f, "samsung", plug = Plug.Wireless))
        assertEquals("Wireless charging", name(4f, "Google", plug = Plug.Wireless))
    }
}
