package net.iegy.mov.audio

import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** Plays one WAV file with seek support (result player and voice previews). */
class FilePlayer(private val ctx: Context) {
    private var mp: MediaPlayer? = null
    var isPlaying: Boolean = false
        private set
    var onDone: (() -> Unit)? = null

    fun load(file: File, autoplay: Boolean) {
        release()
        mp = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
            setDataSource(file.absolutePath)
            setOnCompletionListener { this@FilePlayer.isPlaying = false; onDone?.invoke() }
            prepare()
            if (autoplay) { start(); this@FilePlayer.isPlaying = true }
        }
    }

    fun toggle() { val m = mp ?: return; if (m.isPlaying) { m.pause(); isPlaying = false } else { m.start(); isPlaying = true } }
    fun seek(fraction: Float) { val m = mp ?: return; m.seekTo((m.duration * fraction.coerceIn(0f, 1f)).toInt()) }
    fun fraction(): Float { val m = mp ?: return 0f; return if (m.duration > 0) m.currentPosition.toFloat() / m.duration else 0f }
    fun stop() { mp?.let { if (it.isPlaying) it.pause() }; isPlaying = false }
    fun release() { mp?.release(); mp = null; isPlaying = false }
}

/** Plays PCM chunks as they arrive (streaming mode). */
class StreamPlayer(private val sampleRate: Int) {
    private val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(minBuf, sampleRate * 2 * 2))
        .setTransferMode(AudioTrack.MODE_STREAM).build()
    private var written = 0L

    init { track.play() }
    fun write(s: ShortArray) { track.write(s, 0, s.size); written += s.size }

    /** Waits for what was written to finish playing, then releases. */
    suspend fun finish() {
        var guard = 0
        while (coroutineContext.isActive && track.playbackHeadPosition < written && guard++ < 6000) delay(50)
        release()
    }
    fun release() { try { track.stop() } catch (_: Exception) {}; track.release() }
}

/** Records 16 kHz mono 16-bit from the mic until the coroutine is cancelled or [maxSeconds] passes. */
class Recorder {
    companion object { const val RATE = 16000 }
    @Volatile private var stopped = false
    fun stop() { stopped = true }

    @Suppress("MissingPermission")
    suspend fun record(maxSeconds: Int = 30, onLevel: (Float) -> Unit): ShortArray {
        val buf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buf)
        val out = ArrayList<ShortArray>()
        var total = 0
        val chunk = ShortArray(RATE / 10)
        try {
            rec.startRecording()
            while (!stopped && coroutineContext.isActive && total < RATE * maxSeconds) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n > 0) {
                    out += chunk.copyOf(n); total += n
                    var m = 0; for (i in 0 until n) m = maxOf(m, Math.abs(chunk[i].toInt())); onLevel(m / 32768f)
                } else delay(10)
            }
        } finally { try { rec.stop() } catch (_: Exception) {}; rec.release() }
        val all = ShortArray(total); var p = 0
        for (c in out) { System.arraycopy(c, 0, all, p, c.size); p += c.size }
        return all
    }
}

object Saver {
    /** Saves WAV bytes to Music/Mov and returns the Uri, or null on failure. */
    fun saveWav(ctx: Context, wav: ByteArray): Uri? {
        val name = "mov-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".wav"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Mov")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(wav) }; uri } catch (_: Exception) { null }
    }
}
