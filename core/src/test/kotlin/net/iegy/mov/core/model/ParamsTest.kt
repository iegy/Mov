package net.iegy.mov.core.model

import kotlin.test.*

class ParamsTest {
    @Test fun defaultsAreBalanced() { val p = Params(); assertEquals(Quality.Balanced, p.quality); assertTrue(p.normalize) }
    @Test fun presetsMapToSteps() {
        assertEquals(16, Params().withQuality(Quality.Fast).numStep)
        assertEquals(64, Params().withQuality(Quality.Best).numStep)
        assertNull(Params(numStep = 20).quality)
    }
    @Test fun clampsToUiRanges() {
        val c = Params(numStep = 200, guidance = 9.0, speed = 0.1).clamped()
        assertEquals(64, c.numStep); assertEquals(4.0, c.guidance); assertEquals(0.6, c.speed)
        assertEquals(1.7 .coerceAtMost(1.6), Params(speed = 1.7).clamped().speed)
    }
}
