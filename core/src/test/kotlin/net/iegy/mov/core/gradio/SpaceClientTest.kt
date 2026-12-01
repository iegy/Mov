package net.iegy.mov.core.gradio

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpaceClientTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val auth = CopyOnWriteArrayList<String?>()
    private val bodies = CopyOnWriteArrayList<String>()
    private val sse = HashMap<String, String>()
    private val files = HashMap<String, ByteArray>()
    private var forceCode = 0
    private val url get() = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/") { ex ->
            auth += ex.requestHeaders.getFirst("Authorization")
            val path = ex.requestURI.path
            val body = ex.requestBody.readBytes()
            if (forceCode != 0) { reply(ex, forceCode, "text/plain", "x".toByteArray()); return@createContext }
            when {
                ex.requestMethod == "POST" && path.startsWith("/gradio_api/call/") -> {
                    bodies += String(body)
                    reply(ex, 200, "application/json", """{"event_id":"e1"}""".toByteArray())
                }
                ex.requestMethod == "POST" && path == "/gradio_api/upload" -> {
                    bodies += "upload:" + ex.requestHeaders.getFirst("Content-Type") + ":" + body.size
                    reply(ex, 200, "application/json", """["/tmp/gradio/ab/ref.wav"]""".toByteArray())
                }
                path.startsWith("/gradio_api/call/") -> reply(ex, 200, "text/event-stream", sse.getValue(path).toByteArray())
                path.startsWith("/gradio_api/file=") -> reply(ex, 200, "audio/wav", files.getValue(path.removePrefix("/gradio_api/file=")))
                else -> reply(ex, 404, "text/plain", ByteArray(0))
            }
        }
        server.start()
    }

    @AfterTest fun stop() = server.stop(0)

    private fun reply(ex: HttpExchange, code: Int, type: String, b: ByteArray) {
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong())
        if (b.isNotEmpty()) ex.responseBody.use { it.write(b) } else ex.close()
    }

    private val req = SynthRequest("أهلا", "arz", false, "spk_01_male", null, "", 32, 2.0, 1.0, true)

    @Test fun infoParsesSpeakersAndSendsBearer() = runBlocking {
        sse["/gradio_api/call/info/e1"] = "event: complete\ndata: " + JSONArray().put(JSONObject(
            """{"name":"VoiceTut-TTS","version":"0.2.0","device":"ZeroGPU","sampling_rate":24000,"max_chars":3000,
               "speakers":[{"speaker_id":"spk_01_male","speaker_name":"Ahmed","arabic_name":"أحمد","gender":"male","tags":["calm"],"reference_text":"يعني","audio_url":"voices/spk_01_male"}],
               "examples":["جملة 1","جملة 2"],"examples_en":["Hello"]}""")) + "\n\n"
        val info = SpaceClient(url, "tok123").info()
        assertEquals(1, info.speakers.size)
        assertEquals("أحمد", info.speakers[0].arabicName)
        assertEquals(listOf("calm"), info.speakers[0].tags)
        assertEquals(3000, info.maxChars)
        assertEquals(listOf("جملة 1", "جملة 2"), info.examples)
        assertTrue(auth.all { it == "Bearer tok123" }, "every request carries the bearer: $auth")
    }

    @Test fun normalizeReturnsText() = runBlocking {
        sse["/gradio_api/call/normalize/e1"] = "event: complete\ndata: [\"اتنين و3\"]\n\n"
        assertEquals("اتنين و3", SpaceClient(url, "t").normalize("2 و3", "arz"))
    }

    @Test fun synthesizeSendsPayloadAndDownloadsWithBearer() = runBlocking {
        sse["/gradio_api/call/synthesize/e1"] = "event: complete\ndata: " +
            """[{"path":"/tmp/gradio/x/out.wav"},{"total":2.5,"generation":2.0,"audio":4.0,"rtf":0.625,"ttfa":2.5,"chunks":1}]""" + "\n\n"
        files["/tmp/gradio/x/out.wav"] = byteArrayOf(1, 2, 3)
        val r = SpaceClient(url, "t").synthesize(req)
        assertEquals(listOf<Byte>(1, 2, 3), r.wav.toList())
        assertEquals(0.625, r.metrics.rtf); assertEquals(4.0, r.metrics.audio)
        val sent = JSONObject(bodies[0]).getJSONArray("data")
        assertEquals("أهلا", sent.getString(0)); assertEquals("arz", sent.getString(1))
        assertEquals("preset", sent.getString(2)); assertEquals("spk_01_male", sent.getString(3))
        assertTrue(sent.isNull(4)); assertEquals(32, sent.getInt(6)); assertEquals(true, sent.getBoolean(9))
        assertTrue(auth.all { it == "Bearer t" })
    }

    @Test fun uploadThenCloneUsesFileData() = runBlocking {
        val c = SpaceClient(url, "t")
        val ref = c.upload("ref.wav", ByteArray(10))
        assertEquals("/tmp/gradio/ab/ref.wav", ref.path)
        assertTrue(bodies[0].startsWith("upload:multipart/form-data; boundary="))
        sse["/gradio_api/call/synthesize/e1"] = "event: complete\ndata: " +
            """[{"path":"/tmp/o.wav"},{"total":1.0,"audio":1.0,"chunks":1}]""" + "\n\n"
        files["/tmp/o.wav"] = byteArrayOf(9)
        c.synthesize(req.copy(clone = true, refAudio = ref, refText = "نص"))
        val sent = JSONObject(bodies[1]).getJSONArray("data")
        assertEquals("clone", sent.getString(2))
        assertEquals("/tmp/gradio/ab/ref.wav", sent.getJSONObject(4).getString("path"))
        assertEquals("gradio.FileData", sent.getJSONObject(4).getJSONObject("meta").getString("_type"))
        assertEquals("نص", sent.getString(5))
    }

    @Test fun streamYieldsChunksInOrderFromDiffs() = runBlocking {
        sse["/gradio_api/call/stream/e1"] =
            "event: generating\ndata: " + """[{"path":"/tmp/a.wav"},{"total":1.0,"audio":1.0,"ttfa":1.0,"chunks":1,"files":["/tmp/a.wav"]}]""" + "\n\n" +
            "event: generating\ndata: " + """[["replace",[0,"path"],"/tmp/b.wav"],["replace",[1,"chunks"],2],["append",[1,"files"],["/tmp/b.wav"]]]""" + "\n\n" +
            "event: complete\ndata: " + """[{"path":"/tmp/b.wav"},{"total":2.0,"audio":2.0,"ttfa":1.0,"chunks":2,"files":["/tmp/a.wav","/tmp/b.wav"]}]""" + "\n\n"
        files["/tmp/a.wav"] = byteArrayOf(1); files["/tmp/b.wav"] = byteArrayOf(2)
        val out = SpaceClient(url, "t").stream(req).toList()
        assertEquals(listOf(1, 2), out.map { it.index })
        assertEquals(listOf<Byte>(1), out[0].wav.toList()); assertEquals(listOf<Byte>(2), out[1].wav.toList())
        assertEquals(2, out[1].metrics.chunks)
    }

    @Test fun mapsHttpErrors() = runBlocking {
        for ((code, kind) in listOf(401 to SpaceException.Kind.Auth, 403 to SpaceException.Kind.Auth,
            429 to SpaceException.Kind.Quota, 500 to SpaceException.Kind.Server)) {
            forceCode = code
            val e = assertFailsWith<SpaceException> { SpaceClient(url, "t").normalize("x", "arz") }
            assertEquals(kind, e.kind, "code $code")
        }
    }

    @Test fun zeroGpuQuotaErrorEventIsQuota() = runBlocking {
        sse["/gradio_api/call/synthesize/e1"] = "event: error\ndata: \"You have exceeded your ZeroGPU quota (5 min)\"\n\n"
        val e = assertFailsWith<SpaceException> { SpaceClient(url, "t").synthesize(req) }
        assertEquals(SpaceException.Kind.Quota, e.kind)
        assertTrue(e.message!!.contains("ZeroGPU"))
    }

    @Test fun nullErrorGivesHelpfulMessage() = runBlocking {
        sse["/gradio_api/call/synthesize/e1"] = "event: error\ndata: null\n\n"
        val e = assertFailsWith<SpaceException> { SpaceClient(url, "t").synthesize(req) }
        assertTrue(e.message!!.contains("ZeroGPU"))
    }

    @Test fun htmlLoginPageMeansAuth() = runBlocking {
        server.removeContext("/")
        server.createContext("/") { ex -> reply(ex, 200, "text/html", "<!DOCTYPE html><html>login</html>".toByteArray()) }
        val e = assertFailsWith<SpaceException> { SpaceClient(url, "").info() }
        assertEquals(SpaceException.Kind.Auth, e.kind)
    }
}
