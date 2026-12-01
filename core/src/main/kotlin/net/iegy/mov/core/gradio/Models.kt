package net.iegy.mov.core.gradio

data class Speaker(
    val id: String, val name: String, val arabicName: String, val gender: String,
    val tags: List<String>, val referenceText: String, val audioUrl: String,
)

data class SpaceInfo(
    val name: String, val version: String, val device: String, val samplingRate: Int, val maxChars: Int,
    val speakers: List<Speaker>, val examples: List<String>, val examplesEn: List<String>,
)

data class FileRef(val path: String)

data class SynthRequest(
    val text: String,
    val language: String,            // "arz" | "en"
    val clone: Boolean,
    val speaker: String,
    val refAudio: FileRef?,
    val refText: String,
    val numStep: Int,
    val guidance: Double,
    val speed: Double,
    val normalize: Boolean,
)

data class Metrics(
    val total: Double, val generation: Double?, val audio: Double, val rtf: Double?,
    val ttfa: Double?, val chunks: Int,
)

class SynthResult(val wav: ByteArray, val metrics: Metrics)
class StreamChunk(val wav: ByteArray, val metrics: Metrics, val index: Int)

class SpaceException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { Auth, Quota, Server, Network, Bad }
}
