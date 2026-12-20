package com.againstdefault.bounceguard.onboarding

import com.againstdefault.bounceguard.ui.i18n.tr

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.againstdefault.bounceguard.brain.MoneyBrain
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.BrainCall
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.sms.DemoInbox
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import com.againstdefault.bounceguard.sms.SmsInbox
import com.againstdefault.bounceguard.ui.Fmt
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Switch
import com.againstdefault.bounceguard.ui.components.TouchRing
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.BgPage
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** The onboarding step lives outside the app's language key: picking a language redraws the app, and the flow must stay on that step. */
private val onboardingStep = androidx.compose.runtime.mutableIntStateOf(0)

/** Talk-to-Start (spec 9): welcome → language → trust → permissions + SMS scan → 8 questions → confirm → "your money in 30 seconds". */
@Composable
fun OnboardingFlow(repo: MoneyRepository, brain: MoneyBrain, snapshot: Snapshot?, onDone: () -> Unit) {
    var step by onboardingStep
    // SMS refused or nothing found: step 4 first shows manual entry, then the questions
    var manual by rememberSaveable { mutableStateOf(false) }
    BackHandler(step > 0) { step-- }
    TouchRing {
        BgPage {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (step > 0) Dots(step - 1, 6)
                AnimatedContent(step, transitionSpec = {
                    val fwd = targetState > initialState
                    (slideInHorizontally(tween(320)) { if (fwd) it / 4 else -it / 4 } + fadeIn(tween(320))) togetherWith fadeOut(tween(160))
                }, label = "onb", modifier = Modifier.weight(1f)) { st ->
                    when (st) {
                        0 -> WelcomeStep { step = 1 }
                        1 -> LanguageStep(repo) { step = 2 }
                        2 -> TrustStep(repo, onAllowed = { step = 3 }, onManual = { step = 3 })
                        3 -> PermissionsStep(repo, snapshot) { needsManual -> manual = needsManual; step = 4 }
                        4 -> if (manual) ManualEntryStep(repo, snapshot?.today ?: LocalDate.now()) { manual = false }
                             else QuestionsStep(repo, brain, snapshot) { step = 5 }
                        5 -> ConfirmStep(repo, snapshot) { step = 6 }
                        else -> ResultStep(snapshot) { repo.profileStore.onboarded = true; onboardingStep.intValue = 0; onDone() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dots(step: Int, n: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        repeat(n) { i -> Box(Modifier.height(6.dp).width(if (i == step) 26.dp else 6.dp).background(if (i <= step) Bg.Accent else Bg.Line, RoundedCornerShape(3.dp))) }
    }
}

private fun lang(repo: MoneyRepository) = (repo.profileStore.get("language") as? String) ?: "en"

// ---------------------------------------------------------------- 0. Welcome

/** First screen, before a language is picked: the orb, the name, one headline (with Telugu + Hindi under it), three pills, "Get started". */
@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val glow = rememberInfiniteTransition(label = "orb")
    val pulse by glow.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "pulse")
    // Headline in the current app language (English before a choice), the other two languages small under it.
    val lines = listOf(
        "en" to "Your money coach.\nOn your phone.",
        "te" to "మీ డబ్బు కోచ్. మీ ఫోన్‌లోనే.",
        "hi" to "आपका मनी कोच. आपके फ़ोन में.",
    )
    val cur = com.againstdefault.bounceguard.ui.i18n.I18n.lang.takeIf { c -> lines.any { it.first == c } } ?: "en"
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.7f))
        Box(Modifier.size(300.dp).rise(), contentAlignment = Alignment.Center) {
            // soft glow: a larger circle of low-alpha orange fading out (works on every Android version, unlike blur)
            Box(Modifier.size(300.dp).scale(pulse).background(androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Bg.Accent.copy(alpha = 0.34f), Bg.Accent.copy(alpha = 0.12f), Color.Transparent)), CircleShape))
            Box(Modifier.size(200.dp).shadow(28.dp, CircleShape, ambientColor = Bg.Accent, spotColor = Bg.Accent)
                .background(com.againstdefault.bounceguard.ui.components.AccentGradient, CircleShape))
        }
        Spacer(Modifier.height(18.dp))
        Text("BounceGuard", Modifier.rise(60), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.AccentDeep)
        Spacer(Modifier.height(6.dp))
        Text(lines.first { it.first == cur }.second, Modifier.rise(100), textAlign = TextAlign.Center, fontFamily = Playfair,
            fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, color = Bg.Ink, maxLines = 2)
        Spacer(Modifier.height(6.dp))
        lines.filter { it.first != cur }.forEach { (code, t) ->
            Text(if (code == "en") t.replace("\n", " ") else t, Modifier.rise(140), textAlign = TextAlign.Center, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted, maxLines = 1)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.rise(180), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("shield" to tr("Offline"), "mic" to tr("Voice"), "lock" to tr("Private")).forEach { (ic, label) ->
                Row(Modifier.background(Bg.White, CircleShape).border(1.dp, Bg.CardBorder, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BgIcon(ic, Bg.Accent, 15.dp)
                    Text(label, fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Bg.Ink)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("తెలుగు · हिंदी · English · offline", fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(tr("Get started"), Modifier.fillMaxWidth().rise(220), onClick = onNext)
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------- 1. Language

@Composable
private fun LanguageStep(repo: MoneyRepository, onNext: () -> Unit) {
    var sel by remember { mutableStateOf(lang(repo)) }
    val opts = listOf(Triple("te", "తె", "తెలుగు"), Triple("hi", "हि", "हिंदी"), Triple("en", tr("En"), tr("English")))
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_voice_assistant, 190.dp, Modifier.fillMaxWidth().rise())
        Spacer(Modifier.height(20.dp))
        Text(tr("BounceGuard"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Bg.Ink)
        Text(tr("Your money coach, living on this phone.\nNo internet. Your language."), textAlign = TextAlign.Center, fontFamily = Poppins, fontSize = 17.sp, color = Bg.Soft)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            opts.forEachIndexed { i, (code, glyph, name) ->
                val on = sel == code
                Column(Modifier.weight(1f).rise(60 + i * 60).shadow(if (on) 12.dp else 4.dp, RoundedCornerShape(20.dp))
                    .background(if (on) Bg.AccentSoft else Bg.White, RoundedCornerShape(20.dp)).border(if (on) 1.5.dp else 1.dp, if (on) Bg.Accent else Bg.CardBorder, RoundedCornerShape(20.dp))
                    .pressable({ sel = code; repo.profileStore.set("language", code) }).padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(52.dp).background(Bg.White, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Text(glyph, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Bg.Deep)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(name, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(when (sel) { "te" -> "కొనసాగించండి →"; "hi" -> "आगे बढ़ें →"; else -> tr("Continue →") }, Modifier.fillMaxWidth()) {
            repo.profileStore.set("language", sel); onNext()
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------- 2. Trust

@Composable
private fun TrustStep(repo: MoneyRepository, onAllowed: () -> Unit, onManual: () -> Unit) {
    val ctx = LocalContext.current
    val demo by repo.demoMode.collectAsState()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onAllowed() }
    val l = lang(repo)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_secure_login, 170.dp, Modifier.fillMaxWidth().rise())
        Spacer(Modifier.height(14.dp))
        Text(tr("Your SMS never leave\nthis phone."), textAlign = TextAlign.Center, fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, color = Bg.Ink)
        Spacer(Modifier.height(8.dp))
        Text(buildAnnotatedString { append(tr("BounceGuard has ")); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(tr("no internet permission")) }; append(tr(". Check it yourself in your phone's settings.")) },
            textAlign = TextAlign.Center, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().rise(80).shadow(10.dp, RoundedCornerShape(20.dp)).background(Bg.White, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
            listOf(tr("Reads only bank SMS, picked by sender"), tr("Keeps the numbers, deletes the text"), tr("Encrypted, and you can delete it all")).forEachIndexed { i, t ->
                val (ic, tile) = listOf("sms" to Bg.Tint, "check" to Bg.Tint, "lock" to Bg.Tint)[i]
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Bg.Line))
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(36.dp).background(tile, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { BgIcon(ic, Bg.Ink, 18.dp) }
                    Text(t, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(if (demo) tr("Use the sample SMS (demo)") else tr("Allow SMS"), Modifier.fillMaxWidth()) {
            if (demo) onAllowed() else ask.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
        }
        Text(tr("No thanks, I'll add bills by voice or by hand"), Modifier.padding(vertical = 14.dp).pressable(onManual), fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp, color = Bg.Ink)
        val scope = rememberCoroutineScope()
        if (!demo) Text(tr("Just looking? Use the sample data instead"), Modifier.padding(bottom = 8.dp).pressable({ scope.launch { repo.enterDemo(); onAllowed() } }),
            fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
    }
}

// ---------------------------------------------------------------- 3. Permissions + SMS scan

private data class Scan(val progress: Float, val title: String, val sub: String)

@Composable
private fun PermissionsStep(repo: MoneyRepository, snapshot: Snapshot?, onNext: (needsManual: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val demo by repo.demoMode.collectAsState()
    var scan by remember { mutableStateOf(Scan(0f, tr("Reading bank SMS…"), "")) }
    var refresh by remember { mutableIntStateOf(0) }
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val smsOk = demo || granted(Manifest.permission.READ_SMS)
    LaunchedEffect(smsOk, refresh) {
        if (!smsOk) { scan = Scan(0f, tr("SMS not allowed"), tr("Add accounts and bills by voice or by hand later")); return@LaunchedEffect }
        val raw = withContext(Dispatchers.IO) { if (demo) DemoInbox.load().toRawSms() else SmsInbox.last90Days(ctx) }
        val out = withContext(Dispatchers.IO) { if (demo) com.againstdefault.bounceguard.sms.SmsPipeline.run(raw) else repo.ingest(raw) }
        for (p in 1..10) { scan = scan.copy(progress = p / 10f, title = tr("Reading bank SMS · {0}%", p * 10)); kotlinx.coroutines.delay(80) }
        scan = Scan(1f, tr("Reading bank SMS · 100%"), tr("90 days · {0} bank SMS · ads ignored", out.bankSms))
    }
    val found = snapshot?.takeIf { !it.isEmpty }?.let { s ->
        val emis = s.bills.count { it.kind == BillKind.EMI }
        val others = s.bills.size - emis - s.bills.count { it.kind == BillKind.RENT }
        tr("{0} accounts{1}, {2} EMIs{3} and {4} bills found", s.ledger.accounts.size, if (s.salary != null) tr(", salary") else "", emis, if (s.bills.any { it.kind == BillKind.RENT } || s.profile.rent != null) tr(", rent") else "", others)
    }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val sms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    @Suppress("UNUSED_EXPRESSION") refresh
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HeroCard(Modifier.rise()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Radar(scan.progress)
                Column {
                    Text(scan.title, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Soft)
                    Text(found ?: tr("Looking for accounts, salary and bills…"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 25.sp, color = Bg.Ink)
                    if (scan.sub.isNotEmpty()) Text(scan.sub, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Soft)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("A few permissions"), Modifier.weight(1f), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Bg.Ink)
            com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_push_notifications, 72.dp, Modifier.width(100.dp))
        }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val rows = listOf(
            Perm("sms", "SMS", tr("Read bank SMS, on this phone only"), smsOk) { sms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) },
            Perm("mic", tr("Microphone"), tr("Talk to BounceGuard"), granted(Manifest.permission.RECORD_AUDIO)) { mic.launch(Manifest.permission.RECORD_AUDIO) },
            Perm("bell", tr("Notifications"), tr("Bill alerts and check-ins"), Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)) {
                if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) },
            Perm("phone", tr("Full-screen call alerts"), tr("Ring when an EMI is at risk"), Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()) {
                if (Build.VERSION.SDK_INT >= 34) ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}"))) },
            Perm("clock", tr("Exact alarms"), tr("Call and check-in on time"), Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                if (Build.VERSION.SDK_INT >= 31) ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) },
            Perm("upi", tr("Read UPI app payments"), tr("Small UPI payments that get no bank SMS"),
                com.againstdefault.bounceguard.upi.UpiNotificationService.isGranted(ctx)) { com.againstdefault.bounceguard.upi.UpiNotificationService.openSettings(ctx) },
        )
        Column(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(20.dp)).background(Bg.White, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp)) {
            rows.forEachIndexed { i, p ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Bg.Line))
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(listOf(Bg.Tint, Bg.Tint, Bg.Tint, Bg.Tint)[i % 4], RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { BgIcon(p.icon, Bg.Ink, 20.dp) }
                    Column(Modifier.weight(1f)) {
                        Text(p.title, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                        Text(p.why, fontFamily = Poppins, fontSize = 13.sp, lineHeight = 18.sp, color = Bg.Muted)
                    }
                    Switch(p.on, { if (!p.on) p.ask() }, onColor = Bg.Accent)
                }
            }
        }
        Text(tr("UPI app payments: only Google Pay, PhonePe, Paytm and BHIM payment notifications are read, on this phone. You can turn it on later in Settings."), fontFamily = Poppins, fontSize = 13.sp, color = Bg.Muted)
        Spacer(Modifier.height(8.dp))
        PrimaryButton(tr("Next: 6 quick questions"), Modifier.fillMaxWidth()) { scope.launch { onNext((snapshot == null || snapshot.isEmpty) && (!smsOk || scan.progress >= 1f)) } }
        Spacer(Modifier.height(8.dp))
    }
    // come back from a settings page → re-read the switches
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycle.lifecycle.addObserver(obs); onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
}

private data class Perm(val icon: String, val title: String, val why: String, val on: Boolean, val ask: () -> Unit)

@Composable
private fun Radar(progress: Float) {
    val t = rememberInfiniteTransition(label = "radar")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2200)), label = "sweep")
    Canvas(Modifier.size(84.dp)) {
        drawCircle(Color.White.copy(alpha = 0.7f)); drawCircle(Bg.Line, size.minDimension / 2, style = Stroke(2f))
        drawCircle(Bg.Line, size.minDimension / 3, style = Stroke(2f))
        drawArc(Bg.Accent.copy(alpha = 0.25f), a, 50f, true)
        drawArc(Bg.Accent, -90f, 360f * progress, false, style = Stroke(5f))
        drawCircle(Bg.Green, 5f, Offset(size.width * 0.66f, size.height * 0.3f)); drawCircle(Bg.Amber, 5f, Offset(size.width * 0.3f, size.height * 0.62f))
    }
}

// ---------------------------------------------------------------- 4. Eight questions

private data class Q(val key: String, val title: String, val local: Map<String, String>, val options: List<Pair<String, Map<String, Any?>>>, val hint: String)

private val QUESTIONS = listOf(
    Q("age", "How old are you?", mapOf("te" to "మీ వయసు ఎంత?", "hi" to "आपकी उम्र क्या है?"),
        listOf("Under 25" to mapOf("age" to 23), "25–35" to mapOf("age" to 30), "36–44" to mapOf("age" to 40), "45+" to mapOf("age" to 48)), "e.g. nenu 27"),
    Q("city", "Which city do you live in?", mapOf("te" to "మీరు ఏ ఊరిలో ఉంటారు?", "hi" to "आप किस शहर में रहते हैं?"),
        listOf("Hyderabad" to mapOf("city" to "Hyderabad"), "Vijayawada" to mapOf("city" to "Vijayawada"), "Bengaluru" to mapOf("city" to "Bengaluru"), "Delhi" to mapOf("city" to "Delhi")), "e.g. Hyderabad lo"),
    Q("job", "What kind of work do you do?", mapOf("te" to "మీరు ఏ పని చేస్తారు?", "hi" to "आप क्या काम करते हैं?"),
        listOf("Salaried" to mapOf("job" to "salaried"), "Self-employed" to mapOf("job" to "self_employed"), "Gig work" to mapOf("job" to "gig"), "Student" to mapOf("job" to "student")), "e.g. IT lo pani"),
    Q("dependants", "How many people depend on you?", mapOf("te" to "మీ మీద ఎంత మంది ఆధారపడి ఉన్నారు?", "hi" to "आप पर कितने लोग निर्भर हैं?"),
        listOf("No one" to mapOf("dependants" to 0), "1" to mapOf("dependants" to 1), "2" to mapOf("dependants" to 2), "3+" to mapOf("dependants" to 3)), "e.g. evaru leru"),
    Q("insurance", "Do you have health and term insurance?", mapOf("te" to "మీకు హెల్త్, టర్మ్ ఇన్సూరెన్స్ ఉన్నాయా?", "hi" to "क्या आपके पास हेल्थ और टर्म इंश्योरेंस है?"),
        listOf("Both" to mapOf("health_ins" to true, "term_ins" to true), "Health only" to mapOf("health_ins" to true, "term_ins" to false), "Neither" to mapOf("health_ins" to false, "term_ins" to false), "Not sure" to emptyMap()), "e.g. health insurance undi"),
    Q("invests", "Do you invest every month?", mapOf("te" to "మీరు ప్రతి నెల పెట్టుబడి పెడతారా?", "hi" to "क्या आप हर महीने निवेश करते हैं?"),
        listOf("Yes" to mapOf("invests_monthly" to true), "Sometimes" to mapOf("invests_monthly" to true), "No" to mapOf("invests_monthly" to false)), "e.g. SIP chestanu"),
    Q("goal", "One goal: what, how much, by when?", mapOf("te" to "ఒక లక్ష్యం: ఏమిటి, ఎంత, ఎప్పటికి?", "hi" to "एक लक्ष्य: क्या, कितना, कब तक?"),
        listOf("Goa trip ₹40,000 by June" to mapOf("goal_name" to "Goa trip", "goal_target" to rupees(40000), "goal_by" to LocalDate.of(2027, 6, 30).toEpochDay()),
            "Emergency fund ₹1,00,000 by Dec" to mapOf("goal_name" to "Emergency fund", "goal_target" to rupees(100000), "goal_by" to LocalDate.of(2027, 12, 31).toEpochDay())),
        "e.g. Goa trip, 40 thousand, June lo"),
    Q("tone", "How should your coach talk?", mapOf("te" to "మీ కోచ్ ఎలా మాట్లాడాలి?", "hi" to "आपका कोच कैसे बात करे?"),
        listOf("Gentle" to mapOf("tone" to "gentle"), "Strict" to mapOf("tone" to "strict"), "Funny" to mapOf("tone" to "funny")), "e.g. funny ga matladu"),
)

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** set_profile / add_goal from the Money Brain → the profile fields this question saves. */
private fun fromCall(c: BrainCall, today: LocalDate): Map<String, Any?> = when (c.name) {
    "set_profile" -> buildMap {
        c.number("age")?.let { put("age", it.toInt()) }; c.string("city")?.let { put("city", it) }; c.string("job")?.let { put("job", it) }
        c.number("dependants")?.let { put("dependants", it.toInt()) }; c.bool("health_ins")?.let { put("health_ins", it) }; c.bool("term_ins")?.let { put("term_ins", it) }
        c.bool("invests_monthly")?.let { put("invests_monthly", it) }; c.string("tone")?.let { put("tone", it) }; c.string("language")?.let { put("language", it) }
    }
    "add_goal" -> buildMap {
        put("goal_name", c.string("name")?.replaceFirstChar { it.uppercase() } ?: "Goal")
        c.paise("target_amount")?.let { put("goal_target", it) }
        val m = MONTHS.indexOf(c.string("by_date")?.take(3)?.lowercase())
        if (m >= 0) { var d = LocalDate.of(today.year, m + 1, 1); if (d.isBefore(today)) d = d.plusYears(1); put("goal_by", d.withDayOfMonth(d.lengthOfMonth()).toEpochDay()) }
        else put("goal_by", today.plusMonths(6).toEpochDay())
    }
    else -> emptyMap()
}

private fun chipText(k: String, v: Any?): String = when (k) {
    "age" -> tr("Age {0}", v); "city" -> "$v"; "job" -> (v as String).replace('_', '-').replaceFirstChar { it.uppercase() }
    "dependants" -> tr("{0} depending on you", v); "health_ins" -> tr("Health cover: {0}", if (v == true) "yes" else "no"); "term_ins" -> tr("Term cover: {0}", if (v == true) "yes" else "no")
    "invests_monthly" -> tr("Invests monthly: {0}", if (v == true) "yes" else "no"); "tone" -> tr("Tone: {0}", v); "goal_name" -> tr("Goal: {0}", v)
    "goal_target" -> Fmt.rsWhole(v as Long); "goal_by" -> tr("by {0}", LocalDate.ofEpochDay(v as Long).let { "${it.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }} ${it.year}" })
    else -> "$k: $v"
}

/** The 6 things SMS can't tell us (Cleo-style chat; spec 9.2 cut to 6 at the user's request, 19 Dec). */
private val CHAT_KEYS = listOf("age", "city", "dependants", "insurance", "goal", "tone")
private val CHAT_QUESTIONS = QUESTIONS.filter { it.key in CHAT_KEYS }

private data class Bubble(val coach: Boolean, val text: String, val local: String? = null)

/**
 * The coach's reply to an answer: one short insight from the user's own SMS numbers (Cleo: "what it means").
 * Numbers come from the engines; words from fixed templates in te / hi / en.
 */
private fun reaction(key: String, a: Map<String, Any?>, s: Snapshot?, lang: String): Pair<String, String?> {
    fun loc(te: String, hi: String) = when (lang) { "te" -> te; "hi" -> hi; else -> null }
    val sal = s?.salary?.amount; val emis = s?.bills?.filter { it.kind == BillKind.EMI }.orEmpty()
    return when (key) {
        "age" -> { val age = a["age"] as? Int
            if (age == null) "No problem, we'll skip that." to loc("పర్వాలేదు, వదిలేద్దాం.", "कोई बात नहीं, छोड़ देते हैं।")
            else if (emis.isNotEmpty()) "$age and already handling ${emis.size} EMIs. Let's keep every one of them safe." to
                loc("$age ఏళ్ళకే ${emis.size} EMIలు నడుపుతున్నారు. ఒక్కటి కూడా బౌన్స్ కాకుండా చూద్దాం.", "$age की उम्र में ${emis.size} EMI संभाल रहे हैं। एक भी बाउंस नहीं होने देंगे।")
            else "$age. Great age to build the habit." to loc("$age. అలవాటు మొదలుపెట్టడానికి మంచి వయసు.", "$age. आदत बनाने की सही उम्र।") }
        "city" -> { val city = (a["city"] as? String)?.let { tr(it) } ?: tr("Got it")
            val rent = s?.profile?.rent ?: s?.bills?.firstOrNull { it.kind == BillKind.RENT }?.amount
            if (rent != null && sal != null) { val pct = Math.round(rent * 100.0 / sal)
                "$city! Your rent of ${Fmt.rsWhole(rent)} is $pct% of your salary${if (pct < 30) ", right in the safe zone" else ", a bit high"}." to
                    loc("$city! మీ అద్దె ${Fmt.rsWhole(rent)}, జీతంలో $pct%${if (pct < 30) ", సేఫ్ జోన్ లోనే ఉంది" else ", కొంచెం ఎక్కువ"}.",
                        "$city! आपका किराया ${Fmt.rsWhole(rent)}, सैलरी का $pct%${if (pct < 30) ", बिल्कुल सेफ़ ज़ोन में" else ", थोड़ा ज़्यादा"}।") }
            else "$city, noted." to loc("$city, సరే.", "$city, ठीक है।") }
        "dependants" -> { val d = a["dependants"] as? Int
            when { d == null -> "Skipped. Your buffer meter will say \"unknown\", not red." to loc("సరే. బఫర్ మీటర్ \"తెలియదు\" అని చూపిస్తుంది.", "ठीक है। बफ़र मीटर \"पता नहीं\" दिखाएगा।")
                d == 0 -> "Just you. Then a 4-month emergency buffer is your target." to loc("మీరు ఒక్కరే. అయితే 4 నెలల బఫర్ మీ లక్ష్యం.", "सिर्फ़ आप। तो 4 महीने का बफ़र आपका लक्ष्य है।")
                else -> "$d people count on you. We'll aim for a 6-month buffer and term cover." to loc("$d మంది మీ మీద ఆధారపడ్డారు. 6 నెలల బఫర్, టర్మ్ కవర్ లక్ష్యం.", "$d लोग आप पर निर्भर हैं। 6 महीने का बफ़र और टर्म कवर लक्ष्य है।") } }
        "insurance" -> { val h = a["health_ins"] as? Boolean
            val seen = s?.bills?.any { it.kind == BillKind.INSURANCE } == true
            when { h == true && seen -> "Health cover: yes. I spotted your premium SMS too." to loc("హెల్త్ కవర్ ఉంది. మీ ప్రీమియం SMS కూడా చూశాను.", "हेल्थ कवर है। आपका प्रीमियम SMS भी दिखा।")
                h == true -> "Health cover: yes. Nice." to loc("హెల్త్ కవర్ ఉంది. బాగుంది.", "हेल्थ कवर है। बढ़िया।")
                h == false -> "No cover yet. That goes on your list of 3 things to do." to loc("ఇంకా కవర్ లేదు. ఇది మీ 3 పనుల్లో చేరుతుంది.", "अभी कवर नहीं है। यह आपके 3 कामों में जुड़ेगा।")
                else -> "Not sure is fine. We'll mark it \"unknown\"." to loc("తెలియకపోయినా పర్వాలేదు.", "पता नहीं, कोई बात नहीं।") } }
        "goal" -> { val name = a["goal_name"] as? String; val t = a["goal_target"] as? Long; val by = (a["goal_by"] as? Long)?.let(LocalDate::ofEpochDay)
            if (name == null || t == null || by == null) "No goal for now. You can add one anytime." to loc("ఇప్పుడు లక్ష్యం లేదు. ఎప్పుడైనా జోడించవచ్చు.", "अभी कोई लक्ष्य नहीं। कभी भी जोड़ सकते हैं।")
            else { val saved = s?.profile?.goals?.firstOrNull { it.name.split(" ").first().equals(name.split(" ").first(), true) }?.saved ?: 0
                val m = com.againstdefault.bounceguard.engine.GoalMath.monthlyNeeded(com.againstdefault.bounceguard.engine.Goal(name, t, saved, by, 0), s?.today ?: LocalDate.now())
                val month = by.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                val nameL = tr(name); val monthL = by.month.getDisplayName(java.time.format.TextStyle.FULL, com.againstdefault.bounceguard.ui.i18n.I18n.locale)
                "$name by $month: ${Fmt.rsWhole(m)} a month gets you there." to loc("$nameL, $monthL లోపు: నెలకి ${Fmt.rsWhole(m)} చాలు.", "$nameL, $monthL तक: हर महीने ${Fmt.rsWhole(m)} काफ़ी है।") } }
        "tone" -> when (a["tone"] as? String) {
            "strict" -> "Strict it is. ₹1,800 on food delivery? Not on my watch." to loc("కఠినంగానే. ఫుడ్ డెలివరీకి ₹1,800? కుదరదు.", "सख़्ती से ही। खाने की डिलीवरी पर ₹1,800? नहीं चलेगा।")
            "funny" -> "Funny it is. Your wallet called, it wants a holiday too." to loc("సరదాగానే. మీ పర్సు కూడా సెలవు అడుగుతోంది.", "मज़ेदार ही सही। आपका बटुआ भी छुट्टी माँग रहा है।")
            "gentle" -> "Gentle it is. Small steps, no judging." to loc("మృదువుగానే. చిన్న అడుగులు, తీర్పులు లేవు.", "नरमी से ही। छोटे कदम, कोई ताना नहीं।")
            else -> "I'll keep it gentle for now." to loc("ప్రస్తుతానికి మృదువుగానే.", "अभी के लिए नरमी से।") }
        else -> "Noted." to null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionsStep(repo: MoneyRepository, brain: MoneyBrain, s: Snapshot?, onDone: () -> Unit) {
    val l = lang(repo)
    val scope = rememberCoroutineScope()
    var i by rememberSaveable { mutableIntStateOf(0) }
    val chat = remember { androidx.compose.runtime.mutableStateListOf<Bubble>() }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    fun ask(n: Int) { val q = CHAT_QUESTIONS[n]; chat += Bubble(true, q.title, q.local[l]) }
    LaunchedEffect(Unit) {
        if (chat.isEmpty()) {
            val hi = when (l) { "te" -> "హాయ్! మీ SMS నుండి చాలా తెలుసుకున్నాను. ఇంకా 6 చిన్న ప్రశ్నలు మాత్రమే."; "hi" -> "नमस्ते! आपके SMS से काफ़ी जान लिया। बस 6 छोटे सवाल।"; else -> null }
            chat += Bubble(true, tr("Hi! Your SMS told me a lot already. Just 6 quick things they can't."), hi)
            kotlinx.coroutines.delay(500); ask(0)
        }
    }
    LaunchedEffect(chat.size, typing) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size + (if (typing) 1 else 0) - 1) }
    fun answer(shown: String, vals: Map<String, Any?>) {
        val q = CHAT_QUESTIONS[i]
        chat += Bubble(false, tr(shown))
        vals.forEach { (k, v) -> repo.profileStore.set(k, v) }
        scope.launch {
            typing = true; kotlinx.coroutines.delay(700)
            val (en, loc) = reaction(q.key, vals, s, l)
            chat += Bubble(true, en, loc); typing = false
            kotlinx.coroutines.delay(400)
            if (i < CHAT_QUESTIONS.lastIndex) { i++; ask(i) } else {
                chat += Bubble(true, tr("That's all I needed. I'll remember this, on this phone only."), when (l) { "te" -> "ఇంతే చాలు. ఇది ఈ ఫోన్ లోనే గుర్తుంచుకుంటాను."; "hi" -> "बस इतना ही। यह सिर्फ़ इसी फ़ोन पर याद रखूँगा।"; else -> null })
                i = CHAT_QUESTIONS.size
            }
        }
    }
    fun understand(text: String) {
        if (text.isBlank() || typing || i >= CHAT_QUESTIONS.size) return
        val q = CHAT_QUESTIONS[i]; typed = ""
        scope.launch {
            typing = true
            val a = brain.understand(text)
            val keep = when (q.key) { "insurance" -> setOf("health_ins", "term_ins"); "goal" -> setOf("goal_name", "goal_target", "goal_by"); else -> setOf(q.key) }
            typing = false
            answer(text, fromCall(a.call, s?.today ?: LocalDate.now()).filterKeys { it in keep })
        }
    }
    // mic: listen on the phone (same listener as Ask), put the heard words in the box and send them like typed text
    val ctx = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { com.againstdefault.bounceguard.voice.Listener.warmUp(ctx, "te"); com.againstdefault.bounceguard.voice.Listener.warmUp(ctx, "hi") } } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.againstdefault.bounceguard.voice.Listener.stop() } }
    fun listen() {
        if (typing || listening || i >= CHAT_QUESTIONS.size) return
        listening = true
        scope.launch {
            val heard = runCatching { com.againstdefault.bounceguard.voice.Listener.listenAuto(ctx, l) { level = it } }.getOrNull()
            listening = false; level = 0f
            if (heard == null || heard.text.isBlank()) android.widget.Toast.makeText(ctx, tr("Didn't catch that. You can type it."), android.widget.Toast.LENGTH_SHORT).show()
            else { typed = heard.text; understand(heard.text) }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else android.widget.Toast.makeText(ctx, tr("The microphone is needed to hear you. You can still type."), android.widget.Toast.LENGTH_LONG).show()
    }
    fun onMic() {
        when {
            listening -> com.againstdefault.bounceguard.voice.Listener.stop()
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).background(Bg.Accent, CircleShape), contentAlignment = Alignment.Center) { BgIcon("shield", Color.White, 18.dp) }
            Column(Modifier.weight(1f)) {
                Text(tr("Your coach"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                Text(tr("{0} of {1} · on this phone", minOf(i + 1, CHAT_QUESTIONS.size), CHAT_QUESTIONS.size), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
            }
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chat.size) { k -> ChatBubble(chat[k]) }
            if (typing) item { TypingDots() }
        }
        if (i < CHAT_QUESTIONS.size) {
            val q = CHAT_QUESTIONS[i]
            FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (q.options + ("Skip" to emptyMap())).forEach { (label, vals) ->
                    Text(tr(label), Modifier.background(if (label == "Skip") Color.Transparent else Bg.White, RoundedCornerShape(16.dp))
                        .border(1.dp, if (label == "Skip") Bg.Line else Bg.Accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .pressable({ if (!typing) answer(label, vals) }).padding(horizontal = 14.dp, vertical = 9.dp),
                        fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (label == "Skip") Bg.Muted else Bg.Deep)
                }
            }
            Row(Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(22.dp)).border(1.dp, Bg.Line, RoundedCornerShape(22.dp)).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(48.dp).scale(if (listening) 1f + (level * 3f).coerceAtMost(0.18f) else 1f)
                    .background(if (listening) com.againstdefault.bounceguard.ui.components.AccentGradient else androidx.compose.ui.graphics.SolidColor(Bg.Tint), CircleShape).pressable({ onMic() }),
                    contentAlignment = Alignment.Center) { BgIcon("mic", if (listening) Color.White else Bg.Ink, 22.dp) }
                Box(Modifier.weight(1f)) {
                    if (listening) Text(tr("Listening… tap the mic to stop"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.AccentDeep)
                    else if (typed.isEmpty()) Text(tr(q.hint), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
                    BasicTextField(typed, { typed = it }, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { understand(typed) }), modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.size(40.dp).background(Bg.Ink, CircleShape).pressable({ understand(typed) }), contentAlignment = Alignment.Center) {
                    BgIcon("send", Color.White, 18.dp)
                }
            }
        } else PrimaryButton(tr("See what your SMS found →"), Modifier.fillMaxWidth(), onDone)
    }
}

