package net.iegy.mov.core.text

data class Mark(val char: Char, val name: String)

val MARKS = listOf(
    Mark('َ', "فتحة"), Mark('ُ', "ضمة"), Mark('ِ', "كسرة"), Mark('ْ', "سكون"),
    Mark('ّ', "شدة"), Mark('ً', "تنوين فتح"), Mark('ٌ', "تنوين ضم"), Mark('ٍ', "تنوين كسر"),
)

const val MAX_CHARS = 3000

data class Edit(val text: String, val cursor: Int)

private val DIACRITICS = Regex("[ً-ْٰ]")

fun stripDiacritics(s: String) = s.replace(DIACRITICS, "")

/** Inserts [mark] right after the selection end (marks attach to the preceding letter); capped at [MAX_CHARS]. */
fun insertMark(text: String, selStart: Int, selEnd: Int, mark: Char): Edit {
    val at = maxOf(selStart, selEnd).coerceIn(0, text.length)
    if (text.length >= MAX_CHARS) return Edit(text, at)
    return Edit(text.substring(0, at) + mark + text.substring(at), at + 1)
}

fun pickRandom(examples: List<String>, current: String, rnd: java.util.Random = java.util.Random()): String? {
    if (examples.isEmpty()) return null
    var next = examples[rnd.nextInt(examples.size)]
    var i = 0
    while (next == current && i++ < 6) next = examples[rnd.nextInt(examples.size)]
    return next
}
