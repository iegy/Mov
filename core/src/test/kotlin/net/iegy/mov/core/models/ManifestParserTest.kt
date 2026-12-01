package net.iegy.mov.core.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ManifestParserTest {
    private val json = """{"version":1,"files":[
        {"name":"coreA_nb8.onnx","size":12,"sha256":"ab","url":"https://x/coreA_nb8.onnx"},
        {"name":"sub__b.bin","size":7,"sha256":"cd","url":"https://x/sub__b.bin"}]}"""

    @Test fun parsesFiles() {
        val m = parseManifest(json)
        assertEquals(1, m.version)
        assertEquals(listOf("coreA_nb8.onnx", "sub__b.bin"), m.files.map { it.name })
        assertEquals(12L, m.files[0].size)
        assertEquals("cd", m.files[1].sha256)
    }

    @Test fun rejectsUnknownVersion() {
        assertFailsWith<IllegalArgumentException> { parseManifest("""{"version":2,"files":[]}""") }
    }

    @Test fun rejectsPathTraversalNames() {
        assertFailsWith<IllegalArgumentException> {
            parseManifest("""{"version":1,"files":[{"name":"../evil","size":1,"sha256":"a","url":"u"}]}""")
        }
    }
}