@Composable
private fun ChatBubble(b: Bubble) {
    Row(Modifier.fillMaxWidth().rise(), horizontalArrangement = if (b.coach) Arrangement.Start else Arrangement.End) {
        Column(Modifier.fillMaxWidth(0.84f).wrapContentWidth(if (b.coach) Alignment.Start else Alignment.End)
            .background(if (b.coach) Bg.White else Bg.Ink, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (b.coach) 4.dp else 18.dp, bottomEnd = if (b.coach) 18.dp else 4.dp))
            .then(if (b.coach) Modifier.border(1.dp, Bg.CardBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp)) {
            // one language: the line in the chosen language replaces the English one (no English + translation pairs)
            Text(b.local ?: b.text, fontFamily = Poppins, fontWeight = if (b.coach) FontWeight.Medium else FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp, color = if (b.coach) Bg.Ink else Color.White)
        }
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.background(Bg.White, RoundedCornerShape(16.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { k ->
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(450, delayMillis = k * 150), RepeatMode.Reverse), label = "d$k")
            Box(Modifier.size(8.dp).background(Bg.Accent.copy(alpha = a), CircleShape))
        }
    }
}

// ---------------------------------------------------------------- 5. Is this right?

@Composable
private fun ConfirmStep(repo: MoneyRepository, s: Snapshot?, onNext: () -> Unit) {
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val v by repo.profileStore.version.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Is this right?"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Bg.Ink)
        var fixing by remember { mutableStateOf<String?>(null) }
        JobChips(repo)
        if (s == null || s.isEmpty) {
            Text(tr("No bank SMS found yet. You can add accounts and bills later."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink)
        } else {
            s.salary?.let { sal ->
                val recent = sal.accountHistory.takeLast(3)
                ConfirmRow("wallet", Bg.SafeBg, tr("Salary {0}", Fmt.rsWhole(sal.amount)), tr("On the {0}{1}", ordinal(sal.usualDay), if (recent.size >= 2 && recent.last() != recent.first()) tr(" · last {0} of {1} months came to {2}", recent.count { it == recent.last() }, recent.size, recent.last().bank) else ""),
                    confirmed = true) { fixing = if (fixing == "salary") null else "salary" }
                if (fixing == "salary") AmountFix(sal.amount, onSave = { amt ->
                    // a told salary is changed in place; a salary from SMS gets the user's amount on top
                    val st = repo.answers.statedSalary
                    if (sal.stated && st != null) repo.answers.statedSalary = st.copy(amount = amt) else { sal.dates.lastOrNull()?.let { repo.profileStore.set("salary_fix_for", it.toEpochDay()) }; repo.profileStore.set("salary_fix", amt) }
                    fixing = null
                }, onRemove = null) { fixing = null }
            }
            val rentBill = s.bills.firstOrNull { it.kind == BillKind.RENT }
            if (rentBill != null) {
                val ok = repo.profileStore.has("rent")
                ConfirmRow("home", Bg.WarnBg, tr("Rent {0}{1}", Fmt.rsWhole(rentBill.amount), if (ok) "" else "?"),
                    if (rentBill.merchantKey.startsWith("YOU:")) tr("Added by you · on the {0}", ordinal(rentBill.nextDue.dayOfMonth))
                    else tr("UPI to “{0}” around the {1}{2}", com.againstdefault.bounceguard.engine.Merchants.displayName(rentBill.merchantKey), ordinal(rentBill.nextDue.dayOfMonth), if (ok) "" else tr(" · please confirm")),
                    confirmed = ok) { repo.profileStore.set("rent", rentBill.amount) }
            }
            s.bills.filter { it.kind == BillKind.EMI }.forEach { b ->
                val mine = b.merchantKey.startsWith("YOU:")
                ConfirmRow("card", Bg.ShortBg, "${tr(b.name)} ${Fmt.rsWhole(b.amount)}", tr("{0} · {1} · on the {2}", if (mine) tr("Added by you") else com.againstdefault.bounceguard.engine.Merchants.displayName(b.merchantKey), b.account?.label ?: "", ordinal(b.nextDue.dayOfMonth)),
                    confirmed = true) { fixing = if (fixing == b.merchantKey) null else b.merchantKey }
                if (fixing == b.merchantKey) {
                    // a wrong EMI from SMS is rejected (never counted again); a corrected one is kept as the user's own bill
                    fun drop() { if (mine) b.merchantKey.removePrefix("YOU:").toLongOrNull()?.let { repo.answers.removeUserBill(it) } else repo.answers.reject(b.merchantKey) }
                    AmountFix(b.amount, onSave = { amt ->
                        drop()
                        repo.answers.addUserBill(com.againstdefault.bounceguard.engine.UserBill(System.currentTimeMillis(), b.name, BillKind.EMI, amt, b.nextDue.dayOfMonth, b.account, s.today))
                        fixing = null
                    }, onRemove = { drop(); fixing = null }) { fixing = null }
                }
            }
            Text(tr("YOUR ACCOUNTS"), Modifier.padding(top = 6.dp), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.2.sp, color = Bg.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                s.ledger.accounts.take(3).forEach { a ->
                    val isSalary = s.salary?.account == a
                    val emiHere = s.bills.firstOrNull { it.kind == BillKind.EMI && it.account == a }
                    Column(Modifier.weight(1f).background(if (isSalary) Bg.SafeBg else Bg.ShortBg, RoundedCornerShape(20.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(a.label, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                        Text(if (isSalary) tr("Salary comes here") else emiHere?.let { tr("{0} debits here", tr(it.name)) } ?: tr("Spending account"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            color = if (isSalary) Bg.SafeInk else Bg.ShortInk)
                        Text(tr("NICKNAME"), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Bg.Muted)
                        var nick by remember(a) { mutableStateOf(repo.profileStore.nickname(a) ?: if (isSalary) tr("Salary") else if (emiHere != null) tr("EMI account") else a.bank) }
                        Box(Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(12.dp)).padding(10.dp)) {
                            BasicTextField(nick, { nick = it.take(16); repo.profileStore.set("nick:$a", nick) }, singleLine = true,
                                textStyle = TextStyle(fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink))
                        }
                        Text(tr("BANK APP"), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Bg.Muted)
                        val installed = remember(a) { com.againstdefault.bounceguard.alerts.BankApps.isInstalled(ctx, a.bank) }
                        Row(Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BgIcon(if (installed) "check" else "alert", if (installed) Bg.AccentDeep else Bg.Muted, 18.dp)
                            Text(if (installed) tr("{0} app", a.bank) else tr("{0} app not on this phone", a.bank), fontFamily = Poppins, fontSize = 16.sp, color = if (installed) Bg.Ink else Bg.Muted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(tr("Looks right"), Modifier.fillMaxWidth(), onNext)
        Spacer(Modifier.height(8.dp))
    }
}

private fun ordinal(n: Int) = if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "te") "$n" else if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "hi") "$n" else n.toString() + when { n in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

@Composable
private fun ConfirmRow(icon: String, tile: Color, title: String, sub: String, confirmed: Boolean, onConfirm: () -> Unit) {
    Row(Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(18.dp)).background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp))
        .pressable(onConfirm).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).background(tile, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Deep, 18.dp) }
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
            Text(sub, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        }
        Box(Modifier.size(30.dp).background(if (confirmed) Bg.SafeInk else Bg.WarnInk, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            BgIcon(if (confirmed) "check" else "help", Color.White, 18.dp)
        }
    }
}

// ---------------------------------------------------------------- 6. Your money in 30 seconds

@Composable
private fun ResultStep(s: Snapshot?, onHome: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        s?.profile?.let { p -> when (com.againstdefault.bounceguard.ui.i18n.I18n.lang) { "te" -> p.nameTe; "hi" -> p.nameHi; else -> null }?.takeIf { it.isNotBlank() } ?: p.name }?.takeIf { it.isNotBlank() }?.let { Text(tr("{0}, here's", it), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft) }
        Text(tr("Your money in\n30 seconds"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp, color = Bg.Ink)
        if (s == null || s.isEmpty) {
            Text(tr("Once bank SMS arrive, this fills in. You can also turn on demo mode in Settings."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink)
        } else {
            val f = s.forecast.freeToSpend
            HeroCard(Modifier.rise()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(32.dp).background(Bg.White, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { BgIcon("wallet", Bg.AccentDeep, 18.dp) }
                    Text(tr("Free to spend till salary"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Fmt.rsWhole(f.value.coerceAtLeast(0)), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = Bg.Ink)
                    Text(tr(" · {0}/day", Fmt.rsWhole(f.perDay)), Modifier.padding(bottom = 6.dp), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Soft)
                }
            }
            val income = s.salary?.amount
            val h = s.health
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(tr("Salary"), income?.let { Fmt.rsWhole(it) } ?: "—", null, Modifier.weight(1f), "bank", Bg.Tint)
                Tile(tr("EMIs"), h.meters.firstOrNull { it.id == com.againstdefault.bounceguard.engine.MeterId.EMI }?.value?.substringAfter("= ")?.substringBefore(" ") ?: "—",
                    h.meters.firstOrNull { it.id == com.againstdefault.bounceguard.engine.MeterId.EMI }?.level, Modifier.weight(1f), "card", Bg.Tint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val rent = h.meters.firstOrNull { it.id == com.againstdefault.bounceguard.engine.MeterId.RENT }
                Tile(tr("Rent"), rent?.value?.substringAfter("= ")?.substringBefore(" ") ?: "—", rent?.level, Modifier.weight(1f), "home", Bg.Tint)
                Tile(tr("Subscriptions"), tr("{0}/mo", Fmt.rsWhole(s.bills.filter { it.kind == BillKind.SUBSCRIPTION }.sumOf { it.amount })), null, Modifier.weight(1f), "refresh", Bg.Tint)
            }
            Row(Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(20.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(56.dp)) { drawArc(Bg.Tint, 0f, 360f, false, style = Stroke(10f)); drawArc(Bg.Amber, -90f, 3.6f * (h.score ?: 0), false, style = Stroke(10f)) }
                    Text("${h.score ?: "–"}", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Bg.Ink)
                }
                Column {
                    Text(tr("Money health"), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
                    Text(tr(h.band), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Bg.WarnInk)
                }
            }
            s.forecast.shortfalls.firstOrNull()?.let { sf ->
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(tr("One thing now: ")) }
                    append(tr("{0} is {1} short for your {2} on {3}.", sf.account.bank, Fmt.rsWhole(sf.amount), if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "en") sf.bill.name.replaceFirstChar { it.lowercase() } else tr(sf.bill.name), Fmt.dayLong(sf.due)))
                }, Modifier.fillMaxWidth().background(Bg.ShortBg, RoundedCornerShape(16.dp)).padding(14.dp), fontFamily = Poppins, fontSize = 16.sp, color = Bg.ShortInk)
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(tr("Go to Home →"), Modifier.fillMaxWidth(), onHome)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Tile(label: String, value: String, level: com.againstdefault.bounceguard.engine.Level?, modifier: Modifier, icon: String, tile: Color) {
    Column(modifier.background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(32.dp).background(tile, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Ink, 16.dp) }
        Text(label, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink)
            level?.takeIf { it != com.againstdefault.bounceguard.engine.Level.UNKNOWN }?.let {
                Text(" " + tr(it.name.lowercase()), Modifier.padding(bottom = 3.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = when (it) { com.againstdefault.bounceguard.engine.Level.GREEN -> Bg.SafeInk; com.againstdefault.bounceguard.engine.Level.AMBER -> Bg.WarnInk; else -> Bg.ShortInk })
            }
        }
    }
}
