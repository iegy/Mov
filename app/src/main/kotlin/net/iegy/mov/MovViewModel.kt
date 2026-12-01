package net.iegy.mov

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.iegy.mov.audio.FilePlayer
import net.iegy.mov.audio.Recorder
import net.iegy.mov.audio.Saver
import net.iegy.mov.audio.StreamPlayer
import net.iegy.mov.core.audio.Pcm
import net.iegy.mov.core.audio.parseWav
import net.iegy.mov.core.audio.peaks
import net.iegy.mov.core.audio.toWav16
import net.iegy.mov.core.gradio.Metrics
import net.iegy.mov.core.gradio.SpaceClient
import net.iegy.mov.core.gradio.SpaceException
import net.iegy.mov.core.gradio.SpaceInfo
import net.iegy.mov.core.gradio.SynthRequest
import net.iegy.mov.core.model.Params
import net.iegy.mov.core.text.MAX_TOTAL_CHARS
import net.iegy.mov.core.text.PART_CHARS
import net.iegy.mov.core.text.splitText
import net.iegy.mov.core.text.insertMark
import net.iegy.mov.core.text.pickRandom
import net.iegy.mov.data.Prefs
import net.iegy.mov.data.TokenStore
import java.io.File

class RefAudio(val name: String, val bytes: ByteArray, val seconds: Double?)
class ResultUi(val wav: ByteArray, val peaks: FloatArray, val seconds: Double, val metrics: Metrics, val streamed: Boolean)

class MovViewModel(app: Application) : AndroidViewModel(app) {
    private val tokens = TokenStore(app)
    private val prefs = Prefs(app)
    val player = FilePlayer(app)
    val clipPlayer = FilePlayer(app)

    var text by mutableStateOf(TextFieldValue(prefs.text)); private set
    var language by mutableStateOf(prefs.language); private set
    var clone by mutableStateOf(false); private set
    var speaker by mutableStateOf(prefs.speaker); private set
    var ref by mutableStateOf<RefAudio?>(null); private set
    var refText by mutableStateOf(""); private set
    var params by mutableStateOf(prefs.params); private set
    var info by mutableStateOf<SpaceInfo?>(null); private set
    var infoLoading by mutableStateOf(false); private set
    var normalized by mutableStateOf<String?>(null); private set
    var normalizing by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var result by mutableStateOf<ResultUi?>(null); private set
    var recording by mutableStateOf(false); private set
    var recLevel by mutableStateOf(0f); private set
    var theme by mutableStateOf(prefs.theme); private set
    var url by mutableStateOf(prefs.url); private set
    var hasToken by mutableStateOf(tokens.has()); private set
    var previewing by mutableStateOf<String?>(null); private set

    private var job: Job? = null
    private var recJob: Job? = null
    private var recorder: Recorder? = null

    init { if (hasToken) refreshInfo() }

    private fun client() = SpaceClient(prefs.url, tokens.load().orEmpty())
    private fun needToken(): Boolean {
        if (!tokens.has()) { error = "حط التوكن الأول من الإعدادات"; return true }
        return false
    }

    // ---- settings -----------------------------------------------------------------------
    fun saveToken(t: String) { if (t.isBlank()) return; tokens.save(t); hasToken = true; error = null; refreshInfo() }
    fun clearToken() { tokens.clear(); hasToken = false; info = null }
    fun saveUrl(u: String) { prefs.url = u; url = prefs.url; refreshInfo() }
    fun chooseTheme(v: Int) { prefs.theme = v; theme = v }
    fun dismissMessage() { message = null }
    fun dismissError() { error = null }

    fun refreshInfo() {
        if (!tokens.has()) return
        viewModelScope.launch {
            infoLoading = true
            try {
                val i = client().info(); info = i
                if (i.speakers.none { it.id == speaker }) i.speakers.firstOrNull()?.let { chooseSpeaker(it.id) }
                error = null
            } catch (e: SpaceException) { error = e.message } catch (e: Exception) { error = "مفيش اتصال: ${e.message}" }
            infoLoading = false
        }
    }

