package net.iegy.mov.core.gradio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Client for a Gradio-5 Space exposing /info /normalize /synthesize /stream (VoiceTut-TTS). */
class SpaceClient(baseUrl: String, private val token: String) {
    private val base = baseUrl.trim().trimEnd('/')

    suspend fun info(): SpaceInfo {
        val d = call("info", JSONArray()).getJSONObject(0)
        val sp = d.getJSONArray("speakers")
        val speakers = (0 until sp.length()).map {
            val s = sp.getJSONObject(it)
            Speaker(
                s.getString("speaker_id"), s.optString("speaker_name"), s.optString("arabic_name"),
                s.optString("gender"), strings(s.optJSONArray("tags")), s.optString("reference_text"),
                s.optString("audio_url", "voices/" + s.getString("speaker_id")),
            )
        }
        return SpaceInfo(
            d.optString("name"), d.optString("version"), d.optString("device"),
            d.optInt("sampling_rate", 24000), d.optInt("max_chars", 3000), speakers,
            strings(d.optJSONArray("examples")), strings(d.optJSONArray("examples_en")),
        )
    }

    suspend fun normalize(text: String, language: String): String =
        call("normalize", JSONArray().put(text).put(language)).getString(0)

    suspend fun upload(name: String, bytes: ByteArray): FileRef = withContext(Dispatchers.IO) {
        val boundary = "----mov" + UUID.randomUUID().toString().replace("-", "")
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"files\"; filename=\"$name\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val body = head.toByteArray() + bytes + tail.toByteArray()
        val (code, resp) = http("POST", "/gradio_api/upload", body, "multipart/form-data; boundary=$boundary")
        check(code, resp)
        FileRef(JSONArray(String(resp)).getString(0))
    }

    suspend fun synthesize(req: SynthRequest): SynthResult {
        val out = call("synthesize", payload(req))
        return SynthResult(download(out.getJSONObject(0).getString("path")), metrics(out.getJSONObject(1)))
    }

    /** Emits one chunk per generated sentence, in order, as the Space produces them. */
    fun stream(req: SynthRequest): Flow<StreamChunk> = channelFlow {
        withContext(Dispatchers.IO) {
            val id = submitBlocking("stream", payload(req))
            var state: Any? = null
            var emitted = 0
            fun drain() {
                val arr = state as? JSONArray ?: return
                val m = arr.optJSONObject(1) ?: return
                val files = m.optJSONArray("files") ?: JSONArray().also {
                    arr.optJSONObject(0)?.optString("path")?.takeIf { p -> p.isNotEmpty() }?.let { p -> it.put(p) }
                }
                while (emitted < files.length()) {
                    val wav = downloadBlocking(files.getString(emitted))
                    emitted++
                    trySendBlocking(StreamChunk(wav, metrics(m), emitted)).getOrThrow()
                }
            }
            sseGet("/gradio_api/call/stream/$id") { ev ->
                when (ev.event) {
                    "generating" -> {
                        val v = JSONArray(ev.data)
                        state = if (state == null) v else applyDiff(state, v)
                        drain(); true
                    }
                    "complete" -> { state = JSONArray(ev.data); drain(); false }
                    "error" -> throw errorFrom(ev.data)
                    else -> true
                }
            }
        }
    }

    /** Raw GET of a path on the Space (e.g. the preset-voice sample "voices/spk_01_male"). */
    suspend fun fetch(relative: String): ByteArray = withContext(Dispatchers.IO) {
        val (code, body) = http("GET", "/" + relative.trimStart('/'))
        check(code, body)
        body
    }

    suspend fun download(path: String): ByteArray = withContext(Dispatchers.IO) { downloadBlocking(path) }

