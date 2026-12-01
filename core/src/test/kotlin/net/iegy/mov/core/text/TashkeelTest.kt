package net.iegy.mov.core.text

import kotlin.test.*

class TashkeelTest {
    @Test fun insertsAfterCursor() {
        val e = insertMark("كتب", 1, 1, 'َ')
        assertEquals("كَتب", e.text); assertEquals(2, e.cursor)
    }
    @Test fun usesSelectionEnd() = assertEquals("كتّب", insertMark("كتب", 0, 2, 'ّ').text)
    @Test fun capsAtMaxChars() {
        val t = "ا".repeat(MAX_CHARS)
        assertEquals(t, insertMark(t, 5, 5, 'َ').text)
    }
    @Test fun stripsDiacritics() = assertEquals("كتب", stripDiacritics("كَتَبَ"))
    @Test fun eightMarks() = assertEquals(8, MARKS.size)
    @Test fun randomAvoidsCurrent() {
        val r = java.util.Random(1)
        repeat(20) { assertNotEquals("a", pickRandom(listOf("a", "b"), "a", r)) }
        assertNull(pickRandom(emptyList(), "a"))
    }
}