    // ---- editor --------------------------------------------------------------------------
    fun onText(v: TextFieldValue) {
        val t = if (v.text.length > MAX_TOTAL_CHARS) v.copy(text = v.text.take(MAX_TOTAL_CHARS)) else v
        text = t; prefs.text = t.text; normalized = null
    }
    fun mark(c: Char) { val s = text.selection; val e = insertMark(text.text, s.start, s.end, c); text = TextFieldValue(e.text, TextRange(e.cursor)); prefs.text = e.text; normalized = null }
    fun chooseLanguage(l: String) { language = l; prefs.language = l; normalized = null }
    fun random() {
        val i = info ?: return
        val list = if (language == "en") i.examplesEn else i.examples
        pickRandom(list, text.text)?.let { onText(TextFieldValue(it, TextRange(it.length))) }
    }
    fun clearText() = onText(TextFieldValue(""))

    fun normalize() {
        if (needToken() || text.text.isBlank()) return
        viewModelScope.launch {
            normalizing = true
            try { normalized = client().normalize(text.text, language) }
            catch (e: SpaceException) { error = e.message } catch (e: Exception) { error = "مفيش اتصال: ${e.message}" }
            normalizing = false
        }
    }

    // ---- voices --------------------------------------------------------------------------
    fun chooseClone(v: Boolean) { clone = v }
    fun chooseSpeaker(id: String) { speaker = id; prefs.speaker = id }
    fun changeRefText(t: String) { refText = t }
    fun changeParams(p: Params) { params = p.clamped(); prefs.params = params }

