package net.iegy.mov.core.model

enum class Quality(val numStep: Int) { Fast(16), Balanced(32), Best(64) }

data class Params(val numStep: Int = 32, val guidance: Double = 2.0, val speed: Double = 1.0, val normalize: Boolean = true) {
    val quality: Quality? get() = Quality.values().firstOrNull { it.numStep == numStep }
    fun withQuality(q: Quality) = copy(numStep = q.numStep)
    fun clamped() = copy(
        numStep = numStep.coerceIn(8, 64),
        guidance = (Math.round(guidance.coerceIn(1.0, 4.0) * 10) / 10.0),
        speed = (Math.round(speed.coerceIn(0.6, 1.6) * 20) / 20.0),
    )
}
