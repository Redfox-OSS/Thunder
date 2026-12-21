package dev.redfox.thunder.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormatTest {
    init { Locale.setDefault(Locale.US) }

    @Test fun `durations read the same everywhere`() {
        assertEquals("40\u00A0s", Fmt.duration(40_000))
        assertEquals("12\u00A0m", Fmt.duration(12 * 60_000L))
        assertEquals("4\u00A0h\u00A031\u00A0m", Fmt.duration((4 * 60 + 31) * 60_000L))
        assertEquals(Fmt.duration(7_380_000), Fmt.short(7_380_000))
    }

    @Test fun `negative currents use a real minus sign`() {
        assertEquals("\u2212570", Fmt.signed(-570))
        assertEquals("1,903", Fmt.signed(1903))
    }

    @Test fun `temperatures convert between units`() {
        assertEquals("36.2" to "°C", Fmt.temp(36.2f, TempUnit.Celsius))
        assertEquals("97.2" to "°F", Fmt.temp(36.2f, TempUnit.Fahrenheit))
        assertEquals("309.4" to "K", Fmt.temp(36.25f, TempUnit.Kelvin))
    }

    @Test fun `volts keep two decimals`() {
        assertEquals("3.88", Fmt.volts(3875))
    }
}