    fun preview(id: String) {
        val s = info?.speakers?.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            previewing = id
            try {
                val bytes = client().fetch(s.audioUrl)
                val f = File(getApplication<Application>().cacheDir, "preview-$id.wav").also { it.writeBytes(bytes) }
                withContext(Dispatchers.Main) { clipPlayer.load(f, true) }
            } catch (e: SpaceException) { error = e.message } catch (e: Exception) { error = "مقدرتش أشغّل العينة" }
            previewing = null
        }
    }

    fun pickRef(uri: Uri) {
        viewModelScope.launch {
            try {
                val cr = getApplication<Application>().contentResolver
                val name = cr.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) c.getString(i) else null
                } ?: "ref.wav"
                val bytes = withContext(Dispatchers.IO) { cr.openInputStream(uri)?.use { it.readBytes() } } ?: error("مفيش ملف")
                if (bytes.size > 15_000_000) { error = "الملف كبير. استخدم مقطع أقصر (٣ لـ ٢٠ ثانية)"; return@launch }
                val secs = try { parseWav(bytes).seconds } catch (_: Exception) { null }
                ref = RefAudio(name, bytes, secs)
                clone = true
                if (secs != null && secs > 20) message = "المقطع أطول من ٢٠ ثانية. الأفضل من ٣ لـ ١٥ ثانية للنتيجة الأحسن"
            } catch (e: Exception) { error = "مقدرتش أقرا الملف" }
        }
    }

    fun clearRef() { ref = null }

    fun startRecording() {
        if (recording) return
        recJob = viewModelScope.launch {
            recording = true; clone = true
            try {
                val r = Recorder().also { recorder = it }
                val pcm = withContext(Dispatchers.IO) { r.record(30) { recLevel = it } }
                if (pcm.size > Recorder.RATE) {
                    ref = RefAudio("تسجيل-الميكروفون.wav", toWav16(pcm, Recorder.RATE), pcm.size.toDouble() / Recorder.RATE)
                } else message = "التسجيل قصير أوي. جرّب تاني"
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = "مقدرتش أسجّل: ${e.message}" }
            recording = false; recLevel = 0f; recorder = null
        }
    }
    fun stopRecording() { recorder?.stop() }

    // ---- generation ----------------------------------------------------------------------
    fun cancel() { job?.cancel(); status = "" }

    fun generate(stream: Boolean) {
        if (busy || needToken()) return
        val t = text.text.trim()
        if (t.isEmpty()) { error = "اكتب النص الأول"; return }
        if (clone && ref == null) { error = "ارفع أو سجّل صوت مرجعي الأول"; return }
        val parts = splitText(t, PART_CHARS)
        job = viewModelScope.launch {
            busy = true; error = null; result = null; player.stop()
            var sp: StreamPlayer? = null
            try {
                val c = client()
                status = "بيبعت الطلب… أول مرة ممكن ياخد وقت لحد ما الـGPU يصحى"
                var refFile: net.iegy.mov.core.gradio.FileRef? = null
                if (clone) { status = "بيرفع الصوت المرجعي…"; val r = ref!!; refFile = c.upload(r.name, r.bytes) }
                val all = ArrayList<ShortArray>(); var rate = 24000
                val metrics = ArrayList<Metrics>()
                var chunkCount = 0
                for ((pi, part) in parts.withIndex()) {
                    val tag = if (parts.size > 1) "جزء ${pi + 1} من ${parts.size} · " else ""
                    status = tag + "بيولّد الصوت…"
                    val req = SynthRequest(part, language, clone, speaker, refFile, refText.trim(), params.numStep, params.guidance, params.speed, params.normalize)
                    if (pi > 0 && all.isNotEmpty()) all += ShortArray(rate / 4)   // quarter-second pause between parts
                    if (!stream) {
                        val r = c.synthesize(req)
                        val pcm = parseWav(r.wav); rate = pcm.sampleRate; all += pcm.samples; metrics += r.metrics
                    } else {
                        var last: Metrics? = null
                        c.stream(req).collect { ch ->
                            val pcm = parseWav(ch.wav); rate = pcm.sampleRate; last = ch.metrics; chunkCount++
                            if (sp == null) sp = StreamPlayer(rate)
                            all += pcm.samples
                            status = tag + "جزء صوت $chunkCount اتولّد"
                            withContext(Dispatchers.IO) { sp!!.write(pcm.samples) }
                        }
                        metrics += last ?: error("مفيش صوت رجع")
                    }
                }
                val n = all.sumOf { it.size }; val joined = ShortArray(n); var p = 0
                for (a in all) { System.arraycopy(a, 0, joined, p, a.size); p += a.size }
                val total = metrics.sumOf { it.total }; val audio = joined.size.toDouble() / rate
                val m = Metrics(total, metrics.mapNotNull { it.generation }.takeIf { it.isNotEmpty() }?.sum(), audio,
                    if (audio > 0) total / audio else null, metrics.first().ttfa, if (stream) chunkCount else parts.size)
                if (stream) { status = "بيخلّص التشغيل…"; sp?.finish(); sp = null }
                finish(toWav16(joined, rate), m, stream, !stream)
            } catch (e: CancellationException) { sp?.release(); throw e }
            catch (e: SpaceException) { error = e.message } catch (e: Exception) { error = "حصل خطأ: ${e.message}" }
            sp?.release()
            busy = false; status = ""
        }
    }

    private suspend fun finish(wav: ByteArray, m: Metrics, streamed: Boolean, autoplay: Boolean) {
        val pcm: Pcm = parseWav(wav)
        val f = File(getApplication<Application>().cacheDir, "result.wav").also { it.writeBytes(wav) }
        result = ResultUi(wav, peaks(pcm, 160), pcm.seconds, m, streamed)
        withContext(Dispatchers.Main) { player.load(f, autoplay) }
    }

    fun save() {
        val r = result ?: return
        message = if (Saver.saveWav(getApplication(), r.wav) != null) "اتحفظ في Music/Mov" else "الحفظ فشل"
    }

    override fun onCleared() { player.release(); clipPlayer.release() }
}
