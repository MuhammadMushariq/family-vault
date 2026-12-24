package com.example.familyvault.core.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import kotlin.math.sqrt

/**
 * Records speech to an .m4a (AAC) file: small files, good voice quality, plays on every phone.
 * Supports pause/resume, and reports how loud the voice is for the live waveform.
 */
class StoryRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var file: File? = null
        private set

    fun start(target: File) {
        release()
        target.parentFile?.mkdirs()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44_100)
        r.setAudioEncodingBitRate(96_000)
        r.setAudioChannels(1)
        r.setOutputFile(target.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        file = target
    }

    fun pause() = recorder?.pause()
    fun resume() = recorder?.resume()

    /** Current loudness, 0–100 (square-root curve so quiet speech still shows movement). */
    fun level(): Int {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (sqrt(amp / 32767f) * 100).toInt().coerceIn(0, 100)
    }

    /** Stops and finalises the file. Returns false if the recording couldn't be saved (e.g. far too short). */
    fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        return try {
            r.stop(); true
        } catch (e: RuntimeException) {
            false
        } finally {
            r.release()
        }
    }

    fun release() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
    }
}

/** Plays a local audio file with seeking and speed control. */
class StoryPlayer {
    private var player: MediaPlayer? = null
    var onCompleted: (() -> Unit)? = null

    val isPlaying get() = runCatching { player?.isPlaying == true }.getOrDefault(false)
    val positionMs get() = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    val durationMs get() = runCatching { player?.duration ?: 0 }.getOrDefault(0)

    fun load(file: File) {
        release()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { onCompleted?.invoke() }
            prepare()
        }
    }

    fun play(speed: Float = 1f) {
        val p = player ?: return
        runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) } // setting a speed also starts playback
        if (!p.isPlaying) p.start()
    }

    fun pause() = runCatching { if (player?.isPlaying == true) player?.pause() }

    fun seekTo(ms: Int) = runCatching { player?.seekTo(ms.coerceIn(0, durationMs)) }

    fun setSpeed(speed: Float) {
        val p = player ?: return
        val wasPlaying = p.isPlaying
        runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) }
        if (!wasPlaying) runCatching { p.pause() }
    }

    fun release() {
        player?.release()
        player = null
    }
}

/** Squeezes many loudness samples into [count] bars for display or upload. */
fun downsampleWaveform(samples: List<Int>, count: Int = 100): List<Int> {
    if (samples.isEmpty()) return emptyList()
    if (samples.size <= count) return samples
    val bucket = samples.size.toFloat() / count
    return List(count) { i ->
        val from = (i * bucket).toInt()
        val to = ((i + 1) * bucket).toInt().coerceAtMost(samples.size).coerceAtLeast(from + 1)
        samples.subList(from, to).max()
    }
}

/** Decorative bars for recordings that have no saved waveform (e.g. uploaded files). Same id -> same shape. */
fun placeholderWaveform(seed: String, count: Int = 64): List<Int> {
    var x = seed.hashCode().toLong() and 0xffffffffL
    return List(count) {
        x = (x * 1103515245L + 12345L) and 0x7fffffffL
        30 + (x % 60).toInt()
    }
}

fun formatDuration(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** "15 min", "45 sec", "1 hr 5 min" for lists. */
fun formatLength(totalSec: Int): String = when {
    totalSec < 60 -> "$totalSec sec"
    totalSec < 3600 -> "${(totalSec + 30) / 60} min"
    else -> "${totalSec / 3600} hr ${(totalSec % 3600) / 60} min"
}
