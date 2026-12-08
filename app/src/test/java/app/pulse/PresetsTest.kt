package app.pulse

import app.pulse.data.Presets
import org.junit.Assert.*
import org.junit.Test

class PresetsTest {
    @Test fun everyPresetHasFivePointsWithinRange() {
        for ((name, c) in Presets.all) {
            assertEquals(name, 5, c.size)
            assertTrue(name, c.all { it in -12f..12f })
        }
        assertTrue(Presets.all.getValue("Normal").all { it == 0f })
    }

    @Test fun resampleKeepsEndpointsAndLength() {
        val src = listOf(-6f, 0f, 6f)
        for (n in listOf(1, 2, 3, 5, 8, 10)) {
            val r = Presets.resample(src, n)
            assertEquals(n, r.size)
            if (n > 1) { assertEquals(-6f, r.first(), 1e-4f); assertEquals(6f, r.last(), 1e-4f) }
        }
        assertEquals(src, Presets.resample(src, 3))
    }

    @Test fun unknownPresetFallsBackToFlat() {
        assertTrue(Presets.curve("nope", 4).all { it == 0f })
    }

    @Test fun bassPresetBoostsLowEnd() {
        val c = Presets.curve("Basses +", 5)
        assertTrue(c[0] > c[4])
    }
}
