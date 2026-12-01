package net.iegy.mov.data

import android.content.Context
import net.iegy.mov.core.model.Params

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    var url: String
        get() = p.getString("url", DEFAULT_URL) ?: DEFAULT_URL
        set(v) = p.edit().putString("url", v.trim().ifEmpty { DEFAULT_URL }).apply()
    var theme: Int  // 0 system, 1 light, 2 dark
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()
    var language: String
        get() = p.getString("lang", "arz") ?: "arz"
        set(v) = p.edit().putString("lang", v).apply()
    var speaker: String
        get() = p.getString("speaker", "spk_01_male") ?: "spk_01_male"
        set(v) = p.edit().putString("speaker", v).apply()
    var text: String
        get() = p.getString("text", "") ?: ""
        set(v) = p.edit().putString("text", v.take(3000)).apply()
    var params: Params
        get() = Params(p.getInt("steps", 32), p.getFloat("guid", 2f).toDouble(), p.getFloat("speed", 1f).toDouble(), p.getBoolean("norm", true))
        set(v) = p.edit().putInt("steps", v.numStep).putFloat("guid", v.guidance.toFloat())
            .putFloat("speed", v.speed.toFloat()).putBoolean("norm", v.normalize).apply()

    companion object { const val DEFAULT_URL = "https://egyup-movoice.hf.space" }
}
