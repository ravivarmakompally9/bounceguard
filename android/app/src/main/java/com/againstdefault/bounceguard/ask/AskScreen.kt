package com.againstdefault.bounceguard.ask

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.brain.MoneyBrain
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.IconSquare
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import com.againstdefault.bounceguard.voice.IndicVoice
import com.againstdefault.bounceguard.voice.Listener
import com.againstdefault.bounceguard.voice.Speaker


/** "Ask anything", voice-first: one big mic, the spoken language is detected (te/hi/en), answers are spoken by default. Typing still works. */
@Composable
fun AskScreen(s: Snapshot?, brain: MoneyBrain, onClose: () -> Unit, prefill: String? = null, onOpen: (String) -> Unit = {}, startLog: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // the typing field (TextFieldValue so a fix can put the cursor at the end); setInput() for every change from code
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val input = field.text
    fun setInput(t: String) { field = TextFieldValue(t, TextRange(t.length)) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    /** Puts the cursor in the typing field and opens the keyboard (two failed listens, a tapped chip, "+" on Transactions). */
    fun focusField() { runCatching { focus.requestFocus() }; keyboard?.show() }
    // failed listens in a row: after two, the keyboard opens by itself (spec 8)
    var misses by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<MoneyBrain.Answer, AskAnswer>?>(null) }
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var speaking by remember { mutableStateOf(false) }
    // voice-first: the app detects the spoken language itself; the app language only breaks a tie
    val prefs = remember { ctx.getSharedPreferences("bg_state", android.content.Context.MODE_PRIVATE) }
    val lang = s?.profile?.language ?: "te"
    var heardLang by remember { mutableStateOf<String?>(null) }
    // the text the mic heard: asking it again (even with Ask) keeps the spoken language; any other text is judged by its words
    var heardText by remember { mutableStateOf<String?>(null) }
    // spoken answers ("voiceovers") are on by default; the switch is remembered
    var voiceOn by remember { mutableStateOf(prefs.getBoolean("voiceAnswers", true)) }
    LaunchedEffect(s) { s?.let { snap -> Listener.names = (snap.bills.map { it.name } + snap.profile.goals.map { it.name } + listOf("Netflix", "Bajaj", "CULTFIT")).distinct() } }
    val speaker = remember { Speaker(ctx) { speaking = it } }
    DisposableEffect(Unit) { onDispose { Listener.stop(); speaker.shutdown() } }
    // load the listening model and the voice in the background, so the first question has no wait
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Listener.warmUp(ctx, "te"); Listener.warmUp(ctx, "hi"); IndicVoice.warmUp(ctx, if (lang == "hi") "hi" else "te") } }

    /** Speaks the answer in its own language (the one it was asked in): Telugu/Hindi with our voices, English with the phone's. */
    fun say(a: AskAnswer) {
        val stop = if (a.lang == "hi") "। " else ". "
        val parts = (listOf(a.title) + a.body.lines() + listOfNotNull(a.safeDate))
            .map { it.trim().trimEnd('.', '।', '…', ':') }.filter { it.isNotEmpty() }
        speaker.speak(a.lang, parts.joinToString(stop) + stop.trim())
    }

    /** [heard] is the language the mic detected; typed or tapped questions pass null and are judged by their words. */
    fun ask(q: String, spoken: Boolean = false, heard: String? = null) {
        if (q.isBlank() || busy) return
        val snap = s ?: run { Toast.makeText(ctx, at("Turn on demo mode first."), Toast.LENGTH_SHORT).show(); return }
        val qLang = (heard ?: heardLang?.takeIf { q == heardText } ?: Answers.languageOf(q)).let { if (it == "te" || it == "hi") it else "en" }
        if (heard == null && q != heardText) { heardLang = null; heardText = null }
        asked = q; busy = true; result = null
        scope.launch {
            val a = brain.understand(q)
            val ans = withContext(Dispatchers.Default) {
                CategoryAnswer.answer(a.call.name, a.call.number("amount") != null, q, snap, qLang) ?: Answers.build(a.call, snap, q, qLang)
            }
            result = a to ans
            busy = false
            if (spoken || voiceOn) say(ans)
        }
    }

    fun listen() {
        listening = true; speaker.stop()
        scope.launch {
            val heard = Listener.listenAuto(ctx, lang) { level = it }
            listening = false; level = 0f
            if (heard == null) {
                Toast.makeText(ctx, at("Didn't catch that. Tap the mic and speak."), Toast.LENGTH_SHORT).show()
                misses++
                if (misses >= 2) { misses = 0; focusField() }
            }
            else { misses = 0; heardLang = heard.lang; heardText = heard.text; setInput(heard.text); ask(heard.text, spoken = voiceOn, heard = heard.lang) }
        }
    }
    /** Yes on a confirm card: write it (cash, goal, profile, reminder), then answer from the fresh numbers. */
    fun confirm(p: Pending, l: String) {
        val snap = s ?: return
        if (busy) return
        busy = true; speaker.stop()
        scope.launch {
            val repo = com.againstdefault.bounceguard.widget.WidgetSync.repo(ctx)
            val before = repo.snapshot.value
            var doneP: Pending = p   // a plan change carries the saved choice on to the answer
            val ok = runCatching {
                when (p) {
                    is Pending.PlanPot -> {
                        // merge into this pay cycle's saved choice (keeps the other pot and the lock), like the plan screen's sliders
                        val day = java.time.LocalDate.ofEpochDay(p.salaryDayEpoch)
                        val saved = repo.answers.planChoice(day) ?: com.againstdefault.bounceguard.engine.PlanChoice()
                        val merged = if (p.pot == "goal") saved.copy(goalPot = p.amount) else saved.copy(bufferPot = p.amount)
                        repo.answers.setPlanChoice(day, merged); doneP = p.copy(choice = merged); true
                    }
                    is Pending.LogCash -> repo.logCash(p.amount, p.note)
                    is Pending.AddGoal -> { repo.answers.addGoal(com.againstdefault.bounceguard.data.BillAnswers.NewGoal(p.name, p.target, p.byEpochDay)); true }
                    is Pending.SetProfile -> { p.values.forEach { (k, v) -> repo.profileStore.set(k, v) }; (p.values["tone"] as? String)?.let { repo.answers.tone = it }; true }
                    is Pending.Reminder -> {
                        if (p.onSalary) repo.answers.addRule(p.text, p.amount)
                        else {
                            val demo = repo.demoMode.value
                            val at = if (demo || p.at == null) System.currentTimeMillis() + 10_000
                                else System.currentTimeMillis() + java.time.Duration.between(snap.now, p.at).toMillis()
                            (ctx.applicationContext as com.againstdefault.bounceguard.BounceGuardApplication).alertWatcher.scheduleRule(p.text, at, 40)
                            if (demo) Toast.makeText(ctx, at("The reminder rings in 10 seconds."), Toast.LENGTH_SHORT).show()
                        }
                        true
                    }
                }
            }.getOrDefault(false)
            val fresh = kotlinx.coroutines.withTimeoutOrNull(4000) { repo.snapshot.first { it != null && it !== before &&
                // a cash log must wait for the new row itself (the tick can come before Room's update)
                (p !is Pending.LogCash || it.ledger.txns.size > (before?.ledger?.txns?.size ?: 0)) } } ?: repo.snapshot.value ?: snap
            val ans = if (ok) withContext(Dispatchers.Default) { Answers.done(doneP, fresh, l) }
                else AskAnswer(AskAnswer.Tone.BAD, Answers.t(l, "Couldn't save", "సేవ్ కాలేదు", "सेव नहीं हुआ"),
                    Answers.t(l, "No account found to write this to. Turn on demo mode or read your bank SMS first.",
                        "దీన్ని రాయడానికి అకౌంట్ కనపడలేదు. ముందు డెమో మోడ్ ఆన్ చేయండి లేదా బ్యాంక్ SMS చదవనివ్వండి.",
                        "इसे लिखने के लिए अकाउंट नहीं मिला। पहले डेमो मोड चालू कीजिए या बैंक SMS पढ़ने दीजिए।"), lang = l)
            result = result?.let { it.first to ans }
            busy = false
            if (voiceOn) say(ans)
        }
    }

    // a question passed in (long-press "ask about this", or another screen): fill it in and ask once the data is there
    var prefillDone by remember { mutableStateOf(false) }
    val firstQuestion = remember { prefill }   // the shell clears its copy right away; keep the one we were opened with
    LaunchedEffect(firstQuestion, s != null) {
        if (!prefillDone && !firstQuestion.isNullOrBlank() && s != null) { prefillDone = true; setInput(firstQuestion); ask(firstQuestion) }
    }
    // "+" on Transactions: "Spent ₹" in the field, keyboard up, nothing asked until Send
    val firstLog = remember { startLog }
    LaunchedEffect(firstLog) { if (firstLog) { setInput(at("Spent ₹")); kotlinx.coroutines.delay(150); focusField() } }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else Toast.makeText(ctx, at("The microphone is needed to hear your question. You can still type."), Toast.LENGTH_LONG).show()
    }
    fun onMic() {
        when {
            listening -> Listener.stop()
            ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED -> listen()
            else -> micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    // voice-first layout (20 Dec redesign): back + voice toggle on top, one big mic in the middle,
    // example chips and a slim typing field at the bottom. The column fills the screen so the bottom stays down.
    val density = LocalDensity.current
    val win = LocalWindowInfo.current.containerSize.height
    val insets = WindowInsets.safeDrawing
    val minH = with(density) { (win - insets.getTop(density) - insets.getBottom(density)).coerceAtLeast(0).toDp() - 44.dp }.coerceAtLeast(0.dp)
    fun toggleVoice() { voiceOn = !voiceOn; prefs.edit().putBoolean("voiceAnswers", voiceOn).apply(); if (!voiceOn) speaker.stop() }

    Column(Modifier.fillMaxWidth().heightIn(min = minH), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // top: back only, plus the small "heard in" pill and the voice on/off icon
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconSquare("back", "Close", onClose)
                Spacer(Modifier.weight(1f))
                heardLang?.let { com.againstdefault.bounceguard.ui.components.Pill(at("Heard in {0}", when (it) { "te" -> "తెలుగు"; "hi" -> "हिंदी"; else -> "English" }), dot = Bg.Accent) }
                Box(Modifier.size(44.dp).background(if (voiceOn) Bg.AccentSoft else Bg.White, RoundedCornerShape(14.dp))
                    .border(1.dp, if (voiceOn) Bg.AccentSoft else Bg.Line, RoundedCornerShape(14.dp))
                    .semantics { contentDescription = if (voiceOn) at("Voice on") else at("Voice off") }.pressable(::toggleVoice),
                    contentAlignment = Alignment.Center) { BgIcon(if (voiceOn) "speaker" else "speaker_off", if (voiceOn) Bg.AccentDeep else Bg.Muted, 22.dp) }
            }
            // centre: the big mic (the whole point of this screen)
            val hasAnswer = result != null || busy
            val micSize by animateDpAsState(if (hasAnswer) 96.dp else 200.dp, tween(350), label = "mic")
            val t = rememberInfiniteTransition(label = "orb")
            val pulse by t.animateFloat(1f, 1.06f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
            val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400)), label = "ring")
            // idle: slow concentric rings so the waiting orb feels alive
            val idle by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = androidx.compose.animation.core.LinearEasing)), label = "idle")
            Spacer(Modifier.height(if (hasAnswer) 0.dp else 8.dp))
            Box(Modifier.fillMaxWidth().height(micSize * 1.4f), contentAlignment = Alignment.Center) {
                if (!listening && !hasAnswer) for (i in 0 until 3) {
                    val ph = (idle + i / 3f) % 1f
                    Box(Modifier.size(micSize).graphicsLayer { val k = 1f + ph * 0.38f; scaleX = k; scaleY = k; alpha = (1f - ph) * 0.28f }
                        .background(Bg.Accent, CircleShape))
                }
                if (listening) {
                    // soft pulsing ring, and the level meter ring that grows with the voice
                    Box(Modifier.size(micSize).graphicsLayer { val k = 1f + ring * 0.45f; scaleX = k; scaleY = k; alpha = (1f - ring) * 0.5f }
                        .background(Bg.Accent, CircleShape))
                    Box(Modifier.size(micSize).scale(1.08f + (level * 3f).coerceAtMost(0.32f)).background(Bg.AccentSoft, CircleShape))
                }
                Box(Modifier.size(micSize).scale(if (busy) pulse else 1f)
                    .shadow(20.dp, CircleShape, ambientColor = Bg.Accent.copy(alpha = 0.40f), spotColor = Bg.Accent.copy(alpha = 0.40f))
                    .background(com.againstdefault.bounceguard.ui.components.AccentGradient, CircleShape)
                    .semantics { contentDescription = at("Tap and speak") }.pressable(::onMic),
                    contentAlignment = Alignment.Center) { BgIcon(if (listening) "stop" else "mic", Color.White, micSize * 0.36f, 2f) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (busy) { CircularProgressIndicator(Modifier.size(16.dp), color = Bg.Accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(when { listening -> at("Listening…"); busy -> at("Thinking…"); speaking -> at("Speaking…"); else -> at("Tap and speak") },
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = if (listening) Bg.AccentDeep else Bg.Soft)
            }
            // before a question: the examples as tappable cards in two columns (same order in every language, so icons go by position)
            if (!hasAnswer) Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val icons = listOf("wallet", "bills", "phone", "target")
                askExamples().take(4).withIndex().chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (i, q) -> ExampleCard(icons[i], q, asked == q) { setInput(q); ask(q) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            // a spoken question shows as a small "Heard: “…”" line (stand-in for a live transcript); a typed one as the question itself
            asked?.let { if (it == heardText) Text(at("Heard: “{0}”", it), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontFamily = Poppins,
                fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Bg.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                else Text("“$it”", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp, color = Bg.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            result?.let { (raw, ans) ->
                AnimatedVisibility(true, enter = fadeIn() + slideInVertically { it / 6 }) {
                    AnswerCard(ans, speaking, onHear = { if (speaking) speaker.stop() else say(ans) }, onAction = { speaker.stop(); onOpen(it) }, onYes = { confirm(it, ans.lang) },
                        onChange = { speaker.stop(); result = null; setInput(asked.orEmpty()) }, onOption = { q -> setInput(q); ask(q) },
                        onChip = { speaker.stop(); setInput(asked.orEmpty()); focusField() })
                }
                // offline proof, one tiny line
                val en = com.againstdefault.bounceguard.ui.i18n.I18n.lang == "en"
                val who = if (raw.fromModel) at("Money Brain") else at("Keyword rules")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BgIcon("chip", Bg.Muted, 14.dp); Spacer(Modifier.width(5.dp))
                    Text("$who${if (en) " · ${raw.call.name}" else ""} · ${raw.millis} ms · ${at("on this phone, offline")}",
                        fontFamily = Poppins, fontSize = 13.sp, color = Bg.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // bottom: the slim typing field (keyboard fallback)
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().height(54.dp).background(Bg.White, RoundedCornerShape(27.dp)).border(1.dp, Bg.Line, RoundedCornerShape(27.dp))
                .padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BgIcon("keyboard", Bg.Muted, 20.dp); Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (input.isEmpty()) Text(at("Type a question"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
                    BasicTextField(field, { field = it }, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { ask(field.text) }), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                }
                Box(Modifier.size(42.dp).background(if (input.isBlank()) Bg.Tint else Bg.Ink, CircleShape)
                    .semantics { contentDescription = at("Ask") }.pressable({ ask(field.text) }), contentAlignment = Alignment.Center) {
                    BgIcon("send", if (input.isBlank()) Bg.Muted else Color.White, 19.dp, 1.9f)
                }
            }
            if (result == null) {
                val st by brain.state.collectAsState()
                val line = when (val x = st) { is MoneyBrain.State.Ready -> "${at("Money Brain ready")} · ${x.loadMillis} ms · ${at("on this phone, offline")}"
                    MoneyBrain.State.Loading -> at("Loading the Money Brain…")
                    is MoneyBrain.State.Unavailable -> at("Money Brain not available: keyword rules answer instead"); else -> "" }
                if (line.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BgIcon("chip", Bg.Muted, 14.dp); Spacer(Modifier.width(5.dp))
                    Text(line, fontFamily = Poppins, fontSize = 13.sp, color = Bg.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** One example question as a card: icon tile + the question (two lines at most). */
@Composable
private fun androidx.compose.foundation.layout.RowScope.ExampleCard(icon: String, q: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.weight(1f).fillMaxHeight().shadow(6.dp, shape, ambientColor = Bg.Accent.copy(alpha = 0.16f), spotColor = Bg.Accent.copy(alpha = 0.16f))
        .background(if (on) Bg.AccentSoft else Bg.White, shape).border(1.dp, if (on) Bg.Accent else Bg.Line, shape).pressable(onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(34.dp).background(Bg.AccentSoft, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Accent, 18.dp, 2f) }
        Text(q, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, color = Bg.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The answer: a big status word or number, one line, the next step, chips and one button. Long lists fold behind a chevron. */
@Composable
private fun AnswerCard(a: AskAnswer, speaking: Boolean, onHear: () -> Unit, onAction: (String) -> Unit, onYes: (Pending) -> Unit, onChange: () -> Unit, onOption: (String) -> Unit,
                       onChip: () -> Unit = {}) {
    val (color, bg) = when (a.tone) { AskAnswer.Tone.GOOD -> Bg.SafeInk to Bg.SafeBg; AskAnswer.Tone.WARN -> Bg.WarnInk to Bg.WarnBg
        AskAnswer.Tone.BAD -> Bg.ShortInk to Bg.ShortBg; AskAnswer.Tone.INFO -> Bg.Ink to Bg.Tint }
    val icon = when (a.tone) { AskAnswer.Tone.GOOD -> "check"; AskAnswer.Tone.WARN -> "alert"; AskAnswer.Tone.BAD -> "close"; AskAnswer.Tone.INFO -> "sparkle" }
    val lines = a.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val first = lines.firstOrNull()
    // "body\nstep" answers show the step on a mint row; longer ones (lists, health actions) fold behind the chevron
    val step = if (lines.size == 2) lines.last() else null
    val middle = if (lines.size > 2) lines.drop(1) else emptyList()
    var more by remember(a) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().rise().shadow(8.dp, RoundedCornerShape(Bg.CardRadius), ambientColor = Bg.Ink.copy(alpha = 0.06f), spotColor = Bg.Ink.copy(alpha = 0.06f))
        .background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(bg, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, color, 22.dp, 2.2f) }
            Text(a.title, Modifier.weight(1f), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, color = color)
            Box(Modifier.size(38.dp).background(Bg.Tint, CircleShape).semantics { contentDescription = if (speaking) at("Stop") else at("Hear it") }.pressable(onHear),
                contentAlignment = Alignment.Center) { BgIcon(if (speaking) "stop" else "speaker", Bg.Ink, 18.dp) }
        }
        first?.let { Text(it, fontFamily = Poppins, fontSize = 16.sp, lineHeight = 22.sp, color = Bg.Soft, maxLines = if (more) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis) }
        if (more) middle.forEach { Text(it, fontFamily = Poppins, fontSize = 16.sp, lineHeight = 22.sp, color = Bg.Soft) }
        // chips (what it understood), small and dark; tap one to fix the question in the typing field (spec 7.6)
        if (a.chips.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            a.chips.forEach {
                Row(Modifier.background(Bg.Tint, RoundedCornerShape(50)).pressable(onChip).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    BgIcon("check", Bg.AccentDeep, 14.dp, 2.2f); Spacer(Modifier.width(4.dp))
                    Text(it, fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Bg.Ink, maxLines = 1)
                }
            }
        }
        // the next step: one short line on a mint row
        step?.let {
            Row(Modifier.fillMaxWidth().background(Bg.AccentSoft.copy(alpha = 0.55f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BgIcon("spark", Bg.AccentDeep, 18.dp)
                Text(it, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp, color = Bg.Ink,
                    maxLines = if (more) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            }
        }
        a.safeDate?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(30.dp).background(bg, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { BgIcon("calendar", color, 16.dp) }
                Text(it, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // a long answer (lists) folds behind a small chevron
        if (middle.isNotEmpty()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(34.dp).background(Bg.Tint, CircleShape).pressable({ more = !more }).graphicsLayer { rotationZ = if (more) 180f else 0f },
                contentAlignment = Alignment.Center) { BgIcon("down", Bg.Ink, 18.dp) }
        }
        // tappable questions (clarify)
        if (a.options.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            a.options.forEach { q ->
                Row(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).pressable({ onOption(q) }).padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(q, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                    BgIcon("chev", Bg.Muted, 16.dp)
                }
            }
        }
        // confirm card: nothing is written until Yes
        a.confirm?.let { p ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(50.dp).background(Bg.ButtonBrush, RoundedCornerShape(Bg.ButtonRadius)).pressable({ onYes(p) }), contentAlignment = Alignment.Center) {
                    Text(Answers.t(a.lang, "Yes", "అవును", "हाँ"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White)
                }
                Box(Modifier.weight(1f).height(50.dp).background(Bg.White, RoundedCornerShape(Bg.ButtonRadius)).border(1.dp, Bg.Line, RoundedCornerShape(Bg.ButtonRadius)).pressable(onChange),
                    contentAlignment = Alignment.Center) {
                    Text(Answers.t(a.lang, "Change", "మార్చండి", "बदलें"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                }
            }
        }
        // the next screen for this answer
        if (a.confirm == null) a.action?.let { (label, target) ->
            Row(Modifier.fillMaxWidth().height(50.dp).background(Bg.ButtonBrush, RoundedCornerShape(Bg.ButtonRadius)).pressable({ onAction(target) }),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp)); BgIcon("chev", Color.White, 16.dp, 2f)
            }
        }
    }
}
