package com.againstdefault.bounceguard.voice

import android.content.Context
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import com.againstdefault.bounceguard.engine.SpeechText

/**
 * Our own offline voices (sherpa-onnx 1.13.8, Piper VITS): Telugu "padmavathi" (female) and Hindi "rohan" (male).
 * English keeps the phone's offline en-IN voice. The models ship in assets/voice; espeak-ng's pronunciation data
 * (te, hi and en only) is copied to app storage once, because the library needs a real folder for it.
 */
object IndicVoice {
    private val voices = HashMap<String, OfflineTts>()
    @Volatile var lastMillis: Long = 0; private set

    fun supports(lang: String) = lang == "te" || lang == "hi"

    @Synchronized private fun tts(context: Context, lang: String): OfflineTts = voices.getOrPut(lang) {
        val data = espeakDir(context)
        OfflineTts(context.assets, OfflineTtsConfig(model = OfflineTtsModelConfig(
            vits = OfflineTtsVitsModelConfig(model = "voice/tts-$lang/model.onnx", tokens = "voice/tts-$lang/tokens.txt", dataDir = data.absolutePath),
            numThreads = 4)))
    }

    /** Loads the voice ahead of time so the first reply has no delay. */
    fun warmUp(context: Context, lang: String) { if (supports(lang)) runCatching { tts(context, lang) } }

    /** Writes the spoken line to a WAV file and returns it (call off the main thread). */
    fun synth(context: Context, lang: String, text: String, out: File): File? = runCatching {
        val t = SystemClock.elapsedRealtime()
        val audio = tts(context, lang).generate(SpeechText.forSpeech(lang, text), 0, 0.95f)
        lastMillis = SystemClock.elapsedRealtime() - t
        if (audio.samples.isEmpty() || !audio.save(out.absolutePath)) null else out
    }.getOrNull()

    /**
     * Speaks while it generates: each sentence plays as soon as it is ready (AudioTrack stream), so the first words
     * come out in well under a second instead of after the whole reply is made. Call off the main thread; returns
     * false if nothing could be spoken. [stop] ends it early.
     */
    fun stream(context: Context, lang: String, text: String, usage: Int, stop: () -> Boolean = { false }): Boolean = runCatching {
        val t = tts(context, lang)
        val track = android.media.AudioTrack.Builder()
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(usage).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(android.media.AudioFormat.Builder().setEncoding(android.media.AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(t.sampleRate())
                .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(t.sampleRate() * 4).setTransferMode(android.media.AudioTrack.MODE_STREAM).build()
        val start = SystemClock.elapsedRealtime(); var first = true; var written = 0
        track.play()
        // a real class, not a lambda: the native library looks up invoke([F) on the callback object by name
        val onChunk = object : (FloatArray) -> Int {
            override fun invoke(chunk: FloatArray): Int {
                if (first) { lastMillis = SystemClock.elapsedRealtime() - start; first = false }
                return if (stop()) 0 else { track.write(chunk, 0, chunk.size, android.media.AudioTrack.WRITE_BLOCKING); written += chunk.size; 1 }
            }
        }
        t.generateWithCallback(SpeechText.forSpeech(lang, text), 0, 0.95f, onChunk)
        // let the last sentence finish, then release
        if (!stop()) Thread.sleep((written.toLong() * 1000 / t.sampleRate() - (SystemClock.elapsedRealtime() - start)).coerceIn(0, 30_000) + 200)
        track.stop(); track.release()
        android.util.Log.i("IndicVoice", "$lang: first words after $lastMillis ms, ${written / t.sampleRate()} s spoken, total ${SystemClock.elapsedRealtime() - start} ms")
        written > 0
    }.getOrDefault(false)

    private fun espeakDir(context: Context): File {
        val dir = File(context.filesDir, "espeak-ng-data")
        if (File(dir, ".done").exists()) return dir
        fun copy(asset: String, to: File) {
            val kids = context.assets.list(asset).orEmpty()
            if (kids.isEmpty()) { to.parentFile?.mkdirs(); context.assets.open(asset).use { i -> to.outputStream().use { o -> i.copyTo(o) } } }
            else kids.forEach { copy("$asset/$it", File(to, it)) }
        }
        copy("voice/espeak-ng-data", dir)
        File(dir, ".done").writeText("1")
        return dir
    }
}
