package net.iegy.mov.core.bench

import org.json.JSONObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BenchTest {
    @Test fun rtfIsComputeOverAudioSeconds() {
        // 147 target tokens at 25 Hz = 5.88 s of audio; 16 steps of 1000 ms each = 16 s of compute
        assertEquals(16.0 / 5.88, rtf(steps = 16, stepMs = 1000.0), 1e-9)
    }

    @Test fun jsonContainsEveryResultField() {
        val r = BenchResult("nb8", 6, 422, 147, condMs = 900.0, uncondMs = 300.0, stepMs = 1200.0, rtf16 = 3.3, rtf32 = 6.5, peakRssMb = 1234, loadMs = 800)
        val o = JSONObject(listOf(r).toJson("TestDevice"))
        assertEquals("TestDevice", o.getString("device"))
        val row = o.getJSONArray("results").getJSONObject(0)
        for (k in listOf("variant", "threads", "condLen", "uncondLen", "condMs", "uncondMs", "stepMs", "rtf16", "rtf32", "peakRssMb", "loadMs"))
            assertTrue(row.has(k), "missing $k")
        assertEquals("nb8", row.getString("variant"))
    }

    @Test fun runnerMeasuresRealModelsWhenAvailable() {
        val dir = File(System.getenv("MOV_BENCH_MODELS") ?: return) // skipped unless pointed at nb8 halves
        val res = BenchRunner(dir) { }.run(listOf(BenchConfig("nb8", threads = 2, condLen = 128)), warmup = 0, reps = 1)
        assertEquals(1, res.size)
        assertTrue(res[0].condMs > 0 && res[0].uncondMs > 0 && res[0].rtf16 > 0 && res[0].peakRssMb > 0)
    }
}
