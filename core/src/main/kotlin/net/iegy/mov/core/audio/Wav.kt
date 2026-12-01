package net.iegy.mov.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

class Pcm(val sampleRate: Int, val samples: ShortArray) {
    val seconds: Double get() = samples.size.toDouble() / sampleRate
}

/** Parses 16-bit PCM WAV (any channel count, mixed down to mono). */
fun parseWav(b: ByteArray): Pcm {
    require(b.size >= 44 && String(b, 0, 4) == "RIFF" && String(b, 8, 4) == "WAVE") { "مش ملف WAV" }
    val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    var pos = 12
    var rate = 24000; var ch = 1; var bits = 16
    while (pos + 8 <= b.size) {
        val id = String(b, pos, 4); var size = bb.getInt(pos + 4)
        val body = pos + 8
        if (id == "fmt ") { ch = bb.getShort(body + 2).toInt(); rate = bb.getInt(body + 4); bits = bb.getShort(body + 14).toInt() }
        if (id == "data") {
            require(bits == 16) { "WAV لازم يكون 16-bit" }
            if (size < 0 || body + size > b.size) size = b.size - body
            val frames = size / 2 / ch
            val out = ShortArray(frames)
            for (f in 0 until frames) {
                var acc = 0
                for (c in 0 until ch) acc += bb.getShort(body + (f * ch + c) * 2)
                out[f] = (acc / ch).toShort()
            }
            return Pcm(rate, out)
        }
        pos = body + size + (size and 1)
    }
    error("مفيش data في الـWAV")
}

fun toWav16(samples: ShortArray, sampleRate: Int): ByteArray {
    val n = samples.size * 2
    val bb = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN)
    bb.put("RIFF".toByteArray()).putInt(36 + n).put("WAVE".toByteArray()).put("fmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(n)
    for (s in samples) bb.putShort(s)
    return bb.array()
}

/** [n] peak values in 0..1 for drawing a waveform. */
fun peaks(pcm: Pcm, n: Int): FloatArray {
    val out = FloatArray(n)
    if (pcm.samples.isEmpty() || n <= 0) return out
    val per = pcm.samples.size.toDouble() / n
    for (i in 0 until n) {
        val a = (i * per).toInt(); val e = maxOf(a + 1, ((i + 1) * per).toInt()).coerceAtMost(pcm.samples.size)
        var m = 0
        for (j in a until e) m = maxOf(m, Math.abs(pcm.samples[j].toInt()))
        out[i] = m / 32768f
    }
    return out
}
