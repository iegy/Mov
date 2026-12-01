package net.iegy.mov.core.gradio

import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals

class SseTest {
    @Test fun parsesMultipleEvents() {
        val ev = parseSse("event: generating\ndata: [1]\n\nevent: complete\ndata: [2]\n\n")
        assertEquals(listOf(SseEvent("generating", "[1]"), SseEvent("complete", "[2]")), ev)
    }
    @Test fun multiLineDataAndComments() {
        val ev = parseSse(": ping\nevent: complete\ndata: a\ndata: b\n\n")
        assertEquals(listOf(SseEvent("complete", "a\nb")), ev)
    }
    @Test fun trailingEventWithoutBlankLine() {
        assertEquals(listOf(SseEvent("complete", "x")), parseSse("event: complete\ndata: x"))
    }
    @Test fun diffReplaceInListAndObject() {
        val base = JSONArray("""[{"path":"a"},{"total":1.0,"files":["a"]}]""")
        applyDiff(base, JSONArray("""[["replace",[1,"total"],2.5],["replace",[0,"path"],"b"]]"""))
        assertEquals(2.5, base.getJSONObject(1).getDouble("total"))
        assertEquals("b", base.getJSONObject(0).getString("path"))
    }
    @Test fun diffAppendToStringAndList() {
        val base = JSONArray("""[{"s":"ab","files":["a"]}]""")
        applyDiff(base, JSONArray("""[["append",[0,"s"],"cd"],["append",[0,"files"],["b"]]]"""))
        assertEquals("abcd", base.getJSONObject(0).getString("s"))
        assertEquals(listOf("a", "b"), base.getJSONObject(0).getJSONArray("files").let { a -> (0 until a.length()).map { a.getString(it) } })
    }
    @Test fun diffAddAndDelete() {
        val base = JSONArray("""[{"k":1},"x"]""")
        applyDiff(base, JSONArray("""[["add",[0,"n"],5],["delete",[0,"k"]],["add",[1],"y"]]"""))
        val o: JSONObject = base.getJSONObject(0)
        assertEquals(5, o.getInt("n")); assertEquals(false, o.has("k"))
        assertEquals("y", base.getString(1)); assertEquals("x", base.getString(2))
    }
    @Test fun diffRootReplace() {
        assertEquals("z", applyDiff("a", JSONArray("""[["replace",[],"z"]]""")))
    }
}
