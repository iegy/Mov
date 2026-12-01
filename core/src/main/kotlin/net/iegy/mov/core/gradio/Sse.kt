package net.iegy.mov.core.gradio

data class SseEvent(val event: String, val data: String)

/** Incremental Server-Sent-Events parser: feed lines, get an event when a blank line closes it. */
class SseParser {
    private var ev = "message"
    private val data = StringBuilder()
    private var has = false

    fun feed(line: String): SseEvent? {
        if (line.isEmpty()) return flush()
        if (line.startsWith(":")) return null
        val i = line.indexOf(':')
        val field = if (i < 0) line else line.substring(0, i)
        var v = if (i < 0) "" else line.substring(i + 1)
        if (v.startsWith(" ")) v = v.substring(1)
        when (field) {
            "event" -> ev = v
            "data" -> { if (has) data.append('\n'); data.append(v); has = true }
        }
        return null
    }

    fun flush(): SseEvent? {
        val out = if (has) SseEvent(ev, data.toString()) else null
        ev = "message"; data.setLength(0); has = false
        return out
    }
}

fun parseSse(text: String): List<SseEvent> {
    val p = SseParser()
    val out = ArrayList<SseEvent>()
    for (line in text.lines()) p.feed(line)?.let { out += it }
    p.flush()?.let { out += it }
    return out
}
