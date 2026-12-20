package com.againstdefault.bounceguard.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.againstdefault.bounceguard.engine.HeardText
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Offline voice input (build step 8): Shruti speech-to-text (Udgam Labs, Apache-2.0) via sherpa-onnx.
 * One model per language; each also understands English and English words inside Telugu/Hindi
 * ("మీ bike EMI…"), which is the form the Money Brain was trained on. The language comes from the
 * app setting, never auto-detect (auto-detect hears Indian English as Telugu/Hindi).
 */
object Listener {
    private const val RATE = 16_000
    private val recognizers = HashMap<String, OfflineRecognizer>()
    @Volatile var lastMillis: Long = 0; private set
    /** Which listener produced the last text, and what each one heard (shown in Stats, kept on the phone only). */
    @Volatile var lastEngine: String = ""; private set
    @Volatile var lastRaw: String = ""; private set
    @Volatile private var stopAsked = false
    /** Languages the phone's on-device recogniser has installed ("te-IN", "hi-IN", "en-IN"), checked once. */
    @Volatile var onDevice: Set<String>? = null; private set

    /**
     * Telugu and Hindi: AI4Bharat IndicConformer (MIT), one model per language. On 60 real FLEURS speakers it got half
     * Shruti's letter errors (Telugu CER 8.1 vs 16.3, Hindi 7.4 vs 11.6). It writes English words in Telugu/Hindi script
     * ("బైక్", "ఎస్బిఐ"), which HeardText and the Money Brain (round 4, trained on its output) understand.
     * English: the phone's on-device en-IN recogniser when installed; otherwise the Telugu model.
     */
    private fun modelLang(lang: String) = if (lang == "hi") "hi" else "te"

