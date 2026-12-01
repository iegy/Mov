package net.iegy.mov.core.text

import kotlin.test.*

class TashkeelTest {
    @Test fun insertsAfterCursor() {
        val e = insertMark("كتب", 1, 1, 'َ')
        assertEquals("كَتب", e.text); assertEquals(2, e.cursor)
    }
    @Test fun usesSelectionEnd() = assertEquals("كتّب", insertMark("كتب", 0, 2, 'ّ').text)
    @Test fun capsAtMaxChars() {
        val t = "ا".repeat(MAX_TOTAL_CHARS)
        assertEquals(t, insertMark(t, 5, 5, 'َ').text)
    }
    @Test fun stripsDiacritics() = assertEquals("كتب", stripDiacritics("كَتَبَ"))
    @Test fun eightMarks() = assertEquals(8, MARKS.size)
    @Test fun randomAvoidsCurrent() {
        val r = java.util.Random(1)
        repeat(20) { assertNotEquals("a", pickRandom(listOf("a", "b"), "a", r)) }
        assertNull(pickRandom(emptyList(), "a"))
    }

    @Test fun shortTextIsOnePart() { assertEquals(listOf("أهلا"), splitText("  أهلا ")); assertTrue(splitText("  ").isEmpty()) }
    @Test fun splitsAtSentencesWithinLimit() {
        val sent = "ده جملة تجريبية طويلة شوية. "
        val text = sent.repeat(200)
        val parts = splitText(text, 300)
        assertTrue(parts.size > 5); assertTrue(parts.all { it.length <= 300 })
        assertTrue(parts.dropLast(1).all { it.endsWith(".") }, "breaks at sentence ends")
        assertEquals(text.replace(" ", ""), parts.joinToString("").replace(" ", ""), "no text lost")
    }
    @Test fun hardCutsWhenNoBreaks() {
        val parts = splitText("ا".repeat(1000), 300)
        assertEquals(listOf(300, 300, 300, 100), parts.map { it.length })
    }
    @Test fun arabicQuestionMarkAndCommaBreak() {
        val text = ("كلمة ".repeat(40) + "؟ ") + ("كلمة ".repeat(40) + "، ") + "كلمة ".repeat(40)
        val parts = splitText(text, 260)
        assertTrue(parts.all { it.length <= 260 }); assertTrue(parts.size >= 3)
    }
}
