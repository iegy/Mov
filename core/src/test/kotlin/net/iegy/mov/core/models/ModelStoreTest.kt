package net.iegy.mov.core.models

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModelStoreTest {
    private val data = ByteArray(5000) { (it * 31).toByte() }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private val dir: File = Files.createTempDirectory("mov").toFile()
    private var corruptFirst = 0
    private val ranges = mutableListOf<String?>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { s ->
        s.createContext("/manifest.json") { ex ->
            val body = """{"version":1,"files":[{"name":"m.bin","size":${data.size},"sha256":"${sha(data)}","url":"http://127.0.0.1:${s.address.port}/m.bin"}]}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong()); ex.responseBody.use { it.write(body) }
        }
        s.createContext("/m.bin") { ex ->
            val range = ex.requestHeaders.getFirst("Range"); ranges += range
            var body = data
            var status = 200
            if (range != null) { val from = range.removePrefix("bytes=").removeSuffix("-").toInt(); body = data.copyOfRange(from, data.size); status = 206 }
            if (corruptFirst > 0) { corruptFirst--; body = body.copyOf().also { it[0] = (it[0] + 1).toByte() } }
            ex.sendResponseHeaders(status, body.size.toLong()); ex.responseBody.use { it.write(body) }
        }
        s.start()
    }
    private val store get() = ModelStore(dir, "http://127.0.0.1:${server.address.port}/manifest.json")

    @AfterTest fun stop() { server.stop(0); dir.deleteRecursively() }

    @Test fun isComplete_false_until_all_verified() = runBlocking {
        assertFalse(store.isComplete())
        assertTrue(store.ensureModels { _, _ -> }.isSuccess)
        assertTrue(store.isComplete())
        assertEquals(sha(data), sha(store.path("m.bin").readBytes()))
    }

    @Test fun resumes_from_partial_file() = runBlocking {
        File(dir, "m.bin.part").writeBytes(data.copyOfRange(0, 2000))
        assertTrue(store.ensureModels { _, _ -> }.isSuccess)
        assertTrue(ranges.contains("bytes=2000-"), "ranges=$ranges")
        assertEquals(sha(data), sha(store.path("m.bin").readBytes()))
    }

    @Test fun wrong_sha256_is_deleted_and_refetched() = runBlocking {
        corruptFirst = 1
        assertTrue(store.ensureModels { _, _ -> }.isSuccess)
        assertEquals(sha(data), sha(store.path("m.bin").readBytes()))
        assertFalse(File(dir, "m.bin.part").exists())
    }

    @Test fun persistent_corruption_fails_and_leaves_no_final_file() = runBlocking {
        corruptFirst = 99
        assertTrue(store.ensureModels { _, _ -> }.isFailure)
        assertFalse(store.path("m.bin").exists())
        assertFalse(store.isComplete())
    }
}