    @Synchronized private fun recognizer(context: Context, lang: String): OfflineRecognizer = recognizers.getOrPut(modelLang(lang)) {
        val d = "voice/stt-${modelLang(lang)}"
        OfflineRecognizer(context.assets, OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80, dither = 0f),
            modelConfig = OfflineModelConfig(nemo = com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig("$d/model.int8.onnx"),
                tokens = "$d/tokens.txt", numThreads = 4)))
    }

    fun warmUp(context: Context, lang: String) {
        Log.i("Listener", "warm-up $lang start")
        checkOnDevice(context)
        val t0 = SystemClock.elapsedRealtime()
        runCatching { recognizer(context, lang) }.onSuccess { Log.i("Listener", "listener $lang loaded in ${SystemClock.elapsedRealtime() - t0} ms") }
            .onFailure { Log.w("Listener", "listener did not load", it) }
        // developer self-check: a 16 kHz test clip placed in app storage (adb run-as) is transcribed once and logged
        (if (lang == "hi") listOf("hi", "en") else listOf(lang)).map { java.io.File(context.filesDir, "voice_selftest_$it.wav") }.filter { it.exists() }.forEach { f ->
            runCatching {
                val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.position(44)
                val pcm = FloatArray(b.remaining() / 2) { b.short / 32768f }
                val t = SystemClock.elapsedRealtime()
                val heard = kotlinx.coroutines.runBlocking { transcribeAuto(context, pcm, lang) }
                Log.i("Listener", "self-test (auto, file ${f.name}): ${pcm.size / RATE}s audio in ${SystemClock.elapsedRealtime() - t} ms → ${heard?.lang}: ${heard?.text}")
            }.onFailure { Log.w("Listener", "self-test failed", it) }
        }
    }

    fun stop() { stopAsked = true }

    /**
     * Records until [stop], 2 s of quiet after speech, or 10 s; then turns the speech into text.
     * Needs RECORD_AUDIO. Returns null if nothing was said.
     */
    /** What was heard and which language it was spoken in. */
    data class Heard(val text: String, val lang: String)

    /**
     * Voice-first listening with no language buttons: records once, runs the Telugu and Hindi listeners (and the phone's
     * on-device recogniser for English, and for Hindi when installed) on the same audio, and keeps the one that heard
     * real words of its language. A Telugu sentence heard by the Hindi model comes out as Devanagari nonsense, and the
     * other way round, so "how many words are real" picks the language (measured in model/voice/lid.py).
     */
    suspend fun listenAuto(context: Context, fallbackLang: String, onLevel: (Float) -> Unit = {}): Heard? = withContext(Dispatchers.Default) {
        val samples = record(onLevel) ?: return@withContext null
        if (keepRecordings(context)) saveTest(context, "auto", samples)
        transcribeAuto(context, samples, fallbackLang)
    }

    /** The detection step on its own (also used by the developer self-check). */
    suspend fun transcribeAuto(context: Context, samples: FloatArray, fallbackLang: String): Heard? = withContext(Dispatchers.Default) {
        val t = SystemClock.elapsedRealtime()
        val dev = onDevice.orEmpty()
        val texts = coroutineScope {
            val te = async { runCatching { shrutiText(context, "te", samples) }.getOrNull() }
            val hiLocal = async { runCatching { shrutiText(context, "hi", samples) }.getOrNull() }
            val hiGoogle = async { if ("hi-IN" in dev) withTimeoutOrNull(8_000) { onDeviceText(context, "hi", samples) } else null }
            val en = async { if ("en-IN" in dev) withTimeoutOrNull(8_000) { onDeviceText(context, "en", samples) } else null }
            mapOf("te" to te.await(), "hi" to (hiGoogle.await()?.takeIf { it.isNotBlank() } ?: hiLocal.await()), "en" to en.await())
        }
        lastMillis = SystemClock.elapsedRealtime() - t
        val te = texts["te"].orEmpty(); val hi = texts["hi"].orEmpty(); val google = texts["en"]
        val ct = coverage(context, te, "te"); val ch = coverage(context, hi, "hi")
        // English: both Indic listeners write English speech as English words in their own script ("హౌ ఈజ్ మై", "वॉट इज"). Their
        // share of the heard words (lid_en_te / lid_en_hi, built from English training clips) against real Telugu/Hindi words decides.
        // Measured on 317 unseen clips in model/voice/lid_en_eval.py: English 69/77, Telugu 89/95, Hindi 86/89, Tenglish 28/29, Hinglish 25/27.
        val ent = coverage(context, te, "en_te"); val enh = coverage(context, hi, "en_hi")
        val enScore = maxOf(ent, enh)
        if (te.isBlank() && hi.isBlank() && google.isNullOrBlank()) return@withContext null
        val best = when {
            enScore - maxOf(ct, ch) >= -0.2 && enScore > 0 -> "en"
            ct == ch -> if (fallbackLang == "hi") "hi" else "te"
            ct > ch -> "te"
            else -> "hi"
        }
        // the English words themselves: the phone's en-IN recogniser when it heard something, else the Indic text that sounded most English
        val text = when (best) { "en" -> google?.takeIf { it.isNotBlank() } ?: (if (enh > ent) hi else te); "te" -> te; else -> hi }
        lastEngine = "auto → $best" + if (best == "en") (if (!google.isNullOrBlank()) " (phone en-IN)" else " (Indic text)") else ""
        lastRaw = "te ${"%.2f".format(ct)}: $te | hi ${"%.2f".format(ch)}: $hi | en ${"%.2f".format(enScore)}: ${google ?: "-"}"
        Log.i("Listener", "auto: $lastRaw → $best in $lastMillis ms")
        text.takeIf { it.isNotBlank() }?.let { Heard(HeardText.clean(it, names), best) }
    }

    private val lexicons = HashMap<String, Set<String>>()
    @Synchronized private fun lexicon(context: Context, lang: String): Set<String> = lexicons.getOrPut(lang) {
        runCatching { org.json.JSONArray(context.assets.open("voice/lid_$lang.json").bufferedReader().readText()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }
            .getOrDefault(emptySet())
    }
    private fun coverage(context: Context, text: String, lang: String): Double {
        val words = text.lowercase().replace("\u200C", "").split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() && !it.all(Char::isDigit) }
        if (words.isEmpty()) return 0.0
        val lex = lexicon(context, lang)
        return words.count { it in lex }.toDouble() / words.size
    }

    @SuppressLint("MissingPermission")
    private suspend fun record(onLevel: (Float) -> Unit): FloatArray? = withContext(Dispatchers.Default) {
        stopAsked = false
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
        val pcm = ArrayList<Float>(RATE * 10)
        val buf = ShortArray(RATE / 10)   // 100 ms chunks
        var spoke = false; var quiet = 0
        try {
            rec.startRecording()
            while (isActive && !stopAsked && pcm.size < RATE * 10) {
                val n = rec.read(buf, 0, buf.size); if (n <= 0) continue
                var sum = 0.0
                for (i in 0 until n) { val f = buf[i] / 32768f; pcm.add(f); sum += f * f }
                val rms = sqrt(sum / n).toFloat(); onLevel(rms)
                if (rms > 0.02f) { spoke = true; quiet = 0 } else if (spoke && ++quiet >= 20) break
            }
        } finally { runCatching { rec.stop() }; rec.release() }
        if (!spoke || pcm.size < RATE / 3) null else pcm.toFloatArray()
    }

    /** One fixed language (kept for the Add-a-bill screen and tests). */
    @SuppressLint("MissingPermission")
    suspend fun listen(context: Context, lang: String, onLevel: (Float) -> Unit = {}): String? = withContext(Dispatchers.Default) {
        val samples = record(onLevel) ?: return@withContext null
        if (keepRecordings(context)) saveTest(context, lang, samples)
        val t = SystemClock.elapsedRealtime()
        // the same recording goes to both listeners at once; the phone's on-device recogniser wins when it has this language
        val (google, shruti) = coroutineScope {
            val g = async { if (tag(lang) in onDevice.orEmpty()) withTimeoutOrNull(8_000) { onDeviceText(context, lang, samples) } else null }
            val sh = async { runCatching { shrutiText(context, lang, samples) }.getOrNull() }
            g.await() to sh.await()
        }
        lastMillis = SystemClock.elapsedRealtime() - t
        lastEngine = if (!google.isNullOrBlank()) "Phone's on-device recogniser" else "IndicConformer"
        lastRaw = "on-device: ${google ?: "-"} | IndicConformer: ${shruti ?: "-"}"
        Log.i("Listener", "lang=$lang $lastRaw in $lastMillis ms")
        val heard = google?.takeIf { it.isNotBlank() } ?: shruti
        heard?.takeIf { it.isNotBlank() }?.let { HeardText.clean(it, names) }
    }

    /** Developer setting (Settings → hidden Stats): keep the last 40 recordings on this phone to measure listening accuracy. Off by default. */
    fun keepRecordings(context: Context) = context.getSharedPreferences("bg_state", Context.MODE_PRIVATE).getBoolean("keepVoiceTests", false)
    fun setKeepRecordings(context: Context, on: Boolean) {
        context.getSharedPreferences("bg_state", Context.MODE_PRIVATE).edit().putBoolean("keepVoiceTests", on).apply()
        if (!on) java.io.File(context.filesDir, "voice_tests").deleteRecursively()
    }
    fun savedCount(context: Context) = java.io.File(context.filesDir, "voice_tests").listFiles()?.size ?: 0

    private fun saveTest(context: Context, lang: String, samples: FloatArray) = runCatching {
        val dir = java.io.File(context.filesDir, "voice_tests").apply { mkdirs() }
        dir.listFiles()?.sortedBy { it.name }?.dropLast(39)?.forEach { it.delete() }
        val f = java.io.File(dir, "${System.currentTimeMillis()}_$lang.wav")
        val data = java.nio.ByteBuffer.allocate(44 + samples.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { data.putShort((it * 32767f).toInt().coerceIn(-32768, 32767).toShort()) }
        f.writeBytes(data.array())
    }

    /** Bill, merchant and goal names to match mis-heard words against ("netflics" → "Netflix"). */
    @Volatile var names: List<String> = emptyList()

    private fun shrutiText(context: Context, lang: String, samples: FloatArray): String? {
        val r = recognizer(context, lang)
        val stream = r.createStream()
        stream.acceptWaveform(samples, RATE)
        r.decode(stream)
        val text = r.getResult(stream).text.trim()
        stream.release()
        return text.ifBlank { null }
    }

    private fun tag(lang: String) = when (lang) { "te" -> "te-IN"; "hi" -> "hi-IN"; else -> "en-IN" }

    private fun intent(lang: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag(lang))
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

    /** Asks the phone which languages its on-device recogniser has installed (Android 13+). Never downloads anything. */
    fun checkOnDevice(context: Context) {
        if (onDevice != null || Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) { if (onDevice == null) onDevice = emptySet(); return }
        Handler(Looper.getMainLooper()).post {
            val found = HashSet<String>(); var left = 3
            listOf("te", "hi", "en").forEach { l ->
                val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                r.checkRecognitionSupport(intent(l), context.mainExecutor, object : RecognitionSupportCallback {
                    override fun onSupportResult(s: RecognitionSupport) {
                        Log.i("Listener", "on-device ${tag(l)}: installed=${s.installedOnDeviceLanguages} supported=${s.supportedOnDeviceLanguages} pending=${s.pendingOnDeviceLanguages}")
                        if (s.installedOnDeviceLanguages.any { it.equals(tag(l), true) || it.substringBefore('-') == l }) found += tag(l)
                        r.destroy(); if (--left == 0) onDevice = found
                    }
                    override fun onError(error: Int) { Log.i("Listener", "on-device ${tag(l)}: error $error"); r.destroy(); if (--left == 0) onDevice = found }
                })
            }
        }
    }

    /** Runs the phone's on-device recogniser on our own recording (fed through a pipe, Android 13+). */
    private suspend fun onDeviceText(context: Context, lang: String, samples: FloatArray): String? {
        if (Build.VERSION.SDK_INT < 33) return null
        val (read, write) = ParcelFileDescriptor.createPipe()
        val bytes = java.nio.ByteBuffer.allocate(samples.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        samples.forEach { bytes.putShort((it * 32767f).toInt().coerceIn(-32768, 32767).toShort()) }
        Thread { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(bytes.array()) } }.onFailure { Log.w("Listener", "on-device $lang: audio pipe write failed", it) } }.start()
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                var partial: String? = null
                fun done(text: String?, why: String) {
                    if (cont.isActive) { Log.i("Listener", "on-device $lang $why: ${text ?: "-"}"); r.destroy(); runCatching { read.close() }; cont.resume(text) }
                }
                fun best(b: Bundle?): String? {
                    val list = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val conf = b?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    Log.i("Listener", "on-device $lang results=${list?.size ?: "null"} ${list?.joinToString(" / ")} conf=${conf?.joinToString()}")
                    return list?.firstOrNull { it.isNotBlank() }
                }
                r.setRecognitionListener(object : RecognitionListener {
                    override fun onResults(b: Bundle) { done(best(b) ?: partial, "results") }
                    override fun onError(error: Int) { done(partial, "error $error") }
                    override fun onReadyForSpeech(p: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(v: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull { it.isNotBlank() }?.let { partial = it } }
                    override fun onSegmentResults(b: Bundle) { best(b)?.let { partial = listOfNotNull(partial, it).joinToString(" ") } }
                    override fun onEndOfSegmentedSession() { done(partial, "segments end") }
                    override fun onEvent(t: Int, b: Bundle?) {}
                })
                r.startListening(intent(lang)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE))
                cont.invokeOnCancellation { Log.i("Listener", "on-device $lang cancelled (timeout)"); Handler(Looper.getMainLooper()).post { r.destroy() } }
            }
        }
    }
}
