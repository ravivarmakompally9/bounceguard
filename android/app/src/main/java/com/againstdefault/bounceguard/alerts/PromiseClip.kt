package com.againstdefault.bounceguard.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** The user's 10-second promise ("this money is for the bike EMI"), played at the start of the call (spec 8.2 step 4). */
object PromiseClip {
    private const val MAX_MS = 10_000
    private var recorder: MediaRecorder? = null
    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun file(context: Context) = File(context.filesDir, "promise.m4a")
    fun exists(context: Context) = file(context).let { it.exists() && it.length() > 0 }

    fun seconds(context: Context): Int = runCatching {
        MediaPlayer().run { setDataSource(file(context).absolutePath); prepare(); val d = duration; release(); (d + 500) / 1000 }
    }.getOrDefault(0)

    fun start(context: Context) {
        stop()
        val f = file(context)
        recorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44100); setAudioEncodingBitRate(96_000)
            setMaxDuration(MAX_MS)
            setOutputFile(f.absolutePath)
            setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stop() }
            prepare(); start()
        }
        _recording.value = true
    }

    fun stop() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
        if (_recording.value) { _recording.value = false; _version.value++ }
    }

    fun delete(context: Context) { stop(); file(context).delete(); _version.value++ }

    /** Plays the clip; calls [onDone] when it ends (or at once if there is none). */
    fun play(context: Context, onDone: () -> Unit): MediaPlayer? {
        if (!exists(context)) { onDone(); return null }
        return runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(file(context).absolutePath); prepare()
                setOnCompletionListener { onDone() }
                start()
            }
        }.getOrElse { onDone(); null }
    }
}
