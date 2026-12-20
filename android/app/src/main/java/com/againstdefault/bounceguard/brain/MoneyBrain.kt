package com.againstdefault.bounceguard.brain

import android.content.Context
import kotlinx.coroutines.flow.first
import android.os.SystemClock
import android.util.Log
import com.againstdefault.bounceguard.engine.BrainCall
import com.againstdefault.bounceguard.engine.RuleRouter
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SessionConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Our fine-tuned FunctionGemma 270M, running on the phone with LiteRT-LM (build spec 7).
 * It turns a question into one action; the engines compute every number. If the model can't load,
 * simple keyword rules answer instead, so the app always works.
 */
@OptIn(com.google.ai.edge.litertlm.ExperimentalApi::class)
@Singleton
class MoneyBrain @Inject constructor(@ApplicationContext private val context: Context) {
    sealed interface State {
        data object NotLoaded : State
        data object Loading : State
        data class Ready(val loadMillis: Long) : State
        data class Unavailable(val reason: String) : State
    }

    /** [stats]: tokens read and written, and their speed, for the stats panel. */
    data class Answer(val call: BrainCall, val raw: String, val millis: Long, val fromModel: Boolean, val modelRan: Boolean = false, val stats: String = "")

    /** The last answer, for the Stats screen. */
    @Volatile var last: Answer? = null
        private set
    private val _state = MutableStateFlow<State>(State.NotLoaded)
    val state: StateFlow<State> = _state
    private val lock = Mutex()
    private var engine: Engine? = null
    private val prompt by lazy {
        // a prompt file next to the model (pushed for testing) wins over the one in the APK
        val override = File(context.filesDir, "brain/prompt.json")
        JSONObject(if (override.exists()) override.readText() else context.assets.open("brain/prompt.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    /** Copies the model out of the APK once (the runtime needs a file path) and loads it. */
    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (engine != null) return@withLock
            _state.value = State.Loading
            var t = SystemClock.elapsedRealtime()
            runCatching {
                val file = File(context.filesDir, "brain/$MODEL")
                // the model ships inside the APK; a file already on the phone (pushed for testing) is used as is
                val size = runCatching { context.assets.openFd("brain/$MODEL").use { it.length } }.getOrNull()
                // re-copy after every app update: two trained models can have exactly the same size
                val built = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
                val prefs = context.getSharedPreferences("bg_brain", Context.MODE_PRIVATE)
                if (size != null && (!file.exists() || file.length() != size || prefs.getLong("copiedFor", 0) != built)) {
                    prefs.edit().putLong("copiedFor", built).apply()
                    file.parentFile?.mkdirs()
                    context.assets.open("brain/$MODEL").use { i -> file.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
                }
                check(file.exists()) { "model file missing" }
                t = SystemClock.elapsedRealtime()   // load time only: the one-time copy after an install is not counted
                Engine(EngineConfig(modelPath = file.absolutePath, backend = Backend.CPU(4), maxNumTokens = 1024, cacheDir = context.cacheDir.absolutePath))
                    .also { it.initialize() }
            }.onSuccess {
                engine = it
                _state.value = State.Ready(SystemClock.elapsedRealtime() - t)
            }.onFailure {
                Log.w("MoneyBrain", "model not available", it)
                _state.value = State.Unavailable(it.message ?: it.javaClass.simpleName)
            }
        }
    }

    /** Understands one question. Uses the model when it is ready, else the keyword rules. */
    /** [private]: an SMS body: never logged, never kept as the last answer shown in Stats (SMS text is never stored). */
    suspend fun understand(query: String, private: Boolean = false): Answer = withContext(Dispatchers.Default) {
        val t = SystemClock.elapsedRealtime()
        // asked while the model is still loading (e.g. right after the app opens): wait for it, up to 15 s, instead of
        // answering with the keyword rules
        if (engine == null && _state.value !is State.Unavailable)
            kotlinx.coroutines.withTimeoutOrNull(15_000) { _state.first { it is State.Ready || it is State.Unavailable } }
        val e = engine
        if (e != null) {
            var stats = ""
            val raw = lock.withLock {
                runCatching {
                    e.createSession(SessionConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 0), maxOutputTokens = 64, applyPromptTemplate = false)).use { s ->
                        s.generateContent(listOf(InputData.Text(prompt.getString("prefix") + query.trim() + prompt.getString("suffix")))).also {
                            runCatching { s.getBenchmarkInfo() }.getOrNull()?.let { b ->
                                stats = "read ${b.lastPrefillTokenCount} tokens at ${b.lastPrefillTokensPerSecond.toInt()}/s, wrote ${b.lastDecodeTokenCount} at ${b.lastDecodeTokensPerSecond.toInt()}/s"
                            }
                        }
                    }
                }.getOrElse { Log.w("MoneyBrain", "generate failed", it); "" }
            }
            Log.i("MoneyBrain", "q=\"${if (private) "(SMS, not logged)" else query}\" -> \"$raw\" in ${SystemClock.elapsedRealtime() - t} ms; $stats")
            BrainCall.parse(raw)?.let { return@withContext Answer(guard(checkAmount(it, query), query, private), raw, SystemClock.elapsedRealtime() - t, true, true, stats).also { a -> if (!private) last = a } }
            return@withContext Answer(guard(RuleRouter.route(query), query, private), raw, SystemClock.elapsedRealtime() - t, false, true, stats).also { a -> if (!private) last = a }
        }
        Answer(guard(RuleRouter.route(query), query, private), "", SystemClock.elapsedRealtime() - t, false)
    }

    /**
     * Amounts are numbers, and numbers never come from the AI: when the question has a clearly written amount
     * ("2k", "₹15,000", "15 thousand"), plain code reads it and wins over the model's copy of it.
     */
    private fun checkAmount(c: BrainCall, query: String): BrainCall {
        if (c.name == "record_transaction") return c     // SMS are full of numbers; the model reads those at 100% on the test set
        val key = listOf("amount", "target_amount").firstOrNull { it in c.args } ?: return c
        val written = RuleRouter.amount(query) ?: return c
        val model = c.number(key)
        // the model's amount stands when it is one of the amounts actually said ("25 ko 2000 kharch" → 2000, not the first number 25)
        if (model != null && Math.round(model * 100) in com.againstdefault.bounceguard.ask.Answers.amountsIn(query)) return c
        return if (model == null || Math.round(model) != written) c.copy(args = c.args + (key to written)) else c
    }

    /**
     * The model proposes, the words decide when they clearly disagree (CallGuard, measured offline on spoken questions:
     * no question it got right is changed). SMS reading is left alone.
     */
    private fun guard(c: BrainCall, query: String, private: Boolean): BrainCall {
        if (private) return c
        val g = com.againstdefault.bounceguard.engine.CallGuard.check(c, query,
            RuleRouter.amount(com.againstdefault.bounceguard.engine.NumberWords.toDigits(query)) != null)
        if (g.name != c.name) Log.i("MoneyBrain", "guard: ${c.name} -> ${g.name}")
        return g
    }

    companion object { const val MODEL = "bounceguard-brain.litertlm" }
}
