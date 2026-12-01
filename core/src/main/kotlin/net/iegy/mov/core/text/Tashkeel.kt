package net.iegy.mov.core.text

data class Mark(val char: Char, val name: String)

val MARKS = listOf(
    Mark('َ', "فتحة"), Mark('ُ', "ضمة"), Mark('ِ', "كسرة"), Mark('ْ', "سكون"),
    Mark('ّ', "شدة"), Mark('ً', "تنوين فتح"), Mark('ٌ', "تنوين ضم"), Mark('ٍ', "تنوين كسر"),
)

/** Server limit per request. */
const val MAX_CHARS = 3000
/** App limit: longer texts are split into parts of at most [PART_CHARS] and joined. */
const val MAX_TOTAL_CHARS = 20000
const val PART_CHARS = 1500

data class Edit(val text: String, val cursor: Int)

private val DIACRITICS = Regex("[ً-ْٰ]")

fun stripDiacritics(s: String) = s.replace(DIACRITICS, "")

/** Inserts [mark] right after the selection end (marks attach to the preceding letter); capped at [MAX_TOTAL_CHARS]. */
fun insertMark(text: String, selStart: Int, selEnd: Int, mark: Char): Edit {
    val at = maxOf(selStart, selEnd).coerceIn(0, text.length)
    if (text.length >= MAX_TOTAL_CHARS) return Edit(text, at)
    return Edit(text.substring(0, at) + mark + text.substring(at), at + 1)
}

fun pickRandom(examples: List<String>, current: String, rnd: java.util.Random = java.util.Random()): String? {
    if (examples.isEmpty()) return null
    var next = examples[rnd.nextInt(examples.size)]
    var i = 0
    while (next == current && i++ < 6) next = examples[rnd.nextInt(examples.size)]
    return next
}

/** Splits [text] into parts of at most [max] chars, preferring paragraph, sentence, then comma/space breaks. */
fun splitText(text: String, max: Int = PART_CHARS): List<String> {
    val t = text.trim()
    if (t.length <= max) return if (t.isEmpty()) emptyList() else listOf(t)
    val out = ArrayList<String>()
    var rest = t
    while (rest.length > max) {
        val w = rest.substring(0, max)
        val floor = max / 3
        var cut = w.lastIndexOf('\n').takeIf { it >= floor } ?: -1
        if (cut < 0) cut = w.indexOfLast { it in ".!?\u061F\u06D4\u2026" }.takeIf { it >= floor }?.plus(1) ?: -1
        if (cut < 0) cut = w.indexOfLast { it in ",\u060C;\u061B" }.takeIf { it >= floor }?.plus(1) ?: -1
        if (cut < 0) cut = w.lastIndexOf(' ').takeIf { it >= floor } ?: -1
        if (cut < 0) cut = max
        rest.substring(0, cut).trim().takeIf { it.isNotEmpty() }?.let { out += it }
        rest = rest.substring(cut).trim()
    }
    if (rest.isNotEmpty()) out += rest
    return out
}
