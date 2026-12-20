package com.againstdefault.bounceguard.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import java.io.File
import java.util.Locale

/**
 * Speaks a line with an offline Android voice: the speech is written to a file in app storage and played by the app
 * (newer Android can mute the background voice service). Languages without an offline voice show a short note.
 */
class Speaker(private val context: Context, private val onState: (Boolean) -> Unit = {}) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context, this)
    private var ready = false
    private var pending: Pair<String, String>? = null
    private var player: MediaPlayer? = null

    override fun onInit(status: Int) { ready = status == TextToSpeech.SUCCESS; pending?.let { (l, t) -> pending = null; speak(l, t) } }

    fun speak(lang: String, text: String) {
        // Telugu and Hindi: our own offline voices (padmavathi, rohan)
        if (IndicVoice.supports(lang)) {
            stop()
            val id = ++streamId
            val main = android.os.Handler(context.mainLooper)
            main.post { onState(true) }
            Thread {
                val ok = IndicVoice.stream(context, lang, text, AudioAttributes.USAGE_MEDIA) { streamId != id }
                main.post { if (streamId == id) onState(false); if (!ok) Toast.makeText(context, "Couldn't speak this line. The words are on screen.", Toast.LENGTH_SHORT).show() }
            }.start()
            return
        }
        if (!ready) { pending = lang to text; return }
        val loc = when (lang) { "te" -> Locale("te", "IN"); "hi" -> Locale("hi", "IN"); else -> Locale("en", "IN") }
        val voice = tts.voices?.filter { it.locale.language == loc.language && !it.isNetworkConnectionRequired &&
            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }?.maxByOrNull { it.quality }
        if (voice == null) { Toast.makeText(context, "No offline voice for this language on this phone yet. The words are on screen.", Toast.LENGTH_LONG).show(); return }
        tts.voice = voice
        stop()
        val f = File(context.cacheDir, "say_$lang.wav")
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            @Deprecated("Deprecated in Java") override fun onError(id: String?) {}
            override fun onDone(id: String?) {
                android.os.Handler(context.mainLooper).post {
                    player = MediaPlayer().apply {
                        setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        setDataSource(f.absolutePath); prepare(); setOnCompletionListener { onState(false) }; start()
                    }
                    onState(true)
                }
            }
        })
        tts.synthesizeToFile(com.againstdefault.bounceguard.engine.SpeechText.forSpeech(lang, text), null, f, "say")
    }

    private fun play(f: File) {
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            setDataSource(f.absolutePath); prepare(); setOnCompletionListener { onState(false) }; start()
        }
        onState(true)
    }

    @Volatile private var streamId = 0

    fun stop() {
        streamId++; runCatching { player?.stop(); player?.release() }; player = null; onState(false)
    }
    fun shutdown() { stop(); tts.shutdown() }
}
