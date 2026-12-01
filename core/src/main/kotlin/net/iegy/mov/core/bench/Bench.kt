package net.iegy.mov.core.bench

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.util.Random

const val FRAME_RATE = 25          // audio tokens per second (24 kHz / 960 hop)
const val TARGET_TOKENS = 147      // target positions of the reference sentence (~5.9 s)
const val HIDDEN = 1024

/** Compute seconds divided by audio seconds for [steps] generation steps (lower is faster). */
fun rtf(steps: Int, stepMs: Double, targetTokens: Int = TARGET_TOKENS): Double =
    steps * stepMs / 1000.0 / (targetTokens.toDouble() / FRAME_RATE)

data class BenchConfig(val variant: String, val threads: Int, val condLen: Int)

data class BenchResult(
    val variant: String, val threads: Int, val condLen: Int, val uncondLen: Int,
    val condMs: Double, val uncondMs: Double, val stepMs: Double,
    val rtf16: Double, val rtf32: Double, val peakRssMb: Long, val loadMs: Long,
)

fun List<BenchResult>.toJson(device: String): String {
    val rows = JSONArray()
    for (r in this) rows.put(JSONObject().apply {
        put("variant", r.variant); put("threads", r.threads); put("condLen", r.condLen); put("uncondLen", r.uncondLen)
        put("condMs", r.condMs); put("uncondMs", r.uncondMs); put("stepMs", r.stepMs)
        put("rtf16", r.rtf16); put("rtf32", r.rtf32); put("peakRssMb", r.peakRssMb); put("loadMs", r.loadMs)
    })
    return JSONObject().put("device", device).put("results", rows).toString(1)
}

/** Times one diffusion step (conditional + unconditional pass through coreA→coreB) with random inputs of the real shapes. */
class BenchRunner(private val modelDir: File, private val log: (String) -> Unit) {
    private val env = OrtEnvironment.getEnvironment()
    private val rnd = Random(1)

    fun run(configs: List<BenchConfig>, warmup: Int = 1, reps: Int = 3): List<BenchResult> = configs.map { c ->
        log("load ${c.variant} threads=${c.threads} condLen=${c.condLen}")
        val t0 = System.nanoTime()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(c.threads)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val a = env.createSession(File(modelDir, "coreA_${c.variant}.onnx").path, opts)
        val b = env.createSession(File(modelDir, "coreB_${c.variant}.onnx").path, opts)
        val loadMs = (System.nanoTime() - t0) / 1_000_000
        val cond = input(c.condLen); val uncond = input(TARGET_TOKENS)
        try {
            repeat(warmup) { pass(a, b, cond, c.condLen); pass(a, b, uncond, TARGET_TOKENS) }
            val condT = DoubleArray(reps) { time { pass(a, b, cond, c.condLen) } }
            val uncondT = DoubleArray(reps) { time { pass(a, b, uncond, TARGET_TOKENS) } }
            val condMs = median(condT); val uncondMs = median(uncondT); val step = condMs + uncondMs
            BenchResult(c.variant, c.threads, c.condLen, TARGET_TOKENS, condMs, uncondMs, step,
                rtf(16, step), rtf(32, step), peakRssMb(), loadMs).also { log("  step=%.0f ms rtf16=%.2f rtf32=%.2f".format(step, it.rtf16, it.rtf32)) }
        } finally { cond.close(); uncond.close(); a.close(); b.close(); opts.close() }
    }

    private fun input(len: Int): OnnxTensor {
        val buf = FloatBuffer.allocate(len * HIDDEN)
        for (i in 0 until len * HIDDEN) buf.put(rnd.nextGaussian().toFloat() * 0.1f)
        buf.rewind()
        return OnnxTensor.createTensor(env, buf, longArrayOf(1, len.toLong(), HIDDEN.toLong()))
    }

    private fun pass(a: OrtSession, b: OrtSession, x: OnnxTensor, @Suppress("UNUSED_PARAMETER") len: Int) {
        a.run(mapOf<String, ai.onnxruntime.OnnxTensorLike>("inputs_embeds" to x)).use { ra ->
            b.run(mapOf<String, ai.onnxruntime.OnnxTensorLike>("hidden" to (ra[0] as OnnxTensor))).use { }
        }
    }

    private inline fun time(block: () -> Unit): Double { val t = System.nanoTime(); block(); return (System.nanoTime() - t) / 1e6 }
    private fun median(v: DoubleArray) = v.sorted()[v.size / 2]

    private fun peakRssMb(): Long =
        runCatching { File("/proc/self/status").readLines().first { it.startsWith("VmHWM") }.filter { it.isDigit() }.toLong() / 1024 }.getOrDefault(-1)
}
