package net.iegy.mov.core.models

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads the files named by a manifest into [dir], resuming partial downloads and verifying sha256. */
class ModelStore(private val dir: File, private val manifestUrl: String) {
    private val manifestFile get() = File(dir, "manifest.json")

    fun path(name: String): File = File(dir, name)

    private fun marker(f: ManifestFile) = File(dir, f.name + ".ok")

    private fun verified(f: ManifestFile): Boolean {
        val p = path(f.name)
        return p.isFile && p.length() == f.size && marker(f).takeIf { it.isFile }?.readText() == f.sha256
    }

    fun isComplete(): Boolean {
        if (!manifestFile.isFile) return false
        val m = runCatching { parseManifest(manifestFile.readText()) }.getOrNull() ?: return false
        return m.files.all { verified(it) }
    }

    suspend fun ensureModels(onProgress: (done: Long, total: Long) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val text = http(manifestUrl).use { it.inputStream.readBytes().toString(Charsets.UTF_8) }
            val m = parseManifest(text)
            val total = m.files.sumOf { it.size }
            var done = m.files.filter { verified(it) }.sumOf { it.size }
            onProgress(done, total)
            for (f in m.files) {
                if (verified(f)) continue
                var ok = false
                for (attempt in 1..2) {
                    done = download(f, done, total, onProgress)
                    if (sha256(File(dir, f.name + ".part")) == f.sha256) { ok = true; break }
                    File(dir, f.name + ".part").delete()
                    done = m.files.filter { verified(it) }.sumOf { it.size }
                }
                check(ok) { "checksum mismatch for ${f.name}" }
                val part = File(dir, f.name + ".part")
                path(f.name).delete()
                check(part.renameTo(path(f.name))) { "rename failed for ${f.name}" }
                marker(f).writeText(f.sha256)
            }
            manifestFile.writeText(text)
        }
    }

    private fun download(f: ManifestFile, doneBefore: Long, total: Long, onProgress: (Long, Long) -> Unit): Long {
        val part = File(dir, f.name + ".part")
        var have = if (part.isFile) part.length() else 0L
        if (have > f.size) { part.delete(); have = 0 }
        var done = doneBefore + have
        if (have < f.size) {
            val c = http(f.url, if (have > 0) "bytes=$have-" else null)
            c.use {
                val resumed = it.responseCode == 206
                RandomAccessFile(part, "rw").use { raf ->
                    if (resumed) raf.seek(have) else { raf.setLength(0); done = doneBefore }
                    val buf = ByteArray(1 shl 16)
                    it.inputStream.use { ins ->
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            raf.write(buf, 0, n); done += n; onProgress(done, total)
                        }
                    }
                }
            }
        }
        return done
    }

    private fun http(url: String, range: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        if (range != null) c.setRequestProperty("Range", range)
        check(c.responseCode in 200..299) { "HTTP ${c.responseCode} for $url" }
        return c
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T = try { block(this) } finally { disconnect() }

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins -> val b = ByteArray(1 shl 16); while (true) { val n = ins.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}