    private fun downloadBlocking(path: String): ByteArray {
        val (code, body) = http("GET", "/gradio_api/file=" + path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") })
        check(code, body)
        return body
    }

    // ---- internals -------------------------------------------------------------------------

    private fun payload(r: SynthRequest): JSONArray {
        val ref: Any = r.refAudio?.let {
            JSONObject().put("path", it.path).put("meta", JSONObject().put("_type", "gradio.FileData"))
        } ?: JSONObject.NULL
        return JSONArray().put(r.text).put(r.language).put(if (r.clone) "clone" else "preset")
            .put(if (r.clone) "" else r.speaker).put(ref).put(r.refText)
            .put(r.numStep).put(r.guidance).put(r.speed).put(r.normalize)
    }

    private fun metrics(m: JSONObject) = Metrics(
        m.optDouble("total", 0.0), m.optDouble("generation").takeIf { !it.isNaN() },
        m.optDouble("audio", 0.0), m.optDouble("rtf").takeIf { !it.isNaN() },
        m.optDouble("ttfa").takeIf { !it.isNaN() }, m.optInt("chunks", 1),
    )

    private fun submitBlocking(api: String, data: JSONArray): String {
        val (code, body) = http("POST", "/gradio_api/call/$api", JSONObject().put("data", data).toString().toByteArray(), "application/json")
        check(code, body)
        return JSONObject(String(body)).getString("event_id")
    }

    /** Runs an endpoint and returns the `data` array of its `complete` event. */
    private suspend fun call(api: String, data: JSONArray): JSONArray = withContext(Dispatchers.IO) {
        val id = submitBlocking(api, data)
        var result: JSONArray? = null
        sseGet("/gradio_api/call/$api/$id") { ev ->
            when (ev.event) {
                "complete" -> { result = JSONArray(ev.data); false }
                "error" -> throw errorFrom(ev.data)
                else -> true
            }
        }
        result ?: throw SpaceException(SpaceException.Kind.Server, "الـSpace قفل الاتصال من غير رد")
    }

    private fun sseGet(path: String, onEvent: (SseEvent) -> Boolean) {
        val c = open("GET", path)
        try {
            val code = c.responseCode
            if (code != 200) check(code, (c.errorStream ?: c.inputStream).readBytes())
            val ct = c.contentType ?: ""
            if (ct.contains("html")) throw SpaceException(SpaceException.Kind.Auth, AUTH_MSG)
            val parser = SseParser()
            BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8)).use { r ->
                while (true) {
                    val line = r.readLine() ?: break
                    val ev = parser.feed(line) ?: continue
                    if (!onEvent(ev)) return
                }
                parser.flush()?.let { onEvent(it) }
            }
        } catch (e: IOException) {
            throw SpaceException(SpaceException.Kind.Network, "مفيش اتصال بالـSpace: ${e.message}")
        } finally { c.disconnect() }
    }

    private fun open(method: String, path: String): HttpURLConnection {
        val c = URL(base + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20_000
        c.readTimeout = 300_000
        if (token.isNotBlank()) c.setRequestProperty("Authorization", "Bearer $token")
        return c
    }

    private fun http(method: String, path: String, body: ByteArray? = null, type: String? = null): Pair<Int, ByteArray> {
        val c = open(method, path)
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type ?: "application/octet-stream")
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val bytes = (if (code >= 400) c.errorStream else c.inputStream)?.readBytes() ?: ByteArray(0)
            if (code == 200 && (c.contentType ?: "").contains("html")) throw SpaceException(SpaceException.Kind.Auth, AUTH_MSG)
            return code to bytes
        } catch (e: IOException) {
            throw SpaceException(SpaceException.Kind.Network, "مفيش اتصال بالـSpace: ${e.message}")
        } finally { c.disconnect() }
    }

    private fun check(code: Int, body: ByteArray) {
        if (code in 200..299) return
        val text = String(body).take(300)
        throw when {
            code == 401 || code == 403 -> SpaceException(SpaceException.Kind.Auth, AUTH_MSG)
            code == 429 -> SpaceException(SpaceException.Kind.Quota, QUOTA_MSG)
            code == 404 -> SpaceException(SpaceException.Kind.Bad, "الـSpace مش لاقيه. راجع الرابط أو استنى لحد ما يصحى")
            code >= 500 -> SpaceException(SpaceException.Kind.Server, "مشكلة في الـSpace ($code)")
            else -> SpaceException(SpaceException.Kind.Bad, "طلب مرفوض ($code): $text")
        }
    }

    private fun errorFrom(data: String): SpaceException {
        val msg = try {
            when (val v = org.json.JSONTokener(data).nextValue()) {
                is String -> v
                is JSONObject -> v.optString("message", v.optString("error", data))
                else -> data
            }
        } catch (_: Exception) { data }
        val low = msg.lowercase()
        return when {
            "zerogpu" in low || "quota" in low || "gpu" in low && "limit" in low ->
                SpaceException(SpaceException.Kind.Quota, "$QUOTA_MSG\n$msg")
            "unauthorized" in low || "token" in low && "invalid" in low -> SpaceException(SpaceException.Kind.Auth, AUTH_MSG)
            else -> SpaceException(SpaceException.Kind.Bad, if (msg == "null" || msg.isBlank()) NO_DETAIL_MSG else msg)
        }
    }

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.opt(it)?.let { v -> if (v is JSONObject) v.optString("text", v.toString()) else v.toString() } }

    companion object {
        const val AUTH_MSG = "التوكن غلط أو مالوش صلاحية على الـSpace. راجع التوكن في الإعدادات"
        const val NO_DETAIL_MSG = "الـSpace رجّع خطأ من غير تفاصيل. غالباً حصة ZeroGPU خلصت، أو فيه مشكلة في النص أو الصوت المرجعي"
        const val QUOTA_MSG = "حصة ZeroGPU خلصت. استنى شوية أو لحد بكرة"
    }
}
