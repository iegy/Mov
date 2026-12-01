package net.iegy.mov.core.gradio

import org.json.JSONArray
import org.json.JSONObject

/** Applies Gradio's streaming diff ([[action, path, value?], ...]) to a JSON value; returns the new root. */
fun applyDiff(base: Any?, diff: JSONArray): Any? {
    var cur = base
    for (i in 0 until diff.length()) {
        val op = diff.getJSONArray(i)
        cur = applyOp(cur, op.getString(0), op.getJSONArray(1), if (op.length() > 2) op.get(2) else null)
    }
    return cur
}

private fun applyOp(root: Any?, action: String, path: JSONArray, value: Any?): Any? {
    if (path.length() == 0) {
        return when (action) {
            "replace" -> value
            "append" -> concat(root, value)
            else -> root
        }
    }
    var parent: Any? = root
    for (i in 0 until path.length() - 1) parent = child(parent, path.get(i))
    val key = path.get(path.length() - 1)
    when (parent) {
        is JSONObject -> {
            val k = key.toString()
            when (action) {
                "replace", "add" -> parent.put(k, value)
                "append" -> parent.put(k, concat(parent.opt(k), value))
                "delete" -> parent.remove(k)
            }
        }
        is JSONArray -> {
            val idx = (key as Number).toInt()
            when (action) {
                "replace" -> parent.put(idx, value)
                "append" -> parent.put(idx, concat(parent.opt(idx), value))
                "add" -> insert(parent, idx, value)
                "delete" -> parent.remove(idx)
            }
        }
    }
    return root
}

private fun child(parent: Any?, key: Any): Any? = when (parent) {
    is JSONObject -> parent.opt(key.toString())
    is JSONArray -> parent.opt((key as Number).toInt())
    else -> null
}

private fun concat(a: Any?, b: Any?): Any? = when {
    a is String && b is String -> a + b
    a is JSONArray && b is JSONArray -> { for (i in 0 until b.length()) a.put(b.get(i)); a }
    a is JSONArray -> a.put(b)
    else -> b
}

private fun insert(arr: JSONArray, idx: Int, value: Any?) {
    val tail = ArrayList<Any?>()
    for (i in idx until arr.length()) tail += arr.get(i)
    arr.put(idx, value)
    tail.forEachIndexed { j, v -> arr.put(idx + 1 + j, v) }
}
