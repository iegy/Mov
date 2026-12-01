package net.iegy.mov.core.audio

import kotlin.test.*

class WavTest {
    @Test fun roundTrip() {
        val s = shortArrayOf(0, 1000, -1000, 32767)
        val p = parseWav(toWav16(s, 24000))
        assertEquals(24000, p.sampleRate); assertContentEquals(s, p.samples)
    }
    @Test fun peaksLengthAndRange() {
        val s = ShortArray(24000) { ((it % 100) * 300 - 15000).toShort() }
        val pk = peaks(Pcm(24000, s), 50)
        assertEquals(50, pk.size); assertTrue(pk.all { it in 0f..1f }); assertTrue(pk.max() > 0.3f)
        assertEquals(1.0, Pcm(24000, s).seconds)
    }
    @Test fun rejectsNonWav() { assertFailsWith<IllegalArgumentException> { parseWav(ByteArray(100)) } }
    @Test fun emptyPeaks() = assertTrue(peaks(Pcm(24000, ShortArray(0)), 10).all { it == 0f })
}
